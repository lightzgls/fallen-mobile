package com.fallen.data.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import com.fallen.data.database.LearnerDataChanges
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private val AFTER_CHANGE = 3.seconds
private val FIRST_RETRY = 15.seconds
private val LAST_RETRY = 5.minutes

/** Syncs [owner] now, whenever the network comes back and a few seconds after a change, until cancelled. */
@OptIn(FlowPreview::class)
internal suspend fun LearnerDataSync.keepUpToDate(owner: String, network: Flow<Unit>): Unit = coroutineScope {
    val wake = Channel<Unit>(Channel.CONFLATED)
    var pull = true
    launch {
        network.collect {
            pull = true
            wake.send(Unit)
        }
    }
    launch { LearnerDataChanges.revision.drop(1).debounce(AFTER_CHANGE).collect { wake.send(Unit) } }
    var retry = FIRST_RETRY
    while (true) {
        try {
            val pulls = pull
            pull = false
            sync(owner, pulls)
            retry = FIRST_RETRY
            wake.receive()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Nothing on screen waits for this; what is pending stays on the device.
            pull = true
            withTimeoutOrNull(retry) { wake.receive() }
            retry = minOf(retry * 2, LAST_RETRY)
        }
    }
}

/** Emits when the device has a network to use: at once when there is one, and each time one returns. */
internal fun networkAvailable(context: Context): Flow<Unit> = callbackFlow {
    val manager = context.getSystemService(ConnectivityManager::class.java)
    val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            trySend(Unit)
        }
    }
    manager.registerDefaultNetworkCallback(callback)
    awaitClose { manager.unregisterNetworkCallback(callback) }
}
