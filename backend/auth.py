"""Authentication helpers, validation, and password hashing for WhatsIn."""

from datetime import date, datetime, timedelta, timezone
import hashlib
import hmac
import os
import re
import secrets
from typing import Literal

import jwt
from pydantic import BaseModel, Field, field_validator

EMAIL_REGEX = re.compile(r"^[^@\s]+@[^@\s]+\.[^@\s]+$")
PHONE_REGEX = re.compile(r"^[6-9]\d{9}$")
JWT_ALGORITHM = "HS256"
JWT_SECRET = os.getenv("JWT_SECRET", "whatsin-dev-secret-change-in-prod")


def calculate_age(dob_value: date, today: date | None = None) -> int:
    """Compute exact age in full years from a date of birth."""
    ref = today or date.today()
    years = ref.year - dob_value.year
    if (ref.month, ref.day) < (dob_value.month, dob_value.day):
        years -= 1
    return years


def hash_password(password: str) -> str:
    """Hash a plaintext password using PBKDF2-SHA256 with a random salt."""
    salt = secrets.token_hex(16)
    digest = hashlib.pbkdf2_hmac("sha256", password.encode("utf-8"), salt.encode("utf-8"), 120_000)
    return f"{salt}${digest.hex()}"


def verify_password(password: str, stored_hash: str) -> bool:
    """Verify a plaintext password against a stored salt$hex hash."""
    try:
        salt, expected_hex = stored_hash.split("$", 1)
    except ValueError:
        return False
    digest = hashlib.pbkdf2_hmac("sha256", password.encode("utf-8"), salt.encode("utf-8"), 120_000)
    return hmac.compare_digest(digest.hex(), expected_hex)


def create_access_token(user_id: str, email: str) -> str:
    """Create a signed JWT token valid for 7 days."""
    now = datetime.now(timezone.utc)
    payload = {
        "sub": user_id,
        "email": email,
        "iat": now,
        "exp": now + timedelta(days=7),
    }
    return jwt.encode(payload, JWT_SECRET, algorithm=JWT_ALGORITHM)


def decode_access_token(token: str) -> dict | None:
    """Decode and verify a JWT token; return payload or None if invalid/expired."""
    try:
        return jwt.decode(token, JWT_SECRET, algorithms=[JWT_ALGORITHM])
    except jwt.PyJWTError:
        return None


class RegisterRequest(BaseModel):
    """Payload for creating a new WhatsIn account."""

    name: str = Field(..., min_length=2, max_length=80)
    email: str
    phone: str
    gender: Literal["Male", "Female", "Other"]
    dob: str  # Expected ISO format YYYY-MM-DD
    password: str = Field(..., min_length=6, max_length=128)

    @field_validator("name")
    @classmethod
    def clean_name(cls, value: str) -> str:
        cleaned = value.strip()
        if len(cleaned) < 2:
            raise ValueError("Name must be at least 2 characters.")
        return cleaned

    @field_validator("email")
    @classmethod
    def clean_email(cls, value: str) -> str:
        cleaned = value.strip().lower()
        if not EMAIL_REGEX.match(cleaned):
            raise ValueError("Enter a valid email address.")
        return cleaned

    @field_validator("phone")
    @classmethod
    def clean_phone(cls, value: str) -> str:
        cleaned = value.strip()
        if not PHONE_REGEX.match(cleaned):
            raise ValueError("Enter a valid 10-digit Indian mobile number (starting with 6-9).")
        return cleaned

    @field_validator("dob")
    @classmethod
    def validate_dob(cls, value: str) -> str:
        try:
            parsed = date.fromisoformat(value.strip())
        except ValueError as exc:
            raise ValueError("Date of birth must be in YYYY-MM-DD format.") from exc
        age = calculate_age(parsed)
        if age < 1 or age > 120:
            raise ValueError("Please select a valid date of birth (age 1 to 120).")
        return parsed.isoformat()


class LoginRequest(BaseModel):
    """Payload for logging in with email and password."""

    email: str
    password: str = Field(..., min_length=1)

    @field_validator("email")
    @classmethod
    def clean_email(cls, value: str) -> str:
        cleaned = value.strip().lower()
        if not EMAIL_REGEX.match(cleaned):
            raise ValueError("Enter a valid email address.")
        return cleaned
