package com.fallen.data.game

import android.content.Context
import com.fallen.data.preferences.PreferencesFile

/** Where each learner's Survival runs and best result are kept. The names predate Journey running on the device. */
internal class SurvivalSaves(context: Context) {
    private val file = PreferencesFile.get(context, FILE)

    /** Hands [from]'s runs to [to], who keeps a run of their own and the better record. */
    suspend fun move(from: String, to: String) {
        val moved = listOf(endlessKey(from) to endlessKey(to), journeyKey(from) to journeyKey(to))
            .mapNotNull { (old, new) -> file.string(old)?.let { Triple(old, new, it) } }
        val record = file.int(recordKey(from), 0)
        val boss = file.boolean(bossKey(from), false)
        if (moved.isEmpty() && record == 0 && !boss) return
        file.commit {
            for ((old, new, run) in moved) {
                if (file.string(new) == null) put(new, run)
                remove(old)
            }
            put(recordKey(to), maxOf(file.int(recordKey(to), 0), record))
            if (boss) put(bossKey(to), true)
            remove(recordKey(from))
            remove(bossKey(from))
        }
    }

    suspend fun clear(owner: String) = file.commit {
        listOf(endlessKey(owner), journeyKey(owner), recordKey(owner), bossKey(owner)).forEach(::remove)
    }

    companion object {
        const val FILE = "endless_offline"
        fun endlessKey(owner: String) = "run:$owner"
        fun journeyKey(owner: String) = "journey:$owner"
        fun recordKey(owner: String) = "record:$owner"
        fun bossKey(owner: String) = "journeyBoss:$owner"
    }
}
