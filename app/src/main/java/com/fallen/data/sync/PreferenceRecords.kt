package com.fallen.data.sync

import android.content.Context
import com.fallen.data.game.SurvivalSaves
import com.fallen.data.preferences.LocalAdaptiveFeedbackStore
import com.fallen.data.preferences.LocalLearnerProfileStore
import com.fallen.data.preferences.OnboardingDraftStore
import com.fallen.data.preferences.PreferencesFile

/** Interests, level, finished sessions, words seen in suggestions, and Survival runs. */
internal class PreferenceRecords(context: Context) : SyncedRecords {
    private val profiles = PreferencesFile.get(context, LocalLearnerProfileStore.FILE)
    private val drafts = PreferencesFile.get(context, OnboardingDraftStore.FILE)
    private val feedback = PreferencesFile.get(context, LocalAdaptiveFeedbackStore.FILE)
    private val survival = PreferencesFile.get(context, SurvivalSaves.FILE)

    /** The documents kept as text, by the name of their row. */
    private fun documents(owner: String) = mapOf(
        "profile" to (profiles to LocalLearnerProfileStore.key(owner)),
        "interests" to (drafts to OnboardingDraftStore.key(owner)),
        OUTCOMES to (feedback to LocalAdaptiveFeedbackStore.outcomesKey(owner)),
        "survivalEndless" to (survival to SurvivalSaves.endlessKey(owner)),
        "survivalJourney" to (survival to SurvivalSaves.journeyKey(owner)),
    )

    override suspend fun read(owner: String): Map<RowKey, String> = buildMap {
        documents(owner).forEach { (name, at) -> at.first.string(at.second)?.let { put(RowKey(COLLECTION, name), it) } }
        val record = survival.int(SurvivalSaves.recordKey(owner), 0)
        if (record > 0) put(RowKey(COLLECTION, SURVIVAL_RECORD), record.toString())
        if (survival.boolean(SurvivalSaves.bossKey(owner), false)) put(RowKey(COLLECTION, SURVIVAL_BOSS), "true")
        feedback.stringSet(LocalAdaptiveFeedbackStore.encounteredKey(owner)).forEach { put(RowKey(ENCOUNTERED, it), "true") }
    }

    override suspend fun write(owner: String, changes: Map<RowKey, RowChange>): Set<RowKey> {
        val own = changes.filterKeys { it.collection == COLLECTION || it.collection == ENCOUNTERED }
        if (own.isEmpty()) return emptySet()
        val current = read(owner)
        val skipped = own.filter { (key, change) -> current[key] != change.from }.keys
        val applied = own - skipped
        val documents = documents(owner)
        for ((key, change) in applied.filterKeys { it.collection == COLLECTION }) {
            val value = change.to
            when (key.key) {
                SURVIVAL_RECORD -> survival.commit { put(SurvivalSaves.recordKey(owner), value?.toInt() ?: 0) }
                SURVIVAL_BOSS -> survival.commit { put(SurvivalSaves.bossKey(owner), value != null) }
                else -> documents[key.key]?.let { (file, at) -> file.commit { put(at, value) } }
            }
        }
        val (seen, forgotten) = applied.filterKeys { it.collection == ENCOUNTERED }.entries.partition { it.value.to != null }
        if (seen.isNotEmpty() || forgotten.isNotEmpty()) feedback.commit {
            val key = LocalAdaptiveFeedbackStore.encounteredKey(owner)
            put(key, feedback.stringSet(key) + seen.map { it.key.key } - forgotten.map { it.key.key }.toSet())
        }
        return skipped
    }

    companion object {
        const val COLLECTION = "records"
        const val ENCOUNTERED = "encountered"
        const val OUTCOMES = "outcomes"
        const val SURVIVAL_RECORD = "survivalRecord"
        const val SURVIVAL_BOSS = "survivalBoss"
    }
}
