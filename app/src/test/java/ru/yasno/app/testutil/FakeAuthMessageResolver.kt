package ru.yasno.app.testutil

import ru.yasno.app.auth.AuthMessageResolver

/**
 * Trivial [AuthMessageResolver] for unit tests: returns the throwable's message verbatim.
 * Tests assert on either the exception type or on raw `error_code` strings — Android Context
 * and resource resolution are not exercised here.
 */
class FakeAuthMessageResolver : AuthMessageResolver {
    override fun resolve(error: Throwable, fallbackRes: Int?): String =
        error.message ?: error::class.java.simpleName
}
