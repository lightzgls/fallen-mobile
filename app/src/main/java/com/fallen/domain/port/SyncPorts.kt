package com.fallen.domain.port

/** Keeps the device dictionary and saved words in step with the server. */
interface OfflineSync {
    val published: PublishedDictionary
    /** Pulls dictionary changes; true when anything changed. */
    suspend fun updateDictionary(): Boolean
    /** Migrates legacy saved words and pushes pending vocabulary changes; true when local data changed. */
    suspend fun updateVocabulary(): Boolean
}

/** Uploads topic study results queued on the device. */
interface TopicStudyUploader {
    suspend fun flush()
}
