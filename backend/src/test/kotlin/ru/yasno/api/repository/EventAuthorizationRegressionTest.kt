package ru.yasno.api.repository

import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertFalse

/**
 * Static regression guard for the cross-SNO privilege-escalation that affected
 * event mutation endpoints.
 *
 * Earlier versions of the rules below short-circuited to `true` when the actor's
 * JWT carried `role == "leader"`. Because `role` describes the actor's relation to
 * SOME SNO (not a platform-wide capability), this allowed a leader of SNO A to
 * edit or delete events of SNO B. The fix is to scope authorisation strictly to
 * the event's SNO via `SnoRepository.canManageSnoContent(...)`.
 *
 * This test does NOT need a database — it inspects the source files directly,
 * so it catches reintroduction during refactors even before runtime tests would.
 *
 * Source-level test rationale: an integration test that actually exercises the
 * route handlers would require Testcontainers + Postgres + Flyway, which is too
 * heavy for a focused regression guard.
 */
class EventAuthorizationRegressionTest {

    private val repoSource: String by lazy { readSource("backend/src/main/kotlin/ru/yasno/api/repository/EventResponsibilityRepository.kt") }
    private val deleteHandlerSource: String by lazy { readSource("backend/src/main/kotlin/ru/yasno/api/routes/EventRoutes.kt") }

    @Test
    fun canEditEvent_doesNotShortCircuitOnGlobalLeaderRole() {
        val body = extractFunctionBody(repoSource, "canEditEvent")
        assertFalse(
            body.contains("globalRole == \"leader\""),
            "REGRESSION: canEditEvent must NOT bypass per-SNO checks for globalRole==\"leader\". " +
                "That earlier bypass let a leader of SNO A edit events of SNO B.",
        )
        assertFalse(
            body.contains("globalRole == \"LEADER\""),
            "REGRESSION: canEditEvent must NOT bypass per-SNO checks for globalRole==\"LEADER\".",
        )
    }

    @Test
    fun canManageResponsibilities_doesNotShortCircuitOnGlobalLeaderRole() {
        val body = extractFunctionBody(repoSource, "canManageResponsibilities")
        assertFalse(
            body.contains("globalRole == \"leader\""),
            "REGRESSION: canManageResponsibilities must NOT bypass per-SNO checks " +
                "for globalRole==\"leader\".",
        )
    }

    @Test
    fun deleteEventHandler_doesNotUseGlobalRoleBypass() {
        // Find the DELETE /events/{id} handler text inside EventRoutes.kt and assert
        // it does not contain the old `principal.role != "leader"` OR-bypass.
        val deleteBlock = extractFirstBlockAfterMarker(
            source = deleteHandlerSource,
            marker = "delete(\"/events/{id}\")",
        )
        assertFalse(
            deleteBlock.contains("principal.role != \"leader\""),
            "REGRESSION: DELETE /events/{id} must NOT short-circuit on principal.role==\"leader\". " +
                "Use SnoRepository.canManageSnoContent(...) only.",
        )
    }

    private fun extractFunctionBody(source: String, functionName: String): String {
        val signaturePrefix = "fun $functionName"
        val signatureIndex = source.indexOf(signaturePrefix)
        require(signatureIndex >= 0) { "Cannot find `fun $functionName` in source" }
        val openBraceIndex = source.indexOf('{', signatureIndex)
        require(openBraceIndex >= 0) { "Cannot find opening brace after `fun $functionName`" }
        return source.substring(signatureIndex, findMatchingClose(source, openBraceIndex))
    }

    private fun extractFirstBlockAfterMarker(source: String, marker: String): String {
        val markerIndex = source.indexOf(marker)
        require(markerIndex >= 0) { "Cannot find marker `$marker` in source" }
        val openBraceIndex = source.indexOf('{', markerIndex)
        require(openBraceIndex >= 0) { "No opening brace after marker `$marker`" }
        return source.substring(markerIndex, findMatchingClose(source, openBraceIndex))
    }

    private fun findMatchingClose(source: String, openBraceIndex: Int): Int {
        var depth = 0
        var i = openBraceIndex
        while (i < source.length) {
            when (source[i]) {
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return i + 1
                }
            }
            i++
        }
        error("Unbalanced braces starting at offset $openBraceIndex")
    }

    private fun readSource(relativePath: String): String {
        // The test runs with working directory = backend/, so strip the leading
        // "backend/" segment when present to locate the file on disk.
        val candidate = listOf(relativePath, relativePath.removePrefix("backend/"))
            .map { Path.of(it) }
            .firstOrNull { Files.exists(it) }
            ?: error(
                "Cannot locate $relativePath; checked relative-to-cwd and relative-to-backend. " +
                    "Working dir is: ${Path.of("").toAbsolutePath()}",
            )
        return Files.readString(candidate)
    }
}
