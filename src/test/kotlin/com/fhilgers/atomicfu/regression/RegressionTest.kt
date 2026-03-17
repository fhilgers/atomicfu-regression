package com.fhilgers.atomicfu.regression

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlin.test.Test
import kotlin.time.measureTimedValue

class RegressionTest {

    @Test
    fun `update MutableStateFlow concurrenctly`() = runTest {
        execute()
    }

    @Test
    fun `update MutableStateFlow concurrenctly using Default Dispatcher`() = runTest {
        withContext(Dispatchers.Default) {
            execute()
        }
    }
}

private suspend fun CoroutineScope.execute() {
    val state = MutableStateFlow(-1)

    (0..<10000)
        .map { index ->
            async {
                state.update { index }
            }
        }
        .awaitAll()
}