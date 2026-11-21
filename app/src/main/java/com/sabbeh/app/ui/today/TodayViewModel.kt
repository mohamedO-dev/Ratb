package com.sabbeh.app.ui.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sabbeh.core.model.AppSettings
import com.sabbeh.core.model.DailyStats
import com.sabbeh.core.model.LearningState
import com.sabbeh.core.scheduler.StudyDay
import com.sabbeh.domain.common.Clock
import com.sabbeh.domain.repository.ProgressRepository
import com.sabbeh.domain.repository.ReviewRepository
import com.sabbeh.domain.repository.SettingsRepository
import com.sabbeh.domain.repository.ZekrRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class TodayUiState(
    val isLoading: Boolean = true,
    val newCount: Int = 0,
    val learningCount: Int = 0,
    val dueCount: Int = 0,
    val totalCount: Int = 0,
    val streakDays: Int = 0,
    val reviewedToday: Int = 0,
    val settings: AppSettings = AppSettings.Default
) {
    val hasWork: Boolean
        get() = newCount > 0 || dueCount > 0
}

@HiltViewModel
class TodayViewModel
@Inject
constructor(
    private val zekrRepository: ZekrRepository,
    private val progressRepository: ProgressRepository,
    private val reviewRepository: ReviewRepository,
    private val settingsRepository: SettingsRepository,
    private val clock: Clock
) : ViewModel() {
    val state: StateFlow<TodayUiState> = combine(
        settingsRepository.settings,
        zekrRepository.observeAllZekrs(),
        progressRepository.observeAll(),
        reviewRepository.observeDailyStats(
            LocalDate.now(ZoneId.systemDefault()).minusDays(STREAK_WINDOW_DAYS),
            LocalDate.now(ZoneId.systemDefault()).plusDays(1)
        )
    ) { settings, zekrs, progress, stats ->
        val now = clock.now()
        val zone = ZoneId.systemDefault()
        val today = StudyDay.of(now, settings.dayStartHour, zone)
        val due = progress.count { row ->
            row.state != LearningState.NEW && !row.dueAt.isAfter(now)
        }
        TodayUiState(
            isLoading = false,
            newCount = (zekrs.size - progress.size).coerceAtLeast(0),
            learningCount = progress.count {
                it.state == LearningState.LEARNING || it.state == LearningState.LAPSED
            },
            dueCount = due,
            totalCount = zekrs.size,
            streakDays = streak(stats, today),
            reviewedToday = stats.firstOrNull { it.studyDate == today }
                ?.let { it.newCount + it.reviewCount }
                ?: 0,
            settings = settings
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TodayUiState()
    )

    private fun streak(stats: List<DailyStats>, today: LocalDate): Int {
        val activeDays = stats
            .filter { it.newCount + it.reviewCount > 0 }
            .map(DailyStats::studyDate)
            .toSet()
        var day = if (today in activeDays) today else today.minusDays(1)
        var count = 0
        while (day in activeDays) {
            count++
            day = day.minusDays(1)
        }
        return count
    }

    private companion object {
        const val STREAK_WINDOW_DAYS = 400L
    }
}
