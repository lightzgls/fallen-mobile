package com.fallen.data.learner

import com.fallen.data.database.LocalLearningState
import com.fallen.data.database.Membership
import com.fallen.data.database.OfflineTopic
import com.fallen.data.database.ReviewPlan
import com.fallen.data.database.TopicMemory
import com.fallen.data.database.activityKey
import com.fallen.domain.model.*
import com.fallen.domain.port.RemoteMembership

internal const val placeKey = "vocabulary"
/** Stands for everything an older account studied before its devices counted for themselves. */
private const val ACCOUNT_DEVICE = "account"

/** Moves everything [guest] learned into [account]; what both know keeps the further progress. */
internal fun moveLearning(guest: LocalLearningState, account: LocalLearningState) {
    guest.words.forEach { (id, word) ->
        if ((account.words[id]?.version ?: 0) <= word.version) account.words[id] = word
    }
    guest.deckSources.forEach { (key, content) ->
        if (key !in account.places) {
            account.deckSources[key] = content
            if (key in guest.places) account.places[key] = guest.places[key]
            account.placeVersions[key] = (account.placeVersions[key] ?: 0) + 1
        }
    }
    guest.rememberedDays.forEach { (id, day) -> account.rememberedDays.merge(id, day, ::minOf) }
    guest.activityDays.forEach { (day, count) -> account.activityDays.merge(day, count, Int::plus) }
    guest.activityKinds.forEach { (key, count) -> account.activityKinds.merge(key, count, Int::plus) }
    guest.memories.forEach { (id, version) -> account.memories.merge(id, version, ::maxOf) }
    guest.topicMemories.forEach { (id, memory) -> account.topicMemories.merge(id, memory, TopicMemory::mergedWith) }
    guest.offlineTopics.forEach { (id, topic) -> account.offlineTopics.merge(id, topic, OfflineTopic::mergedWith) }
    guest.lastStudyTopicId?.let { account.lastStudyTopicId = it }
    for ((id, membership) in guest.memberships) {
        val word = guest.words[id] ?: continue
        if (!membership.active) continue
        val existing = account.memberships[id]
        if (existing?.active != true) {
            account.memberships[id] = Membership(true, (existing?.version ?: 0) + 1, membership.origin, membership.savedAt)
        }
        if (word.version >= (account.words[id]?.version ?: 0)) account.words[id] = word
        guest.originals[id]?.let { account.originals.putIfAbsent(id, it) }
        mergeProgress(guest, id, account, id)
    }
    listOf(
        guest.memberships, guest.plans, guest.deckSources, guest.rememberedDays, guest.activityDays, guest.activityKinds,
        guest.memories, guest.topicMemories, guest.offlineTopics, guest.places, guest.placeVersions,
    ).forEach { it.clear() }
    guest.lastStudyTopicId = null
}

internal fun mergeProgress(from: LocalLearningState, oldId: String, to: LocalLearningState, newId: String) {
    from.plans[oldId]?.let { plan ->
        val current = to.plans[newId]
        if (current == null || plan.level > current.level || (plan.level == current.level && plan.version > current.version)) {
            to.plans[newId] = plan.copy(cycle = to.nextId("local-cycle"))
        }
    }
    from.memories[oldId]?.let { memory -> to.memories[newId] = maxOf(memory, to.memories[newId] ?: 0) }
    from.rememberedDays[oldId]?.let { day -> to.rememberedDays.putIfAbsent(newId, day) }
    if (from.places[placeKey] == oldId && (from === to || to.places[placeKey] == null)) {
        to.places[placeKey] = newId
        to.placeVersions[placeKey] = (to.placeVersions[placeKey] ?: 0) + 1
    }
}

/** Adds saved words this device has never had; one it removed stays removed. */
internal fun addSaved(state: LocalLearningState, items: List<RemoteMembership>, newPlan: (LocalLearningState) -> ReviewPlan): Boolean {
    var changed = false
    for (item in items.filter { it.active }) {
        val current = state.memberships[item.id]
        if (current?.active == false) continue
        item.word?.let { word ->
            val cached = state.words[item.id]
            if (word != cached && (cached?.version ?: 0) <= word.version) {
                state.words[item.id] = word
                changed = true
            }
        }
        val plan = item.plan?.let { ReviewPlan(it.level, it.due, it.version, it.cycle) }
        if (current == null) {
            state.memberships[item.id] = Membership(true, 1, "DICTIONARY")
            state.plans[item.id] = plan ?: newPlan(state)
            changed = true
        } else if (plan != null && plan.version > 1 && state.plans[item.id]?.version == 1) {
            state.plans[item.id] = plan
            changed = true
        }
    }
    return changed
}

/** Adds what the backend knew before this device kept the account's records. */
internal fun addAccountRecords(state: LocalLearningState, records: AccountRecords, newPlan: (LocalLearningState) -> ReviewPlan) {
    addSaved(state, records.saved, newPlan)
    for ((topicId, topic) in records.topics.filterValues { it.words.isNotEmpty() }) {
        val releases = topic.words.associate { it.topicMeaningId to it.releaseId.orEmpty() }
        topic.studied.forEach { (meaning, studied) ->
            val release = releases[meaning] ?: return@forEach
            state.topicMemories.merge(meaning, TopicMemory(topicId, release, studied.first, studied.second), TopicMemory::mergedWith)
        }
        state.offlineTopics.merge(
            topicId, OfflineTopic(words = topic.words, learned = topic.learned, recalls = topic.recalls), OfflineTopic::mergedWith,
        )
    }
    // The backend also counted most answers given on this device; only the rest is new.
    for (day in records.days) {
        val rest = day.total - (state.activityDays[day.day] ?: 0)
        if (rest <= 0) continue
        state.otherActivityDays["$ACCOUNT_DEVICE|${day.day}"] = rest
        for ((kind, count) in day.kinds) {
            val key = activityKey(day.day, kind)
            (count - (state.activityKinds[key] ?: 0)).takeIf { it > 0 }?.let { state.otherActivityKinds["$ACCOUNT_DEVICE|$key"] = it }
        }
    }
    state.accountImported = true
}
