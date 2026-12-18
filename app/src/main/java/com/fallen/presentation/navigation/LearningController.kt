package com.fallen.presentation.navigation

import com.fallen.domain.model.Deck
import com.fallen.domain.model.LearningTopic
import com.fallen.domain.model.RecommendedSession
import com.fallen.domain.model.Word
import com.fallen.domain.port.SpeechPlayer
import com.fallen.presentation.features.decks.DecksViewModel
import com.fallen.presentation.features.dictionary.DictionaryViewModel
import com.fallen.presentation.features.study.StudyPhase
import com.fallen.presentation.features.study.StudySessionViewModel
import com.fallen.presentation.features.vocabulary.VocabularyViewModel

/**
 * Moves between screens and starts study sessions for the learning app: the one place that knows
 * which view model a screen needs and what it should load on arrival.
 */
internal class LearningController(
    val navigator: AppNavigator,
    val dictionary: DictionaryViewModel,
    val vocabulary: VocabularyViewModel,
    val decks: DecksViewModel,
    val study: StudySessionViewModel,
    private val speech: SpeechPlayer,
    /** Where "explore" leads: the topics when the backend serves them, else the published decks. */
    val explore: Route,
) {
    /** Opens a dock tab or another top-level screen, closing whatever was open above Today. */
    fun openTab(tab: Route) {
        leave()
        navigator.switchTo(tab)
        enter(tab)
    }

    /** Opens [route] on top of the current screen. */
    fun open(route: Route) {
        leave()
        navigator.push(route)
        enter(route)
    }

    /** Handles Back inside the app; false when Back should leave it. */
    fun back(): Boolean {
        when (navigator.current) {
            Route.Detail -> if (dictionary.backInDetail()) return true
            Route.Study -> when (study.state.value.phase) {
                StudyPhase.STUDYING -> {
                    study.askEnd()
                    return true
                }
                StudyPhase.PRACTICE -> {
                    study.askEndPractice()
                    return true
                }
                else -> Unit
            }
            else -> Unit
        }
        if (!navigator.canGoBack) return false
        leave()
        navigator.back()
        enter(navigator.current)
        return true
    }

    fun openToday() = openTab(Route.Today)
    fun openExplore() = openTab(explore)
    fun openDue() = open(Route.Due)
    fun openTopic(topic: LearningTopic) = open(Route.Topic(topic.id, topic.title))

    /** Looks [term] up from another screen; the search tab replaces it, as from the dock. */
    fun lookUp(term: String) {
        openTab(Route.Search)
        dictionary.setQuery(term)
    }

    fun openWord(word: Word) {
        val from = navigator.current
        if (from == Route.Detail) {
            dictionary.openWord(word, related = true)
            return
        }
        open(Route.Detail)
        dictionary.openWord(word, useLatest = from == Route.Saved || from == Route.Due)
    }

    /** Loads the word on the detail screen again, as it was first opened. */
    fun retryWord(word: Word) = dictionary.openWord(word, useLatest = navigator.previous == Route.Saved || navigator.previous == Route.Due)

    /** Returns to [route] further down the stack, such as a Survival run after a lookup. */
    fun returnTo(route: Route) {
        leave()
        if (navigator.popTo(route)) enter(route)
    }

    fun openWordId(id: String) {
        open(Route.Detail)
        dictionary.openWordId(id)
    }

    fun openDeck(deck: Deck) {
        open(Route.Deck)
        decks.openDeck(deck)
    }

    fun startDeck(mode: String, wordId: String? = null) {
        val deck = decks.state.value.deck ?: return
        study.startDeck(deck, mode, wordId, ::showSession)
    }

    fun startSaved(mode: String = "CONTINUE") = study.startSaved(mode, onStarted = ::showSession)
    fun startReview() = study.startReview(::showSession)
    fun startRecommended(session: RecommendedSession) = study.startRecommendedSession(session, ::showSession)

    fun startTopic(topic: Route.Topic, releaseId: String, words: List<Word>, reviewOnly: Boolean, loadMore: suspend (Set<String>) -> List<Word>) =
        study.startTopic(topic.id, releaseId, words, reviewOnly, onStarted = { if (navigator.current == topic) showSession() }, loadMore = loadMore)

    /** The result screen's Done: a topic lesson returns to its topic, anything else to Today. */
    fun finishSession(topicStudy: Boolean) {
        if (topicStudy) back() else openToday()
    }

    /** Sessions start speaking their first card, so arriving on the study screen must not stop speech. */
    private fun showSession() {
        clearMessages()
        navigator.push(Route.Study)
    }

    private fun leave() {
        speech.stop()
        if (navigator.current == Route.Detail) dictionary.leaveDetail()
        clearMessages()
    }

    private fun clearMessages() {
        dictionary.clearMessages()
        vocabulary.clearMessages()
        decks.clearMessages()
        study.clearMessages()
    }

    private fun enter(route: Route) {
        when (route) {
            Route.Decks -> decks.loadDecks()
            Route.Saved -> {
                vocabulary.refreshSaved()
                vocabulary.refreshSavedDue()
            }
            Route.Due -> vocabulary.loadDue()
            Route.Search -> dictionary.refreshHistory()
            else -> Unit
        }
    }
}
