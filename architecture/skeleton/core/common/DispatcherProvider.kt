package app.yasno.core.common

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/**
 * Dispatcher abstraction for testable coroutine dispatching.
 * In tests: pass DispatcherProvider(testDispatcher, testDispatcher, testDispatcher)
 *
 * Hilt provision is in [DispatcherModule].
 */
data class DispatcherProvider(
    val main: CoroutineDispatcher = Dispatchers.Main,
    val io: CoroutineDispatcher = Dispatchers.IO,
    val default: CoroutineDispatcher = Dispatchers.Default,
)
