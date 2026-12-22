"""Open Food Facts lookup, OCR label cleanup, readable ingredient decoding, and rule-based scoring."""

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
    (r"\b(?:ins|e)\s*[-:]?\s*(?:627|631|635|63)\b", "Flavour Enhancer (INS 627/631/635)", "moderate", "Savory taste booster (often paired with MSG-like seasonings in chips)."),
    (r"\b(?:ins|e)\s*[-:]?\s*102\b|\btartrazine\b", "INS 102 (Tartrazine)", "high", "Synthetic yellow dye; especially flagged for children."),
    (r"\b(?:ins|e)\s*[-:]?\s*110\b|\bsunset\s*yellow\b", "INS 110 (Sunset Yellow)", "high", "Synthetic food color; limit for children."),
    (r"\b(?:ins|e)\s*[-:]?\s*211\b|\bsodium\s*benzoate\b", "INS 211 (Sodium Benzoate)", "moderate", "Common preservative in drinks and sauces."),
    (r"\b(?:ins|e)\s*[-:]?\s*951\b|\baspartame\b|\bsucralose\b|\bacesulfame\b", "Artificial Sweetener", "moderate", "Zero-calorie sweetener; often used in 'no added sugar' products."),
    (r"\bcaffeine\b", "Caffeine", "moderate", "Stimulant; avoid for young children."),
]

# Plain-English explanations for everyday & additive ingredients
INGREDIENT_EXPLANATIONS: list[tuple[str, str, str]] = [
    (r"\bsugar\b|\bsucrose\b|\bcane sugar\b", "caution", "Added sugar for sweetness; excess intake raises blood sugar and calories."),
    (r"\bsalt\b|\biodised salt\b|\bsodium chloride\b", "caution", "Used for taste and preservation; watch total daily sodium."),
    (r"\bhydrolysed vegetable protein\b|\bhydrolyzed vegetable protein\b", "caution", "Processed savory protein extract (often contains soy and free glutamates)."),
    (r"\bwhole\s*wheat\b|\boats\b|\bragi\b|\bmillet\b|\bmultigrain\b", "good", "Whole-grain base with natural fiber and nutrients."),
    (r"\bpotato\b", "good", "Main vegetable base."),
    (r"\brice\s*bran\b", "good", "Heart-friendlier cooking oil compared to palm oil."),
    (r"\brice\s*flour\b", "info", "Gluten-free grain flour used for crisp texture."),
    (r"\bmango\b|\btomato\b|\bonion\b|\bgarlic\b", "good", "Vegetable or fruit powder/seasoning."),
    (r"\bmilk\b|\bskimmed milk\b|\bmilk solids\b|\bwhey\b", "info", "Dairy ingredient providing protein and calcium (milk allergen)."),
    (r"\bhazelnut|\balmond|\bcashew|\bpeanut|\bwalnut", "info", "Nut ingredient with healthy fats (check for nut allergies)."),
    (r"\bcocoa\b", "info", "Cocoa solids for chocolate flavor and antioxidants."),
    (r"\blecithin|\bins\s*322\b|\be322\b", "info", "Emulsifier (often soy/sunflower) that keeps oil and water mixed smoothly."),
    (r"\b(?:ins|e)\s*[-:]?\s*551\b|\banticaking\b", "info", "Anticaking agent (silicon dioxide) that prevents seasoning from clumping."),
    (r"\b(?:ins|e)\s*[-:]?\s*(?:296|330|334|994|990)\b|\bacidity regulator\b", "info", "Acidity regulator used for tangy taste and freshness."),
    (r"\b(?:ins|e)\s*[-:]?\s*160[a-z]?\b|\bcolour\b|\bcolor\b", "info", "Added food coloring (INS 160c is natural paprika extract)."),
    (r"\bvanillin\b|\bflavour|\bflavor", "info", "Added flavoring agent for aroma and taste."),
    (r"\bbaking\s*(soda|powder)|\bins\s*500\b|\be500\b|\bins\s*503\b", "info", "Raising agent that helps baked snacks stay crisp and airy."),
    (r"\bwater\b", "good", "Plain water base."),
    (r"\bspice|\bcondiment|\bturmeric\b|\bchilli\b|\bcumin\b|\bpepper\b", "good", "Natural spices and seasoning."),
]

