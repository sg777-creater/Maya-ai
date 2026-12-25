package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.GeneratedReplyBundle
import com.example.data.ReplyLanguage
import com.example.data.ReplyTone
import com.example.data.safeEnumValueOf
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
import kotlin.math.max

class MayaAiEngine {

    private val replySchema = Schema.obj(
        properties = mapOf(
            "detectedLanguage" to Schema.enumeration(
                values = listOf("HINGLISH", "HINDI", "ENGLISH"),
                description = "Primary language used in the generated replies"
            ),
            "summary" to Schema.string(description = "1-line context summary of what the sender wants"),
            "reasoning" to Schema.string(description = "Short explanation of why these replies fit the tone and language"),
            "confidence" to Schema.double(description = "Confidence score from 0.0 to 1.0"),
            "replies" to Schema.array(
                items = Schema.string(),
                description = "Exactly 3 natural, ready-to-send WhatsApp replies ordered from best match to alternative"
            ),
        )
    )

    private val systemPrompt = content {
        text(
            """
            You are Maya, a warm, street-smart, privacy-conscious Android messaging assistant helping the user reply on WhatsApp and read screen context.
            Rules:
            - Match the requested language naturally:
              * HINGLISH: Everyday Indian Roman-script mix (e.g., "Haan bilkul, 5 baje milte hain!", "Thoda busy hoon abhi, thodi der mein call karta hoon"). Keep it authentic, never robotic or overly formal.
              * HINDI: Natural Devanagari script Hindi suitable for WhatsApp.
              * ENGLISH: Crisp, natural conversational English.
              * AUTO_DETECT: Mirror the sender's script and language seamlessly.
            - If a screenshot is attached, read visible chat bubbles, images, payment confirmations, addresses, or dates carefully before drafting.
            - Keep each reply concise (1-2 short sentences), polite, and free of placeholders like "[insert time]".
            - Never invent facts, commit to money transfers, or leak sensitive information.
            - Always output exactly 3 distinct reply options.
            """.trimIndent()
        )
    }

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = replySchema
        maxOutputTokens = 4096
        temperature = 0.65f
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = buildConfig(level),
            systemInstruction = systemPrompt,
        )

    private val primaryModel by lazy {
        createModel(modelName = PRIMARY_MODEL_NAME, level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createModel(modelName = FALLBACK_MODEL_NAME, level = ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_REGEX.containsMatchIn(message) ||
                TRANSIENT_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel, String) -> T,
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) {
                block(primaryModel, PRIMARY_MODEL_NAME)
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; switching to fallback", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient failure; switching to fallback", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) {
            block(fallbackModel, FALLBACK_MODEL_NAME)
        }
    }

    suspend fun generateReplies(
        contactName: String,
        messageText: String,
        sourceApp: String,
        preferredLanguage: ReplyLanguage,
        tone: ReplyTone,
        customPersona: String = "",
        screenshot: Bitmap? = null,
        onStreamProgress: (Int) -> Unit = {},
    ): Result<GeneratedReplyBundle> {
        return try {
            val scaledBitmap = screenshot?.let { scaleDownIfNeeded(it, MAX_IMAGE_DIMENSION) }
            val promptText = buildString {
                appendLine("Source app: $sourceApp")
                appendLine("Contact / sender: ${contactName.ifBlank { "Friend" }}")
                appendLine("Requested reply language: ${preferredLanguage.name} (${preferredLanguage.hint})")
                appendLine("Requested tone: ${tone.label}")
                if (customPersona.isNotBlank()) {
                    appendLine("Custom contact rule / persona: $customPersona")
                }
                if (messageText.isNotBlank()) {
                    appendLine("Latest message / context thread:")
                    appendLine(messageText.trim())
                } else {
                    appendLine("No text provided; infer the message thread directly from the attached screenshot.")
                }
                appendLine("Draft 3 natural reply options in the requested style.")
            }

            val promptContent = content {
                text(promptText)
                if (scaledBitmap != null) {
                    image(scaledBitmap)
                }
            }

            val (jsonString, usedModel) = runWithFallback { model, modelName ->
                val buffer = StringBuilder()
                model.generateContentStream(promptContent).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                        onStreamProgress(buffer.length)
                    }
                }
                buffer.toString() to modelName
            }

            if (jsonString.isBlank()) {
                return Result.failure(IllegalStateException("Maya received an empty response from Gemini."))
            }

            val json = JSONObject(jsonString)
            val detectedLangRaw = json.optString("detectedLanguage", preferredLanguage.name)
            val detectedLang = safeEnumValueOf(detectedLangRaw, preferredLanguage)
            val summary = json.optString("summary", "Context analyzed").trim()
            val reasoning = json.optString("reasoning", "").trim()
            val confidence = json.optDouble("confidence", 0.85).coerceIn(0.0, 1.0)
            val repliesArray = json.optJSONArray("replies")
            val replies = buildList {
                if (repliesArray != null) {
                    for (i in 0 until repliesArray.length()) {
                        val candidate = repliesArray.optString(i).trim()
                        if (candidate.isNotEmpty()) add(candidate)
                    }
                }
            }

            if (replies.isEmpty()) {
                return Result.failure(IllegalStateException("No reply suggestions were generated."))
            }

            Result.success(
                GeneratedReplyBundle(
                    detectedLanguage = detectedLang,
                    summary = summary,
                    reasoning = reasoning,
                    confidence = confidence,
                    replies = replies.take(3),
                    modelUsed = usedModel,
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI generation timed out after fallback attempt", e)
            Result.failure(Exception("Reply generation timed out. Check your connection and try again.", e))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to generate Maya replies", e)
            Result.failure(e)
        }
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val largest = max(bitmap.width, bitmap.height)
        if (largest <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / largest.toFloat()
        val width = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val height = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, width, height, true)
    }

    companion object {
        private const val TAG = "MayaAiEngine"
        private const val PRIMARY_MODEL_NAME = "gemini-4-hydrogen"
        private const val FALLBACK_MODEL_NAME = "gemini-3.5-flash-lite"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L
        private const val MAX_IMAGE_DIMENSION = 1280

        private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_PHRASES = listOf(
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
    }
}
