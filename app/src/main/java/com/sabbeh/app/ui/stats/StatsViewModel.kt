package com.sabbeh.app.ui.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sabbeh.core.model.Book
import com.sabbeh.core.model.DailyStats
import com.sabbeh.core.model.LearningState
import com.sabbeh.core.model.ZekrProgress
import com.sabbeh.domain.repository.BookRepository
import com.sabbeh.domain.repository.ProgressRepository
import com.sabbeh.domain.repository.ReviewRepository
import com.sabbeh.domain.repository.ZekrRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class BookMastery(val title: String, val total: Int, val started: Int, val mastered: Int) {
    val progressFraction: Float
        get() = if (total == 0) 0f else started.toFloat() / total
}

data class StatsUiState(
    val isLoading: Boolean = true,
    val days: List<DailyStats> = emptyList(),
    val totalReviews: Int = 0,
    val totalMinutes: Int = 0,
    val averageScore: Double? = null,
    val mastered: Int = 0,
    val learning: Int = 0,
    val streakDays: Int = 0,
    val books: List<BookMastery> = emptyList()
)

@HiltViewModel
class StatsViewModel
@Inject
constructor(
    private val reviewRepository: ReviewRepository,
    private val progressRepository: ProgressRepository,
    private val bookRepository: BookRepository,
    private val zekrRepository: ZekrRepository
) : ViewModel() {
    private val today: LocalDate = LocalDate.now(ZoneId.systemDefault())

    val state: StateFlow<StatsUiState> = combine(
        reviewRepository.observeDailyStats(today.minusDays(WINDOW_DAYS - 1), today),
        progressRepository.observeAll(),
        bookRepository.observeBooks(),
        zekrRepository.observeAllZekrs()
    ) { days, progress, books, zekrs ->
        val counted = days.filter { it.newCount + it.reviewCount > 0 }
        StatsUiState(
            isLoading = false,
            days = days.sortedByDescending(DailyStats::studyDate),
            totalReviews = days.sumOf { it.newCount + it.reviewCount },
            totalMinutes = days.sumOf(DailyStats::minutes),
            averageScore = days.mapNotNull(DailyStats::avgScore)
                .takeIf { it.isNotEmpty() }
                ?.average(),
            mastered = progress.count { it.state == LearningState.MASTERED },
            learning = progress.count {
                it.state == LearningState.LEARNING || it.state == LearningState.LAPSED
            },
            books = mastery(books, zekrs, progress),
            streakDays = streak(counted)
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = StatsUiState()
    )

    private fun mastery(
        books: List<Book>,
        zekrs: List<com.sabbeh.core.model.Zekr>,
        progress: List<ZekrProgress>
    ): List<BookMastery> {
        val byZekr = progress.associateBy(ZekrProgress::zekrId)
        return books.map { book ->
            val bookZekrs = zekrs.filter { it.bookId == book.id }
            val started = bookZekrs.count { byZekr[it.id] != null }
            val mastered = bookZekrs.count {
                byZekr[it.id]?.state == LearningState.MASTERED
            }
            BookMastery(book.title, bookZekrs.size, started, mastered)
        }.filter { it.total > 0 }
    }

    private fun streak(days: List<DailyStats>): Int {
        val active = days.map(DailyStats::studyDate).toSet()
        var day = if (today in active) today else today.minusDays(1)
        var count = 0
        while (day in active) {
            count++
            day = day.minusDays(1)
        }
        return count
    }

    private companion object {
        const val WINDOW_DAYS = 30L
    }
}
