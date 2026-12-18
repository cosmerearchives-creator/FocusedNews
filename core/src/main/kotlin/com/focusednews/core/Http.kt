package com.focusednews.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

internal val lenientJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
    coerceInputValues = true
}

fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(10, TimeUnit.SECONDS)
    .readTimeout(20, TimeUnit.SECONDS)
    .build()

internal suspend fun OkHttpClient.getText(url: okhttp3.HttpUrl, sourceName: String): String =
    withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).header("User-Agent", "FocusedNews/0.1").build()
        try {
            newCall(request).execute().use { response ->
                val body = response.body.string()
                if (response.code == 429) {
                    throw RateLimitedException("$sourceName is busy (too many requests). Try again in a few seconds.")
                }
                if (!response.isSuccessful) {
                    throw NewsSourceException("$sourceName returned HTTP ${response.code}: ${body.take(200)}")
                }
                body
            }
        } catch (e: NewsSourceException) {
            throw e
        } catch (e: Exception) {
            throw NewsSourceException("$sourceName request failed: ${e.message}", e)
        }
    }
