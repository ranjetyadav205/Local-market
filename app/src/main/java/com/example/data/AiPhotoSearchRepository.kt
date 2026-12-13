package com.example.data

import android.graphics.Bitmap
import android.util.Log
import com.example.domain.model.MarketplaceCategories
import com.example.domain.model.PhotoSearchAnalysis
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "AiPhotoSearchRepo"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class AiPhotoSearchRepository {
    private val photoSearchSchema = Schema.obj(
        properties = mapOf(
            "itemName" to Schema.string(description = "Short, clear product name of the main object in the photo"),
            "category" to Schema.enumeration(
                values = MarketplaceCategories.all,
                description = "Closest matching local marketplace category"
            ),
            "keywords" to Schema.array(
                items = Schema.string(),
                description = "3 to 6 lowercase search keywords describing the product, material, or brand/type"
            ),
            "summary" to Schema.string(description = "One-sentence description of what the buyer is looking for")
        )
    )

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = photoSearchSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun analyzeProductPhoto(bitmap: Bitmap): Result<PhotoSearchAnalysis> {
        return try {
            val prompt = content {
                image(bitmap)
                text(
                    "Identify the product in this photo that a shopper wants to buy from a local neighborhood shop. " +
                        "Return the itemName, closest category from the schema enum, 3-6 search keywords, and a concise 1-sentence summary."
                )
            }

            val jsonString = runWithFallback { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                    }
                }
                buffer.toString()
            }

            if (jsonString.isBlank()) {
                return Result.failure(IllegalStateException("AI photo analysis returned an empty response."))
            }

            val json = JSONObject(jsonString)
            val itemName = json.optString("itemName", "Local Product").ifBlank { "Local Product" }
            val category = json.optString("category", MarketplaceCategories.all.first())
            val keywordsArray = json.optJSONArray("keywords")
            val keywords = buildList {
                if (keywordsArray != null) {
                    for (i in 0 until keywordsArray.length()) {
                        val kw = keywordsArray.optString(i).trim().lowercase()
                        if (kw.isNotBlank()) add(kw)
                    }
                }
            }
            val summary = json.optString("summary", "Looking for $itemName in nearby shops.")

            Result.success(
                PhotoSearchAnalysis(
                    itemName = itemName,
                    category = category,
                    keywords = keywords,
                    summary = summary
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Photo search timed out after fallback attempt", e)
            Result.failure(IllegalStateException("Photo analysis timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to analyze photo with Gemini", e)
            Result.failure(e)
        }
    }
}
