package com.sabbeh.app.ui

import com.sabbeh.core.model.AppSettings
import com.sabbeh.core.scheduler.SchedulerSettings

fun AppSettings.toSchedulerSettings(): SchedulerSettings = SchedulerSettings(
    dayStartHour = dayStartHour,
    newPerDay = newPerDay,
    reviewsPerDay = reviewsPerDay
)
