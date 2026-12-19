"""Open Food Facts lookup, ingredient watchlist decoding, and rule-based scoring."""

import re
from typing import Any
import httpx

OFF_API_URL = "https://world.openfoodfacts.org/api/v2/product/{barcode}"
OFF_FIELDS = "product_name,brands,ingredients_text,nutriments,additives_tags,allergens_tags"
OFF_HEADERS = {"User-Agent": "WhatsInApp/1.0 (contact@whatsin.local)"}

# Common Indian food-label additives & hidden ingredients: (pattern, label, risk_level, note)
WATCHLIST_RULES: list[tuple[str, str, str, str]] = [
    (r"\bpalm\s*oil\b|\bpalmolein\b", "Palm Oil", "moderate", "High in saturated fat; heavily used in ultra-processed snacks."),
    (r"\bmaltodextrin\b", "Maltodextrin", "high", "Hidden high-glycemic starch that can spike blood sugar quickly."),
    (r"\binvert\s*(sugar\s*)?syrup\b|\bliquid\s*glucose\b|\bglucose\s*syrup\b|\bcorn\s*syrup\b", "Hidden Syrup Sugar", "high", "Concentrated added sugar under an alternate name."),
    (r"\brefined\s*wheat\s*flour\b|\bmaida\b", "Refined Flour (Maida)", "moderate", "Low-fiber refined flour; check if whole grain is actually first."),
    (r"\bhydrogenated\b|\bvanaspati\b", "Hydrogenated Fat", "high", "May contain trans fats; avoid for heart health."),
    (r"\b(?:ins|e)\s*[-:]?\s*621\b|\bmonosodium\s*glutamate\b|\bmsg\b", "INS 621 (MSG)", "moderate", "Flavor enhancer; excess intake may trigger sensitivity in some people."),
    (r"\b(?:ins|e)\s*[-:]?\s*102\b|\btartrazine\b", "INS 102 (Tartrazine)", "high", "Synthetic yellow dye; especially flagged for children."),
    (r"\b(?:ins|e)\s*[-:]?\s*110\b|\bsunset\s*yellow\b", "INS 110 (Sunset Yellow)", "high", "Synthetic food color; limit for children."),
    (r"\b(?:ins|e)\s*[-:]?\s*211\b|\bsodium\s*benzoate\b", "INS 211 (Sodium Benzoate)", "moderate", "Common preservative in drinks and sauces."),
    (r"\b(?:ins|e)\s*[-:]?\s*951\b|\baspartame\b|\bsucralose\b|\bacesulfame\b", "Artificial Sweetener", "moderate", "Zero-calorie sweetener; often used in 'no added sugar' products."),
    (r"\bcaffeine\b", "Caffeine", "moderate", "Stimulant; avoid for young children."),
]


def _safe_float(value: Any) -> float | None:
    """Convert a numeric field to a rounded float when present."""
    if value is None or isinstance(value, bool):
        return None
    try:
        return round(float(value), 2)
    except (TypeError, ValueError):
        return None


def fetch_open_food_facts(barcode: str) -> dict[str, Any] | None:
    """Fetch product details from Open Food Facts API v2; return None if missing or empty."""
    url = OFF_API_URL.format(barcode=barcode)
    with httpx.Client(timeout=10.0, headers=OFF_HEADERS) as http:
        resp = http.get(url, params={"fields": OFF_FIELDS})
        if resp.status_code == 404:
            return None
        resp.raise_for_status()
        payload = resp.json()

    if payload.get("status") != 1:
        return None

    raw = payload.get("product") or {}
    ingredients_text = (raw.get("ingredients_text") or "").strip()
    nutriments = raw.get("nutriments") or {}

    nutrition = {
        "energy_kcal": _safe_float(nutriments.get("energy-kcal_100g")),
        "sugars_g": _safe_float(nutriments.get("sugars_100g")),
        "salt_g": _safe_float(nutriments.get("salt_100g")),
        "sodium_g": _safe_float(nutriments.get("sodium_100g")),
        "fat_g": _safe_float(nutriments.get("fat_100g")),
        "saturated_fat_g": _safe_float(nutriments.get("saturated-fat_100g")),
        "proteins_g": _safe_float(nutriments.get("proteins_100g")),
        "fiber_g": _safe_float(nutriments.get("fiber_100g")),
    }

    has_any_nutrition = any(v is not None for v in nutrition.values())
    if not ingredients_text and not has_any_nutrition:
        return None

    additives_tags = [str(tag) for tag in (raw.get("additives_tags") or [])]
    allergens_tags = [str(tag).replace("en:", "") for tag in (raw.get("allergens_tags") or [])]
    watchlist = detect_watchlist_flags(ingredients_text, additives_tags)

    return {
        "barcode": barcode,
        "product_name": (raw.get("product_name") or "").strip() or f"Product {barcode}",
        "brands": (raw.get("brands") or "").strip() or "Unknown brand",
        "ingredients_text": ingredients_text,
        "nutrition_per_100g": nutrition,
        "additives_tags": additives_tags,
        "allergens": allergens_tags,
        "watchlist_flags": watchlist,
    }


