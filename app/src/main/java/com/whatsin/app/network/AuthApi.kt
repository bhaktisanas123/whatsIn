package com.whatsin.app.network

import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class UserProfile(
    val id: String,
    val name: String,
    val email: String,
    val phone: String,
    val gender: String,
    val dob: String,
    val age: Int
)

sealed interface AuthOutcome {
    data class Success(val token: String, val user: UserProfile) : AuthOutcome
    data class Failure(val message: String) : AuthOutcome
}

object AuthApi {
    /** Registers a new account and returns the created user + JWT token. */
    suspend fun register(
        baseUrl: String,
        name: String,
        email: String,
        phone: String,
        gender: String,
        dob: String,
        password: String
    ): AuthOutcome {
        val payload = JSONObject().apply {
            put("name", name.trim())
            put("email", email.trim().lowercase())
            put("phone", phone.trim())
            put("gender", gender)
            put("dob", dob)
            put("password", password)
        }
        return postAuth(baseUrl, "/auth/register", payload)
    }

    /** Authenticates an existing user using email and password. */
    suspend fun login(
        baseUrl: String,
        email: String,
        password: String
    ): AuthOutcome {
        val payload = JSONObject().apply {
            put("email", email.trim().lowercase())
            put("password", password)
        }
        return postAuth(baseUrl, "/auth/login", payload)
    }

    private suspend fun postAuth(
        rawBaseUrl: String,
        path: String,
        payload: JSONObject
    ): AuthOutcome = withContext(Dispatchers.IO) {
        val cleanBase = rawBaseUrl.trim().trimEnd('/')
        if (cleanBase.isEmpty()) {
            return@withContext AuthOutcome.Failure("Please enter a valid backend URL.")
        }

        var conn: HttpURLConnection? = null
        try {
            conn = (URL("$cleanBase$path").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 30000
                readTimeout = 45000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }

            conn.outputStream.use { os ->
                os.write(payload.toString().toByteArray(Charsets.UTF_8))
            }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()

            if (code in 200..299) {
                val json = JSONObject(body)
                val userJson = json.getJSONObject("user")
                val user = UserProfile(
                    id = userJson.optString("id"),
                    name = userJson.optString("name"),
                    email = userJson.optString("email"),
                    phone = userJson.optString("phone"),
                    gender = userJson.optString("gender"),
                    dob = userJson.optString("dob"),
                    age = userJson.optInt("age")
                )
                AuthOutcome.Success(token = json.optString("token"), user = user)
            } else {
                AuthOutcome.Failure(extractErrorMessage(code, body))
            }
        } catch (e: Exception) {
            AuthOutcome.Failure("Network error: ${e.localizedMessage ?: "could not reach server"}")
        } finally {
            conn?.disconnect()
        }
    }

    private fun extractErrorMessage(code: Int, body: String): String {
        return try {
            val json = JSONObject(body)
            val detail = json.opt("detail")
            when (detail) {
                is String -> detail
                is JSONArray -> {
                    val first = detail.optJSONObject(0)
                    first?.optString("msg") ?: "Invalid input ($code)"
                }
                else -> "Request failed ($code)"
            }
        } catch (_: Exception) {
            "Request failed ($code)"
        }
    }
}
