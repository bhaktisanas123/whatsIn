"""FastAPI server for the WhatsIn backend."""

from datetime import date, datetime, timedelta, timezone
import os
from pathlib import Path
from bson import ObjectId
from dotenv import load_dotenv
from fastapi import FastAPI, Header, HTTPException
from fastapi.middleware.cors import CORSMiddleware
import httpx
from pydantic import BaseModel, Field
from pymongo import MongoClient

load_dotenv(Path(__file__).resolve().parent / ".env")

from auth import (  # noqa: E402
    LoginRequest,
    RegisterRequest,
    calculate_age,
    create_access_token,
    decode_access_token,
    hash_password,
    verify_password,
)
from scanner import (  # noqa: E402
    clean_ocr_label,
    evaluate_product,
    fetch_open_food_facts,
    parse_readable_ingredients,
)

MONGO_URI = os.getenv("MONGO_URI")
if not MONGO_URI:
    raise RuntimeError("MONGO_URI is not set in backend/.env")

app = FastAPI(title="WhatsIn API")
app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)

client = MongoClient(MONGO_URI)
existing_dbs = {name.lower(): name for name in client.list_database_names()}
db = client[existing_dbs.get("whatsin", "WhatsIn")]
users_collection = db["users"]
products_collection = db["products"]
scan_history_collection = db["scan_history"]


class BarcodeScanRequest(BaseModel):
    """Payload for looking up a scanned product barcode."""

    barcode: str = Field(..., min_length=4, max_length=32)


class OcrScanRequest(BaseModel):
    """Payload for analyzing raw OCR text extracted from a food label."""

    ocr_text: str = Field(..., min_length=3, max_length=5000)
    product_name: str | None = Field(default=None, max_length=100)


def serialize_user(user_doc: dict) -> dict:
    """Convert a MongoDB user document into a safe public dictionary."""
    return {
        "id": str(user_doc["_id"]),
        "name": user_doc["name"],
        "email": user_doc["email"],
        "phone": user_doc["phone"],
        "gender": user_doc["gender"],
        "dob": user_doc["dob"],
        "age": user_doc["age"],
    }


def get_optional_user(authorization: str | None) -> dict | None:
    """Resolve the current user from a Bearer JWT header if provided."""
    if not authorization or not authorization.startswith("Bearer "):
        return None
    token = authorization.removeprefix("Bearer ").strip()
    payload = decode_access_token(token)
    if not payload or not payload.get("sub"):
        return None
    try:
        return users_collection.find_one({"_id": ObjectId(payload["sub"])})
    except Exception:
        return None


@app.get("/")
def root():
    """Return a basic service status message."""
    return {"message": "WhatsIn API is running!"}


@app.get("/health")
def health_check():
    """Verify connectivity to the MongoDB Atlas cluster."""
    try:
        client.admin.command("ping")
        return {"status": "ok", "database": "connected to whatsin"}
    except Exception as exc:
        raise HTTPException(status_code=503, detail=f"Database error: {exc}") from exc


@app.post("/auth/register", status_code=201)
def register_user(payload: RegisterRequest):
    """Create a new user account, calculate age from DOB, and store in MongoDB."""
    if users_collection.find_one({"email": payload.email}):
        raise HTTPException(status_code=409, detail="An account with this email already exists.")

    dob_date = date.fromisoformat(payload.dob)
    calculated_age = calculate_age(dob_date)

    user_doc = {
        "name": payload.name,
        "email": payload.email,
        "phone": payload.phone,
        "gender": payload.gender,
        "dob": payload.dob,
        "age": calculated_age,
        "password_hash": hash_password(payload.password),
        "created_at": datetime.now(timezone.utc).isoformat(),
    }
    result = users_collection.insert_one(user_doc)
    user_doc["_id"] = result.inserted_id

    token = create_access_token(str(result.inserted_id), payload.email)
    return {"token": token, "user": serialize_user(user_doc)}


@app.post("/auth/login")
def login_user(payload: LoginRequest):
    """Authenticate an existing user with email and password."""
    user_doc = users_collection.find_one({"email": payload.email})
    if not user_doc or not verify_password(payload.password, user_doc.get("password_hash", "")):
        raise HTTPException(status_code=401, detail="Invalid email or password.")

    token = create_access_token(str(user_doc["_id"]), user_doc["email"])
    return {"token": token, "user": serialize_user(user_doc)}


