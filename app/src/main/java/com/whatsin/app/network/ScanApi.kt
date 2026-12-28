package com.whatsin.app.network

import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class NutritionPer100g(
    val energyKcal: Double?,
    val sugarsG: Double?,
    val saltG: Double?,
    val fatG: Double?,
    val saturatedFatG: Double?,
    val proteinsG: Double?,
    val fiberG: Double?
)

data class WatchlistFlag(
    val name: String,
    val risk: String,
    val note: String
)

data class ReadableIngredient(
    val name: String,
    val risk: String,
    val explanation: String
)

data class ScannedProduct(
    val barcode: String,
    val productName: String,
    val brands: String,
    val ingredientsText: String,
    val readableIngredients: List<ReadableIngredient>,
    val nutrition: NutritionPer100g,
    val allergens: List<String>,
    val watchlistFlags: List<WatchlistFlag>
)

data class ProductEvaluation(
    val score: Int,
    val verdict: String,
    val reasons: List<String>
)

data class ScanBarcodeResult(
    val source: String,
    val product: ScannedProduct,
    val evaluation: ProductEvaluation
)

data class ScanHistoryItem(
    val barcode: String,
    val productName: String,
    val brands: String,
    val verdict: String,
    val score: Int
)

data class ScanHistoryData(
    val weeklyCount: Int,
    val recentScans: List<ScanHistoryItem>
)

sealed interface ScanOutcome {
    data class Success(val result: ScanBarcodeResult) : ScanOutcome
    data class NeedsOcr(val message: String) : ScanOutcome
    data class Failure(val message: String) : ScanOutcome
}

object ScanApi {
    /** Calls POST /scan/barcode to fetch from MongoDB cache or Open Food Facts and score it. */
    suspend fun scanBarcode(
        rawBaseUrl: String,
        token: String?,
        barcode: String
    ): ScanOutcome = withContext(Dispatchers.IO) {
        val cleanBase = rawBaseUrl.trim().trimEnd('/')
        if (cleanBase.isEmpty()) {
            return@withContext ScanOutcome.Failure("Invalid backend URL.")
        }

        var conn: HttpURLConnection? = null
        try {
            val payload = JSONObject().put("barcode", barcode.trim())
            conn = (URL("$cleanBase/scan/barcode").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 30000
                readTimeout = 45000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                if (!token.isNullOrBlank()) {
                    setRequestProperty("Authorization", "Bearer $token")
                }
            }
            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()

            if (code in 200..299) {
                ScanOutcome.Success(parseScanResult(JSONObject(body)))
            } else if (code == 404) {
                ScanOutcome.NeedsOcr(extractDetail(body, "Product not found. Switch to Label OCR."))
            } else {
                ScanOutcome.Failure(extractDetail(body, "Scan failed ($code)"))
            }
        } catch (e: Exception) {
            ScanOutcome.Failure("Network error: ${e.localizedMessage ?: "unable to reach server"}")
        } finally {
            conn?.disconnect()
        }
    }

    /** Calls POST /scan/ocr to clean extracted label text, decode ingredients, and score it. */
    suspend fun scanOcr(
        rawBaseUrl: String,
        token: String?,
        ocrText: String,
        productName: String? = null
    ): ScanOutcome = withContext(Dispatchers.IO) {
        val cleanBase = rawBaseUrl.trim().trimEnd('/')
        if (cleanBase.isEmpty()) {
            return@withContext ScanOutcome.Failure("Invalid backend URL.")
        }

        var conn: HttpURLConnection? = null
        try {
            val payload = JSONObject().apply {
                put("ocr_text", ocrText.trim())
                if (!productName.isNullOrBlank()) {
                    put("product_name", productName.trim())
                }
            }
            conn = (URL("$cleanBase/scan/ocr").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 30000
                readTimeout = 45000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                if (!token.isNullOrBlank()) {
                    setRequestProperty("Authorization", "Bearer $token")
                }
            }
            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()

            if (code in 200..299) {
                ScanOutcome.Success(parseScanResult(JSONObject(body)))
            } else {
                ScanOutcome.Failure(extractDetail(body, "OCR analysis failed ($code)"))
            }
        } catch (e: Exception) {
            ScanOutcome.Failure("Network error: ${e.localizedMessage ?: "unable to reach server"}")
        } finally {
            conn?.disconnect()
        }
    }

