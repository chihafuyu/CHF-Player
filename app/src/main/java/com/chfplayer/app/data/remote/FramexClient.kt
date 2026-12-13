package com.chfplayer.app.data.remote

import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Tiny HTTP client for the frameXTV mirrors.
 *
 * Mirrors (same behavior as the website's own failover): when a request
 * fails, the next mirror is tried and the last working one is remembered.
 * Anime endpoints live under `{base}/anime`, selected with [anime] = true.
 */
class FramexClient {
    val json: Json =
        Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
        }

    private val http: OkHttpClient =
        OkHttpClient
            .Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .callTimeout(40, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                chain.proceed(
                    chain
                        .request()
                        .newBuilder()
                        .header(
                            "User-Agent",
                            "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 " +
                                "(KHTML, like Gecko) Chrome/140.0 Mobile Safari/537.36 CHFPlayer/1.0",
                        ).header("Accept", "application/json")
                        .build(),
                )
            }.build()

    private val bases =
        listOf(
            "https://api.framextv.tech",
            "https://api.framextv.fun",
            "https://api.framextv.xyz",
            "https://api.framextv.pro",
            "https://api.framextv.cc",
        )

    @Volatile
    private var activeIndex = 0

    suspend fun <T> get(
        path: String,
        anime: Boolean = false,
        params: List<Pair<String, String?>> = emptyList(),
        decode: (String) -> T,
    ): T =
        withContext(Dispatchers.IO) {
            val order = listOf(activeIndex) + bases.indices.filter { it != activeIndex }
            var lastError: Exception? = null
            for (index in order) {
                try {
                    val result = executeOnce(bases[index], path, anime, params, decode)
                    activeIndex = index
                    return@withContext result
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    lastError = e
                }
            }
            throw lastError ?: IOException("All mirrors failed for $path")
        }

    private fun <T> executeOnce(
        base: String,
        path: String,
        anime: Boolean,
        params: List<Pair<String, String?>>,
        decode: (String) -> T,
    ): T {
        val root = if (anime) "$base/anime" else base
        val urlBuilder = "$root$path".toHttpUrl().newBuilder()
        params.forEach { (name, value) -> if (value != null) urlBuilder.addQueryParameter(name, value) }
        val request =
            Request
                .Builder()
                .url(urlBuilder.build())
                .get()
                .build()
        http.newCall(request).execute().use { response ->
            val body = response.body?.string()
            if (!response.isSuccessful) throw IOException("HTTP ${response.code} for $path")
            if (body.isNullOrBlank()) throw IOException("Empty response for $path")
            return decode(body)
        }
    }
}
