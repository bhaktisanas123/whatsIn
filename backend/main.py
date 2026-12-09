"""Starter FastAPI server for the WhatsIn backend."""

import os
from dotenv import load_dotenv
from fastapi import FastAPI, HTTPException
from pymongo import MongoClient

load_dotenv()

MONGO_URI = os.getenv("MONGO_URI")
if not MONGO_URI:
    raise RuntimeError("MONGO_URI is not set in backend/.env")

app = FastAPI(title="WhatsIn API")
client = MongoClient(MONGO_URI)
db = client["whatsin"]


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
