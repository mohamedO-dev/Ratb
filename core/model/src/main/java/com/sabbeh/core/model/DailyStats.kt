package com.sabbeh.core.model

import java.time.LocalDate

data class DailyStats(
    val studyDate: LocalDate,
    val newCount: Int = 0,
    val reviewCount: Int = 0,
    val minutes: Int = 0,
    val avgScore: Double? = null,
    val sessions: Int = 0
)
