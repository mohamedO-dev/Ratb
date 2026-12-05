package com.ratb.app.ui

import com.ratb.core.model.AppSettings
import com.ratb.core.scheduler.SchedulerSettings

fun AppSettings.toSchedulerSettings(): SchedulerSettings = SchedulerSettings(
    dayStartHour = dayStartHour,
    newPerDay = newPerDay,
    reviewsPerDay = reviewsPerDay
)
