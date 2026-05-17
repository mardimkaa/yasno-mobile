package ru.yasno.api.plugins

import io.ktor.server.http.content.staticFiles
import io.ktor.server.application.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import ru.yasno.api.model.AssetLinkStatement
import ru.yasno.api.model.AssetLinkTarget
import ru.yasno.api.model.HealthResponse
import ru.yasno.api.routes.*
import ru.yasno.api.service.GoogleAuthService
import ru.yasno.api.service.VkAuthService

fun Application.configureRouting() {
    routing {
        // ── Health check (no auth) ───────────────────────────
        systemRoutes(this@configureRouting)
        staticFiles("/uploads", resolveUploadsRoot())

        // ── API v1 routes ────────────────────────────────────
        authRoutes(
            googleAuthService = GoogleAuthService.default(environment),
            vkAuthService = VkAuthService.default(environment),
        )
        userRoutes(vkAuthService = VkAuthService.default(environment))
        eventRoutes()
        universityRoutes()
        snoRoutes()
        uploadRoutes()
        notificationRoutes()
        socialRoutes()
        chatRoutes()
    }
}

fun Routing.systemRoutes(application: Application) {
    get("/health") {
        call.respond(HealthResponse())
    }

    get("/.well-known/assetlinks.json") {
        call.respond(application.buildAssetLinkStatements())
    }
}

private fun Application.buildAssetLinkStatements(): List<AssetLinkStatement> {
    val config = environment.config
    val releasePackage = System.getenv("ANDROID_ASSETLINKS_RELEASE_PACKAGE")
        ?: config.propertyOrNull("android.assetlinks.releasePackage")?.getString()
        ?: "ru.yasno.app"
    val releaseFingerprints = readFingerprints(
        System.getenv("ANDROID_ASSETLINKS_RELEASE_SHA256")
            ?: config.propertyOrNull("android.assetlinks.releaseSha256")?.getString(),
    )
    val debugPackage = System.getenv("ANDROID_ASSETLINKS_DEBUG_PACKAGE")
        ?: config.propertyOrNull("android.assetlinks.debugPackage")?.getString()
        ?: "ru.yasno.app.debug"
    val debugFingerprints = readFingerprints(
        System.getenv("ANDROID_ASSETLINKS_DEBUG_SHA256")
            ?: config.propertyOrNull("android.assetlinks.debugSha256")?.getString(),
    )

    return buildList {
        if (releaseFingerprints.isNotEmpty()) {
            add(
                AssetLinkStatement(
                    target = AssetLinkTarget(
                        packageName = releasePackage,
                        sha256CertFingerprints = releaseFingerprints,
                    ),
                ),
            )
        }
        if (debugFingerprints.isNotEmpty()) {
            add(
                AssetLinkStatement(
                    target = AssetLinkTarget(
                        packageName = debugPackage,
                        sha256CertFingerprints = debugFingerprints,
                    ),
                ),
            )
        }
    }
}

private fun readFingerprints(raw: String?): List<String> =
    raw
        ?.split(",")
        ?.map { it.trim() }
        ?.filter { it.isNotBlank() }
        .orEmpty()
