package ru.yasno.api.routes

import io.ktor.http.HttpStatusCode
import io.ktor.server.auth.authenticate
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import ru.yasno.api.model.CreateUniversityRequest
import ru.yasno.api.repository.UniversityRepository

fun Route.universityRoutes() {
    authenticate("auth-jwt") {
        route("/api/v1/universities") {
            get {
                val query = call.request.queryParameters["q"]
                call.respond(UniversityRepository.findAll(query))
            }

            post {
                val request = call.receive<CreateUniversityRequest>()
                val outcome = UniversityRepository.findOrCreate(request)
                call.respond(
                    if (outcome.created) HttpStatusCode.Created else HttpStatusCode.OK,
                    outcome.university,
                )
            }
        }
    }
}
