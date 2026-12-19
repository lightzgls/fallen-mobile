package com.fallen.data.remote.callable

import com.fallen.core.errors.LearningException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class CommandReceiptsTest {
    private val requests = mutableListOf<Pair<String, Map<String, Any?>>>()

    /** The first submission gets no answer; [status] is what the backend says about it afterwards. */
    private fun receipts(status: Map<String, Any?>) = CommandReceipts(LearningCallable { name, payload ->
        requests += name to payload
        when {
            name == "getCommandStatus" -> status
            requests.size == 1 -> throw LearningException("UNAVAILABLE")
            else -> mapOf("jobId" to "job-2")
        }
    })

    private fun submit(status: Map<String, Any?>) = runBlocking {
        receipts(status).submit("requestDeletion", "command-1", mapOf("reason" to "test"), "commandId")
    }

    @Test fun aWriteThatArrivedIsNotSentAgain() {
        assertEquals(mapOf("jobId" to "job-1"), submit(mapOf("status" to "SUCCEEDED", "receipt" to mapOf("jobId" to "job-1"))))
        assertEquals(listOf("requestDeletion", "getCommandStatus"), requests.map { it.first })
        assertEquals(mapOf("commandId" to "command-1"), requests.last().second)
    }

    @Test fun aWriteThatNeverArrivedIsSentAgainUnchanged() {
        assertEquals(mapOf("jobId" to "job-2"), submit(mapOf("status" to "ABSENT")))
        assertEquals(requests.first(), requests.last())
        assertEquals("command-1", requests.last().second["commandId"])
    }
}