@app.post("/scan/barcode")
def scan_barcode(
    payload: BarcodeScanRequest,
    authorization: str | None = Header(default=None),
):
    """Check MongoDB product cache or Open Food Facts, score it, and log scan history."""
    barcode = payload.barcode.strip()
    user_doc = get_optional_user(authorization)

    cached = products_collection.find_one({"barcode": barcode})
    if cached:
        source = "db_cache"
        product_data = {k: v for k, v in cached.items() if k != "_id"}
    else:
        try:
            fetched = fetch_open_food_facts(barcode)
        except httpx.HTTPError as exc:
            raise HTTPException(
                status_code=502,
                detail=f"Could not reach Open Food Facts: {exc}",
            ) from exc

        if not fetched:
            raise HTTPException(
                status_code=404,
                detail="Product not found in Open Food Facts. Please use Label OCR.",
            )

        fetched["cached_at"] = datetime.now(timezone.utc).isoformat()
        products_collection.update_one(
            {"barcode": barcode},
            {"$set": fetched},
            upsert=True,
        )
        source = "open_food_facts"
        product_data = fetched

    user_age = user_doc.get("age") if user_doc else None
    evaluation = evaluate_product(product_data, user_age=user_age)

    if user_doc:
        scan_history_collection.insert_one(
            {
                "user_id": str(user_doc["_id"]),
                "barcode": barcode,
                "product_name": product_data["product_name"],
                "brands": product_data["brands"],
                "verdict": evaluation["verdict"],
                "score": evaluation["score"],
                "source": source,
                "scanned_at": datetime.now(timezone.utc).isoformat(),
            }
        )

    readable_ingredients = product_data.get("readable_ingredients")
    if readable_ingredients is None:
        readable_ingredients = parse_readable_ingredients(product_data.get("ingredients_text", ""))

    return {
        "source": source,
        "product": {
            "barcode": product_data["barcode"],
            "product_name": product_data["product_name"],
            "brands": product_data["brands"],
            "ingredients_text": product_data.get("ingredients_text", ""),
            "readable_ingredients": readable_ingredients,
            "nutrition_per_100g": product_data.get("nutrition_per_100g", {}),
            "allergens": product_data.get("allergens", []),
            "watchlist_flags": product_data.get("watchlist_flags", []),
        },
        "evaluation": evaluation,
    }


@app.post("/scan/ocr")
def scan_ocr(
    payload: OcrScanRequest,
    authorization: str | None = Header(default=None),
):
    """Clean OCR label text, decode ingredients, evaluate verdict, and log scan history."""
    user_doc = get_optional_user(authorization)
    product_data = clean_ocr_label(payload.ocr_text, custom_name=payload.product_name)
    if not product_data.get("ingredients_text"):
        raise HTTPException(
            status_code=422,
            detail="Could not find readable ingredients in the captured text. Please edit or retake photo.",
        )

    user_age = user_doc.get("age") if user_doc else None
    evaluation = evaluate_product(product_data, user_age=user_age)

    if user_doc:
        scan_history_collection.insert_one(
            {
                "user_id": str(user_doc["_id"]),
                "barcode": "OCR-SCAN",
                "product_name": product_data["product_name"],
                "brands": product_data["brands"],
                "verdict": evaluation["verdict"],
                "score": evaluation["score"],
                "source": "ocr_scan",
                "scanned_at": datetime.now(timezone.utc).isoformat(),
            }
        )

    return {
        "source": "ocr_scan",
        "product": {
            "barcode": product_data["barcode"],
            "product_name": product_data["product_name"],
            "brands": product_data["brands"],
            "ingredients_text": product_data["ingredients_text"],
            "readable_ingredients": product_data["readable_ingredients"],
            "nutrition_per_100g": product_data["nutrition_per_100g"],
            "allergens": product_data["allergens"],
            "watchlist_flags": product_data["watchlist_flags"],
        },
        "evaluation": evaluation,
    }


@app.get("/scan/history")
def get_scan_history(authorization: str | None = Header(default=None)):
    """Return recent barcode scans and weekly scan count for the logged-in user."""
    user_doc = get_optional_user(authorization)
    if not user_doc:
        raise HTTPException(status_code=401, detail="Authentication required.")

    user_id = str(user_doc["_id"])
    week_ago = (datetime.now(timezone.utc) - timedelta(days=7)).isoformat()

    weekly_count = scan_history_collection.count_documents(
        {"user_id": user_id, "scanned_at": {"$gte": week_ago}}
    )
    recent_cursor = (
        scan_history_collection.find({"user_id": user_id})
        .sort("scanned_at", -1)
        .limit(10)
    )
    recent = [
        {
            "barcode": doc["barcode"],
            "product_name": doc["product_name"],
            "brands": doc.get("brands", ""),
            "verdict": doc["verdict"],
            "score": doc["score"],
            "scanned_at": doc["scanned_at"],
        }
        for doc in recent_cursor
    ]
    return {"weekly_count": weekly_count, "recent_scans": recent}