OCR_TYPO_REPLACEMENTS: list[tuple[str, str]] = [
    (r"\blodised\b", "Iodised"),
    (r"\bCondimente\b", "Condiments"),
    (r"\bContaing\b", "Containing"),
    (r"\bOaric\b", "Garlic"),
    (r"\bRice\s+Four\b", "Rice Flour"),
    (r"\bSubetance\b", "Substance"),
    (r"\bmonthe\b", "months"),
    (r"\bNS\s+(\d{3,4})\b", r"INS \1"),
    (r"\bIN9\s+(\d{2,4})\b", r"INS \1"),
    (r"\bINS\s*63\b(?=\)|,|\s|$)", "INS 631"),
    (r"\bINS\s*1600\b", "INS 160c"),
]


def _safe_float(value: Any) -> float | None:
    """Convert a numeric field to a rounded float when present."""
    if value is None or isinstance(value, bool):
        return None
    try:
        return round(float(value), 2)
    except (TypeError, ValueError):
        return None


def _split_ingredients_respecting_parens(text: str) -> list[str]:
    """Split ingredient text by commas/semicolons while keeping parenthesized groups intact."""
    cleaned = re.sub(r"^(ingredients?\s*:?\s*)", "", text.strip(), flags=re.IGNORECASE)
    parts: list[str] = []
    current: list[str] = []
    depth = 0
    for ch in cleaned:
        if ch in "([":
            depth += 1
            current.append(ch)
        elif ch in ")]":
            depth = max(0, depth - 1)
            current.append(ch)
        elif ch in ",;" and depth == 0:
            item = "".join(current).strip(" .\n\t")
            if item:
                parts.append(item)
            current = []
        else:
            current.append(ch)
    tail = "".join(current).strip(" .\n\t")
    if tail:
        parts.append(tail)

    # Expand large compound groups like "Seasoning (Salt, Sugar, INS 627, ...)" into readable sub-items
    expanded: list[str] = []
    for part in parts:
        group_match = re.match(r"^([A-Za-z &]+)\s*\((.+)\)$", part)
        if group_match and group_match.group(2).count(",") >= 2:
            prefix = group_match.group(1).strip()
            expanded.append(prefix)
            expanded.extend(_split_ingredients_respecting_parens(group_match.group(2)))
        else:
            expanded.append(part)
    return expanded


def _format_ingredient_name(raw_item: str) -> str:
    """Normalize ingredient casing into clean sentence case."""
    letters_only = [c for c in raw_item if c.isalpha()]
    if letters_only and sum(c.isupper() for c in letters_only) / len(letters_only) > 0.7:
        return raw_item.lower().capitalize()
    return raw_item[:1].upper() + raw_item[1:] if raw_item else raw_item


def parse_readable_ingredients(ingredients_text: str) -> list[dict[str, str]]:
    """Turn a raw ingredient paragraph into a list of readable items with plain explanations."""
    if not ingredients_text or not ingredients_text.strip():
        return []

    raw_items = _split_ingredients_respecting_parens(ingredients_text)
    readable: list[dict[str, str]] = []

    for item in raw_items[:25]:
        lower = item.lower()
        display_name = _format_ingredient_name(item)
        risk = "info"
        explanation = "Standard food ingredient."

        matched_watchlist = False
        for pattern, label, w_risk, w_note in WATCHLIST_RULES:
            if re.search(pattern, lower):
                risk = w_risk
                explanation = f"{label}: {w_note}"
                matched_watchlist = True
                break

        if not matched_watchlist:
            for pattern, i_risk, i_note in INGREDIENT_EXPLANATIONS:
                if re.search(pattern, lower):
                    risk = i_risk
                    explanation = i_note
                    break

        readable.append(
            {
                "name": display_name,
                "risk": risk,
                "explanation": explanation,
            }
        )

    return readable


