package com.fallen.data.learner

import com.fallen.domain.model.ActivityKind
import com.fallen.domain.model.TopicRecall
import com.fallen.domain.model.Word
import com.fallen.domain.port.RemoteMembership

/** What the backend knew about one topic. */
internal data class AccountTopic(
    val words: List<Word> = emptyList(),
    val learned: Set<String> = emptySet(),
    val recalls: List<TopicRecall> = emptyList(),
    /** Meaning id to the time it was learned and the last day it was reviewed. */
    val studied: Map<String, Pair<String, String?>> = emptyMap(),
)

/** One day's answers as the backend counted them. */
internal data class AccountDay(val day: String, val total: Int, val kinds: Map<ActivityKind, Int>)

/** Everything an account had on the backend before the app kept its records on the device. */
internal data class AccountRecords(
    val saved: List<RemoteMembership>,
    val topics: Map<String, AccountTopic>,
    val days: List<AccountDay>,
)
