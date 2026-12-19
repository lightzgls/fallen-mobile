package com.fallen.app.di

import android.content.Context
import com.fallen.data.content.TopicContent
import com.fallen.data.game.LocalGameRepository
import com.fallen.data.game.LocalSurvivalRepository
import com.fallen.data.game.ScriptSurvivalEngine
import com.fallen.data.learner.DeviceLearningStore
import com.fallen.data.learner.TopicStore
import com.fallen.domain.port.ActivityLog
import com.fallen.domain.port.DictionaryReader
import com.fallen.domain.port.LearnerProfileStore
import com.fallen.domain.port.SurvivalV4Repository
import com.fallen.presentation.navigation.PracticeFeatures

/** Builds the games for one learner, signed in or not; all of them run on the device. */
internal class AppPracticeFeatures(
    context: Context,
    private val owner: String,
    learning: DeviceLearningStore,
    private val topics: TopicStore?,
    profiles: LearnerProfileStore,
    private val dictionary: DictionaryReader,
    private val topicContent: TopicContent,
    private val activity: ActivityLog,
) : PracticeFeatures {
    private val context = context.applicationContext
    override val games = LocalGameRepository(owner, learning, topics, profiles, activity)

    override fun survival(): SurvivalV4Repository =
        LocalSurvivalRepository(ScriptSurvivalEngine(context, owner, topics, dictionary, topicContent), activity)
}