def detect_watchlist_flags(ingredients_text: str, additives_tags: list[str]) -> list[dict[str, str]]:
    """Scan ingredient text and additive tags against Indian label watchlist rules."""
    combined = f"{ingredients_text} {' '.join(additives_tags)}".lower()
    found: list[dict[str, str]] = []
    for pattern, name, risk, note in WATCHLIST_RULES:
        if re.search(pattern, combined):
            found.append({"name": name, "risk": risk, "note": note})
    return found


def evaluate_product(product: dict[str, Any], user_age: int | None = None) -> dict[str, Any]:
    """Compute a transparent rule-based score (0-100), verdict, and reasons."""
    score = 100
    reasons: list[str] = []
    nutrition = product.get("nutrition_per_100g") or {}
    flags = product.get("watchlist_flags") or []

    sugars = nutrition.get("sugars_g")
    if sugars is not None:
        if sugars > 22.5:
            score -= 35
            reasons.append(f"Very high sugar ({sugars} g per 100 g).")
        elif sugars > 10.0:
            score -= 18
            reasons.append(f"Moderate-high sugar ({sugars} g per 100 g).")
        elif sugars <= 5.0:
            reasons.append(f"Low sugar ({sugars} g per 100 g).")

    salt = nutrition.get("salt_g")
    if salt is None and nutrition.get("sodium_g") is not None:
        salt = round(float(nutrition["sodium_g"]) * 2.5, 2)
    if salt is not None:
        if salt > 1.5:
            score -= 25
            reasons.append(f"High salt/sodium ({salt} g salt per 100 g).")
        elif salt > 0.6:
            score -= 10
            reasons.append(f"Moderate salt ({salt} g per 100 g).")

    sat_fat = nutrition.get("saturated_fat_g")
    if sat_fat is not None and sat_fat > 5.0:
        score -= 20
        reasons.append(f"High saturated fat ({sat_fat} g per 100 g).")

    high_risk_flags = [f for f in flags if f.get("risk") == "high"]
    mod_risk_flags = [f for f in flags if f.get("risk") == "moderate"]
    if high_risk_flags:
        score -= min(30, len(high_risk_flags) * 15)
        names = ", ".join(f["name"] for f in high_risk_flags)
        reasons.append(f"Watchlist additives/ingredients found: {names}.")
    if mod_risk_flags:
        score -= min(20, len(mod_risk_flags) * 8)
        names = ", ".join(f["name"] for f in mod_risk_flags)
        reasons.append(f"Contains processed ingredients: {names}.")

    protein = nutrition.get("proteins_g")
    fiber = nutrition.get("fiber_g")
    if protein is not None and protein >= 8.0:
        score += 5
        reasons.append(f"Good protein content ({protein} g per 100 g).")
    if fiber is not None and fiber >= 4.0:
        score += 5
        reasons.append(f"Good dietary fiber ({fiber} g per 100 g).")

    if user_age is not None and user_age < 13 and any(
        f["name"] in {"INS 102 (Tartrazine)", "INS 110 (Sunset Yellow)", "Caffeine"} for f in flags
    ):
        score -= 15
        reasons.append("Extra caution for children: contains synthetic dye or caffeine.")

    score = max(0, min(100, score))
    if score >= 70:
        verdict = "Good"
    elif score >= 45:
        verdict = "Okay"
    else:
        verdict = "Avoid"

    if not reasons:
        reasons.append("Limited nutrition details available; review the ingredient list carefully.")

    return {"score": score, "verdict": verdict, "reasons": reasons}
