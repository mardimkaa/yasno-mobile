package ru.yasno.api.plugins

import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.install
import io.ktor.server.plugins.conditionalheaders.ConditionalHeaders
import io.ktor.server.response.etag
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.util.AttributeKey
import java.security.MessageDigest

/**
 * Wires global ConditionalHeaders so the framework auto-applies If-None-Match logic
 * when handlers set ETag via [respondWithCache].
 */
fun Application.configureCaching() {
    install(ConditionalHeaders)
}

/**
 * Tag for the most recent caching directive applied to a response. Used in tests.
 */
val CacheControlAttr: AttributeKey<String> = AttributeKey("cache-control")

/**
 * Compute a stable ETag for [payload] (any object via toString()) and respond with the given body.
 *
 * Pattern:
 * - Read incoming `If-None-Match`; if matches computed tag, respond 304.
 * - Otherwise set `ETag` and `Cache-Control: private, max-age=<ttl>` headers.
 *
 * For collections, callers should pass a stable signature like
 * `"max=${maxUpdatedAt.toEpochMilli()}-n=$count"` rather than the whole serialized list.
 */
suspend inline fun <reified T : Any> ApplicationCall.respondWithCache(
    etagSeed: String,
    cacheTtlSeconds: Int,
    body: T,
) {
    val etag = computeWeakEtag(etagSeed)
    val incoming = request.headers[HttpHeaders.IfNoneMatch]?.trim('"', 'W', '/')
    val cacheControl = "private, max-age=$cacheTtlSeconds"
    response.header(HttpHeaders.CacheControl, cacheControl)
    attributes.put(CacheControlAttr, cacheControl)

    if (incoming != null && incoming == etag) {
        response.etag(etag)
        respond(HttpStatusCode.NotModified)
        return
    }
    response.etag(etag)
    respond(body)
}

fun computeWeakEtag(seed: String): String {
    val digest = MessageDigest.getInstance("SHA-1")
    val bytes = digest.digest(seed.toByteArray(Charsets.UTF_8))
    return bytes.joinToString("") { "%02x".format(it) }.substring(0, 16)
}

/**
 * TTL constants in seconds. Mirrors the client TTL table; both ends must agree.
 */
object CacheTtl {
    const val FEED_S = 30
    const val WALL_S = 30
    const val PROFILE_S = 5 * 60
    const val SNO_DETAIL_S = 5 * 60
    const val SNO_LIST_S = 5 * 60
    const val EVENT_S = 60
    const val EVENT_CATALOG_S = 60
    const val UNIVERSITY_S = 60 * 60
    const val COMMENTS_S = 30
}
