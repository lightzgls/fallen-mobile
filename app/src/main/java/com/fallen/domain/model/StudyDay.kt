package com.fallen.domain.model

import java.time.LocalDate
import java.time.ZoneId

/** Study days start at midnight in Vietnam, on the device as in the backend. */
internal val STUDY_ZONE: ZoneId = ZoneId.of("Asia/Ho_Chi_Minh")

internal fun studyDay(): LocalDate = LocalDate.now(STUDY_ZONE)