def clean_ocr_label(raw_text: str, custom_name: str | None = None) -> dict[str, Any]:
    """Clean noisy ML Kit OCR label text and extract product name, ingredients, and allergens."""
    normalized = raw_text.replace("\r\n", "\n")
    for pattern, replacement in OCR_TYPO_REPLACEMENTS:
        normalized = re.sub(pattern, replacement, normalized, flags=re.IGNORECASE)

    # Extract allergen lines if present
    allergens: list[str] = []
    for match in re.finditer(r"(?:allergen\s*advice\s*:?|contains|may\s*contain)\s*([^\n]+)", normalized, flags=re.IGNORECASE):
        chunk = match.group(1).strip(" .:")
        if chunk and chunk.lower() not in [a.lower() for a in allergens]:
            allergens.append(chunk.title())

    # Isolate the INGREDIENTS block when present
    ing_match = re.search(r"\bingredients?\b\s*:?\s*(.+)", normalized, flags=re.IGNORECASE | re.DOTALL)
    ing_block = ing_match.group(1) if ing_match else normalized

    # Stop ingredients block before allergen / shelf-life / nutrition footer lines
    ing_block = re.split(
        r"\b(?:allergen\s*advice|may\s*contain|shelf\s*life|best\s*before|nutritional\s*information|manufactured\s*by|net\s*weight|mrp)\b",
        ing_block,
        maxsplit=1,
        flags=re.IGNORECASE,
    )[0]

    # Remove footnote lines like "*Used as natural flavouring agent"
    clean_lines = [
        line.strip(" *\"'")
        for line in ing_block.splitlines()
        if line.strip() and not re.search(r"used\s+as\s+natural\s+flavouring", line, flags=re.IGNORECASE)
    ]
    ingredients_text = re.sub(r"\s+", " ", " ".join(clean_lines)).strip(" ,.")

    # Infer product name from non-FSSAI lines if user didn't enter one
    product_name = (custom_name or "").strip()
    if not product_name:
        header_part = normalized[: ing_match.start()] if ing_match else ""
        candidate_lines = [
            ln.strip()
            for ln in header_part.splitlines()
            if ln.strip()
            and not re.search(r"fssai|sssat|lic|^\d{6,}|^ie\s*ne", ln, flags=re.IGNORECASE)
        ]
        product_name = " ".join(candidate_lines[:2]).strip() or "Scanned Food Label"

    watchlist = detect_watchlist_flags(ingredients_text, [])
    readable_ingredients = parse_readable_ingredients(ingredients_text)

    return {
        "barcode": "OCR-SCAN",
        "product_name": product_name,
        "brands": "Label OCR Scan",
        "ingredients_text": ingredients_text,
        "readable_ingredients": readable_ingredients,
        "nutrition_per_100g": {},
        "allergens": allergens,
        "watchlist_flags": watchlist,
    }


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
    readable_ingredients = parse_readable_ingredients(ingredients_text)

    return {
        "barcode": barcode,
        "product_name": (raw.get("product_name") or "").strip() or f"Product {barcode}",
        "brands": (raw.get("brands") or "").strip() or "Unknown brand",
        "ingredients_text": ingredients_text,
        "readable_ingredients": readable_ingredients,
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
    ingredients_lower = (product.get("ingredients_text") or "").lower()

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
    elif re.search(r"\bsugar\b|\bsucrose\b", ingredients_lower):
        score -= 10
        reasons.append("Contains added sugar in the ingredient list.")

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
    elif re.search(r"\bsalt\b|\biodised salt\b", ingredients_lower):
        score -= 5
        reasons.append("Contains added salt in seasoning.")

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
        reasons.append(f"Contains processed ingredients/enhancers: {names}.")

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
        reasons.append("No high-risk additives detected in the ingredient list.")

    return {"score": score, "verdict": verdict, "reasons": reasons}
