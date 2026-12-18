package com.fallen.app.di

import com.fallen.domain.model.GUEST_OWNER
import android.content.Context
import com.fallen.data.content.TopicContent
import com.fallen.data.game.OfflineEndless
import com.fallen.data.game.SurvivalV4Store
import com.fallen.data.game.SurvivalWriteJournal
import com.fallen.data.remote.FirebaseGameRepository
import com.fallen.data.store.FirebaseLearningStore
import com.fallen.data.store.TopicStore
import com.fallen.domain.port.DictionaryReader
import com.fallen.domain.port.GameRepository
import com.fallen.domain.port.HistoryStore
import com.fallen.domain.port.LearnerProfileStore
import com.fallen.domain.port.SurvivalV4Repository
import com.fallen.presentation.navigation.ConnectedFeatures

/** Builds the backend-backed feature repositories for one learner ([owner] is GUEST_OWNER when signed out). */
internal class AppConnectedFeatures(
    context: Context,
    private val learning: FirebaseLearningStore,
    private val owner: String,
    override val profiles: LearnerProfileStore,
    private val dictionary: DictionaryReader,
    private val topicContent: TopicContent,
    private val history: HistoryStore? = null,
    private val topics: TopicStore? = null,
    guestGames: GameRepository? = null,
) : ConnectedFeatures {
    private val context = context.applicationContext
    private val guest = owner == GUEST_OWNER
    override val games: GameRepository? = if (guest) guestGames else FirebaseGameRepository(learning)
    override val offlineSurvival: Boolean by lazy { OfflineEndless.bundled(this.context) }

    override fun survival(): SurvivalV4Repository = SurvivalV4Store(
        learning.callable,
        SurvivalWriteJournal(context, "v4:$owner"),
        OfflineEndless(context, owner, history, topics, dictionary, topicContent),
    )
}
