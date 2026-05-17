package ru.yasno.app.testutil

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

suspend fun awaitUntil(
    timeoutMs: Long = 3_000,
    condition: () -> Boolean,
) {
    withContext(Dispatchers.Default.limitedParallelism(1)) {
        withTimeout(timeoutMs) {
            while (!condition()) {
                delay(25)
            }
        }
    }
}
