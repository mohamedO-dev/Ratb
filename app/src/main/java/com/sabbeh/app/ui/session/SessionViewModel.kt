package com.sabbeh.app.ui.session

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sabbeh.app.ui.toSchedulerSettings
import com.sabbeh.core.model.AppSettings
import com.sabbeh.core.model.LearningState
import com.sabbeh.core.model.RecallGrade
import com.sabbeh.core.model.ReviewLog
import com.sabbeh.core.model.ReviewMode
import com.sabbeh.core.model.Zekr
import com.sabbeh.core.model.ZekrProgress
import com.sabbeh.core.scheduler.ReviewScheduler
import com.sabbeh.core.scheduler.SessionCandidate
import com.sabbeh.core.scheduler.SessionPlanner
import com.sabbeh.core.scheduler.SessionQueue
import com.sabbeh.core.scheduler.StudyDay
import com.sabbeh.domain.common.Clock
import com.sabbeh.domain.common.IdGenerator
import com.sabbeh.domain.repository.ProgressRepository
import com.sabbeh.domain.repository.ReviewRepository
import com.sabbeh.domain.repository.SettingsRepository
import com.sabbeh.domain.repository.ZekrRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SessionUiState(
    val isLoading: Boolean = true,
    val total: Int = 0,
    val completed: Int = 0,
    val currentZekr: Zekr? = null,
    val isRevealed: Boolean = false,
    val finished: Boolean = false,
    val settings: AppSettings = AppSettings.Default,
    val ratings: Map<RecallGrade, Int> = emptyMap()
) {
    val remaining: Int
        get() = (total - completed).coerceAtLeast(0)
}

@HiltViewModel
@Suppress("TooManyFunctions")
class SessionViewModel
@Inject
constructor(
    private val zekrRepository: ZekrRepository,
    private val progressRepository: ProgressRepository,
    private val reviewRepository: ReviewRepository,
    private val settingsRepository: SettingsRepository,
    private val clock: Clock,
    private val idGenerator: IdGenerator
) : ViewModel() {
    private val uiState = MutableStateFlow(SessionUiState())
    val state: StateFlow<SessionUiState> = uiState.asStateFlow()

    private var settings: AppSettings = AppSettings.Default
    private var scheduler: ReviewScheduler = ReviewScheduler()
    private var queue: SessionQueue? = null
    private var zekrs: Map<String, Zekr> = emptyMap()
    private var progressByZekr: Map<String, ZekrProgress> = emptyMap()
    private var studyDate: LocalDate = LocalDate.now()
    private var started = false

    init {
        load()
    }

    fun toggleReveal() {
        uiState.update { it.copy(isRevealed = !it.isRevealed) }
    }

    fun grade(grade: RecallGrade) {
        val current = uiState.value.currentZekr ?: return
        val activeQueue = queue ?: return
        val now = clock.now()
        val existing = progressByZekr[current.id]
        val updated = scheduler.grade(existing, grade, now).copy(zekrId = current.id)
        val log = ReviewLog(
            id = idGenerator.newId(),
            zekrId = current.id,
            reviewedAt = now,
            mode = ReviewMode.READ,
            grade = grade,
            stateBefore = existing?.state ?: LearningState.NEW,
            stateAfter = updated.state,
            intervalAfter = updated.intervalDays,
            easeAfter = updated.easeFactor,
            lapsesAfter = updated.lapses
        )
        progressByZekr = progressByZekr + (current.id to updated)
        viewModelScope.launch {
            reviewRepository.recordReview(log, updated, studyDate)
        }
        if (grade == RecallGrade.AGAIN) {
            activeQueue.requeue(
                SessionCandidate(current.id, updated.state, updated.dueAt)
            )
        }
        uiState.update {
            val ratings = it.ratings + (grade to (it.ratings[grade] ?: 0) + 1)
            it.copy(completed = it.completed + 1, ratings = ratings)
        }
        advance()
    }

    private fun load() {
        if (started) return
        started = true
        viewModelScope.launch {
            settings = settingsRepository.settings.first()
            scheduler = ReviewScheduler(
                settings = settings.toSchedulerSettings(),
                zone = ZoneId.systemDefault()
            )
            val now = clock.now()
            studyDate = StudyDay.of(now, settings.dayStartHour, ZoneId.systemDefault())
            val allZekrs = zekrRepository.getAllZekrs()
            zekrs = allZekrs.associateBy(Zekr::id)
            progressByZekr = progressRepository.getAll().associateBy(ZekrProgress::zekrId)
            val todayStats = reviewRepository
                .observeDailyStats(studyDate, studyDate)
                .first()
                .firstOrNull()
            val candidates = allZekrs.map { zekr ->
                val progress = progressByZekr[zekr.id]
                SessionCandidate(
                    zekrId = zekr.id,
                    state = progress?.state ?: LearningState.NEW,
                    dueAt = progress?.dueAt ?: now
                )
            }
            val planned = SessionPlanner(settings.toSchedulerSettings()).plan(
                candidates = candidates,
                now = now,
                completedNewToday = todayStats?.newCount ?: 0,
                completedReviewsToday = todayStats?.reviewCount ?: 0
            )
            queue = planned
            uiState.update {
                it.copy(isLoading = false, total = planned.size, settings = settings)
            }
            advance()
        }
    }

    private fun advance() {
        val activeQueue = queue
        if (activeQueue == null) return
        val candidate = activeQueue.next()
        if (candidate == null) {
            uiState.update { it.copy(finished = true, currentZekr = null) }
            return
        }
        uiState.update {
            it.copy(
                currentZekr = zekrs[candidate.zekrId],
                isRevealed = false,
                finished = false
            )
        }
    }
}