    /** Calls GET /scan/history to load weekly count and recent scans from MongoDB. */
    suspend fun getScanHistory(
        rawBaseUrl: String,
        token: String?
    ): ScanHistoryData? = withContext(Dispatchers.IO) {
        if (token.isNullOrBlank()) return@withContext null
        val cleanBase = rawBaseUrl.trim().trimEnd('/')
        if (cleanBase.isEmpty()) return@withContext null

        var conn: HttpURLConnection? = null
        try {
            conn = (URL("$cleanBase/scan/history").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 30000
                readTimeout = 45000
                setRequestProperty("Authorization", "Bearer $token")
            }
            if (conn.responseCode !in 200..299) return@withContext null
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val arr = json.optJSONArray("recent_scans") ?: JSONArray()
            val items = buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        ScanHistoryItem(
                            barcode = obj.optString("barcode"),
                            productName = obj.optString("product_name"),
                            brands = obj.optString("brands"),
                            verdict = obj.optString("verdict"),
                            score = obj.optInt("score")
                        )
                    )
                }
            }
            ScanHistoryData(
                weeklyCount = json.optInt("weekly_count", 0),
                recentScans = items
            )
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun parseScanResult(json: JSONObject): ScanBarcodeResult {
        val prod = json.getJSONObject("product")
        val nut = prod.optJSONObject("nutrition_per_100g") ?: JSONObject()
        val eval = json.getJSONObject("evaluation")

        val allergensArr = prod.optJSONArray("allergens") ?: JSONArray()
        val allergens = (0 until allergensArr.length()).map { allergensArr.optString(it) }

        val flagsArr = prod.optJSONArray("watchlist_flags") ?: JSONArray()
        val flags = (0 until flagsArr.length()).map { i ->
            val obj = flagsArr.getJSONObject(i)
            WatchlistFlag(
                name = obj.optString("name"),
                risk = obj.optString("risk"),
                note = obj.optString("note")
            )
        }

        val readableArr = prod.optJSONArray("readable_ingredients") ?: JSONArray()
        val readableIngredients = (0 until readableArr.length()).map { i ->
            val obj = readableArr.getJSONObject(i)
            ReadableIngredient(
                name = obj.optString("name"),
                risk = obj.optString("risk", "info"),
                explanation = obj.optString("explanation")
            )
        }

        val reasonsArr = eval.optJSONArray("reasons") ?: JSONArray()
        val reasons = (0 until reasonsArr.length()).map { reasonsArr.optString(it) }

        return ScanBarcodeResult(
            source = json.optString("source", "open_food_facts"),
            product = ScannedProduct(
                barcode = prod.optString("barcode"),
                productName = prod.optString("product_name"),
                brands = prod.optString("brands"),
                ingredientsText = prod.optString("ingredients_text"),
                readableIngredients = readableIngredients,
                nutrition = NutritionPer100g(
                    energyKcal = nut.optNullableDouble("energy_kcal"),
                    sugarsG = nut.optNullableDouble("sugars_g"),
                    saltG = nut.optNullableDouble("salt_g"),
                    fatG = nut.optNullableDouble("fat_g"),
                    saturatedFatG = nut.optNullableDouble("saturated_fat_g"),
                    proteinsG = nut.optNullableDouble("proteins_g"),
                    fiberG = nut.optNullableDouble("fiber_g")
                ),
                allergens = allergens,
                watchlistFlags = flags
            ),
            evaluation = ProductEvaluation(
                score = eval.optInt("score", 50),
                verdict = eval.optString("verdict", "Okay"),
                reasons = reasons
            )
        )
    }

    private fun JSONObject.optNullableDouble(key: String): Double? {
        return if (!has(key) || isNull(key)) null else optDouble(key)
    }

    private fun extractDetail(body: String, fallback: String): String {
        return try {
            JSONObject(body).optString("detail", fallback)
        } catch (_: Exception) {
            fallback
        }
    }
}
