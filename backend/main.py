"""FastAPI server for the WhatsIn backend."""

from datetime import date, datetime, timezone
import os
from pathlib import Path
from dotenv import load_dotenv
from fastapi import FastAPI, HTTPException
from fastapi.middleware.cors import CORSMiddleware
from pymongo import MongoClient

load_dotenv(Path(__file__).resolve().parent / ".env")

from auth import (  # noqa: E402
    LoginRequest,
    RegisterRequest,
    calculate_age,
    create_access_token,
    hash_password,
    verify_password,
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
