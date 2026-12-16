package com.xfin.data.jellyfin

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.Interceptor
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody

/**
 * The SDK's models follow Jellyfin 12, where every media stream must say whether it
 * `IsOriginal`; one without it fails the whole response ("Deserialization failed") and nothing
 * plays. Servers that don't send it yet (Remux before 0.41.1) get the default filled in.
 */
internal object MediaStreamCompatInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val response = chain.proceed(chain.request())
        val type = response.body.contentType()
        if (!response.isSuccessful || type?.subtype?.contains("json", ignoreCase = true) != true) return response
        val text = response.body.string()
        return response.newBuilder().body(fillMissingIsOriginal(text).toResponseBody(type)).build()
    }
}

internal fun fillMissingIsOriginal(json: String): String {
    if (!json.contains("\"$MEDIA_STREAMS\"")) return json
    return try {
        Json.parseToJsonElement(json).withIsOriginal().toString()
    } catch (_: SerializationException) {
        json // Not valid JSON: let the SDK report it.
    }
}

private fun JsonElement.withIsOriginal(): JsonElement = when (this) {
    is JsonArray -> JsonArray(map { it.withIsOriginal() })
    is JsonObject -> JsonObject(
        mapValues { (key, value) ->
            if (key == MEDIA_STREAMS && value is JsonArray) JsonArray(value.map(::withDefault)) else value.withIsOriginal()
        },
    )
    else -> this
}

private fun withDefault(stream: JsonElement): JsonElement =
    if (stream is JsonObject && IS_ORIGINAL !in stream) JsonObject(stream + (IS_ORIGINAL to JsonPrimitive(false))) else stream

private const val MEDIA_STREAMS = "MediaStreams"
private const val IS_ORIGINAL = "IsOriginal"
