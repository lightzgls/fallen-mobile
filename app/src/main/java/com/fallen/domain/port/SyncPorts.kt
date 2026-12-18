package com.fallen.domain.port

/** Keeps saved words in step with the server. */
interface OfflineSync {
    /** Migrates legacy saved words and pushes pending vocabulary changes; true when local data changed. */
    suspend fun updateVocabulary(): Boolean
}

/** Uploads topic study results queued on the device. */
interface TopicStudyUploader {
    suspend fun flush()
}
