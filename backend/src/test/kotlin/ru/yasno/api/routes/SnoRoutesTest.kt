package ru.yasno.api.routes

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import io.ktor.client.call.body
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.http.HttpStatusCode
import io.ktor.server.config.MapApplicationConfig
import io.ktor.server.routing.routing
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import java.util.Date
import kotlin.test.Test
import kotlin.test.assertEquals
import ru.yasno.api.plugins.configureSecurity
import ru.yasno.api.plugins.configureSerialization
import ru.yasno.api.plugins.configureStatusPages
import ru.yasno.api.repository.SnoMembershipRequestDataSource
import ru.yasno.api.repository.SnoMembershipRequestResult

class SnoRoutesTest {
    @Test
    fun cabinetRoutes_areRegisteredBehindAuth() = testApplication {
        environment {
            config = MapApplicationConfig(
                "ktor.development" to "true",
                "jwt.secret" to "test-jwt-secret-for-unit-tests-32chars!!",
                "jwt.issuer" to "yasno-api",
                "jwt.audience" to "yasno-android",
                "jwt.realm" to "yasno",
                "jwt.accessTokenExpireMs" to "3600000",
                "jwt.refreshTokenExpireMs" to "2592000000",
            )
        }
        application {
            configureSerialization()
            configureStatusPages()
            configureSecurity()
            routing {
                snoRoutes()
            }
        }

        assertEquals(HttpStatusCode.Unauthorized, client.get("/api/v1/sno/sno-1/upcoming-events").status)
        assertEquals(HttpStatusCode.Unauthorized, client.get("/api/v1/sno/sno-1/cabinet/summary").status)
        assertEquals(HttpStatusCode.Unauthorized, client.get("/api/v1/sno/sno-1/audit").status)
    }

    @Test
    fun membershipRoute_returnsCreatedForNewRequest() = testApplication {
        installSnoRoute(FakeSnoMembershipRequestDataSource(SnoMembershipRequestResult.Created))
        val token = testAccessToken("user-1")

        val response = client.post("/api/v1/sno/sno-1/membership") {
            bearerAuth(token)
        }

        assertEquals(HttpStatusCode.Created, response.status)
    }

    @Test
    fun membershipRoute_rejectsMissingTokenBeforeRepositoryAccess() = testApplication {
        val repository = FakeSnoMembershipRequestDataSource(SnoMembershipRequestResult.Created)
        installSnoRoute(repository)

        val response = client.post("/api/v1/sno/sno-1/membership")

        assertEquals(HttpStatusCode.Unauthorized, response.status)
        assertEquals(null, repository.lastCall)
    }

    @Test
    fun membershipRoute_mapsActiveRelationToConflict() = testApplication {
        installSnoRoute(FakeSnoMembershipRequestDataSource(SnoMembershipRequestResult.BlockedByActiveRelation))
        val token = testAccessToken("user-1")

        val response = client.post("/api/v1/sno/sno-1/membership") {
            bearerAuth(token)
        }

        assertEquals(HttpStatusCode.Conflict, response.status)
        assertEquals(
            """{"error":"User already has an active SNO relation or membership request"}""",
            response.body<String>(),
        )
    }

    @Test
    fun membershipRoute_mapsMissingSnoToNotFound() = testApplication {
        installSnoRoute(FakeSnoMembershipRequestDataSource(SnoMembershipRequestResult.SnoNotFound))
        val token = testAccessToken("user-1")

        val response = client.post("/api/v1/sno/missing-sno/membership") {
            bearerAuth(token)
        }

        assertEquals(HttpStatusCode.NotFound, response.status)
        assertEquals("""{"error":"SNO not found"}""", response.body<String>())
    }

    private fun testAccessToken(userId: String): String =
        JWT.create()
            .withIssuer("yasno-api")
            .withAudience("yasno-android")
            .withSubject(userId)
            .withClaim("type", "access")
            .withClaim("role", "student")
            .withExpiresAt(Date(System.currentTimeMillis() + 3_600_000))
            .sign(Algorithm.HMAC256("test-jwt-secret-for-unit-tests-32chars!!"))

    private fun ApplicationTestBuilder.installSnoRoute(
        membershipRequestDataSource: SnoMembershipRequestDataSource = FakeSnoMembershipRequestDataSource(
            SnoMembershipRequestResult.Created,
        ),
    ) {
        environment {
            config = MapApplicationConfig(
                "ktor.development" to "true",
                "jwt.secret" to "test-jwt-secret-for-unit-tests-32chars!!",
                "jwt.issuer" to "yasno-api",
                "jwt.audience" to "yasno-android",
                "jwt.realm" to "yasno",
                "jwt.accessTokenExpireMs" to "3600000",
                "jwt.refreshTokenExpireMs" to "2592000000",
            )
        }
        application {
            configureSerialization()
            configureStatusPages()
            configureSecurity()
            routing {
                snoRoutes(membershipRequestDataSource)
            }
        }
    }
}

private class FakeSnoMembershipRequestDataSource(
    private val result: SnoMembershipRequestResult,
) : SnoMembershipRequestDataSource {
    var lastCall: Pair<String, String>? = null

    override fun requestMembership(
        snoId: String,
        userId: String,
    ): SnoMembershipRequestResult {
        lastCall = snoId to userId
        return result
    }
}
