package ru.yasno.api.config

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class DatabaseConfigTest {

    @Test
    fun validateDatabasePassword_rejectsBlankPassword() {
        assertFailsWith<IllegalStateException> {
            validateDatabasePassword(" ", isDevelopmentMode = false)
        }
    }

    @Test
    fun validateDatabasePassword_rejectsKnownDefaultOutsideDevelopmentMode() {
        assertFailsWith<IllegalStateException> {
            validateDatabasePassword("yasno_secret", isDevelopmentMode = false)
        }
    }

    @Test
    fun validateDatabasePassword_acceptsDevPasswordInDevelopmentMode() {
        assertEquals(
            "yasno_local_dev_password",
            validateDatabasePassword("yasno_local_dev_password", isDevelopmentMode = true),
        )
    }

    @Test
    fun resolveDatabasePassword_rejectsConfigFallbackOutsideDevelopmentMode() {
        assertFailsWith<IllegalStateException> {
            resolveDatabasePassword(
                envPassword = null,
                configPassword = "strong_config_database_password",
                isDevelopmentMode = false,
            )
        }
    }

    @Test
    fun parseDatabaseBaselineOnMigrate_defaultsToFalse() {
        assertEquals(false, parseDatabaseBaselineOnMigrate(null))
        assertEquals(false, parseDatabaseBaselineOnMigrate(""))
        assertEquals(false, parseDatabaseBaselineOnMigrate("false"))
        assertEquals(false, parseDatabaseBaselineOnMigrate("0"))
    }

    @Test
    fun parseDatabaseBaselineOnMigrate_acceptsTruthyValues() {
        assertEquals(true, parseDatabaseBaselineOnMigrate("true"))
        assertEquals(true, parseDatabaseBaselineOnMigrate("1"))
        assertEquals(true, parseDatabaseBaselineOnMigrate("YES"))
        assertEquals(true, parseDatabaseBaselineOnMigrate(" on "))
    }

    @Test
    fun parseDatabaseBaselineOnMigrate_rejectsUnknownValues() {
        assertFailsWith<IllegalStateException> {
            parseDatabaseBaselineOnMigrate("sometimes")
        }
    }
}
