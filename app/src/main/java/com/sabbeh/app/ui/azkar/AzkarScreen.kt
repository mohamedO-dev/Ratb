package com.sabbeh.app.ui.azkar

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Checkroom
import androidx.compose.material.icons.outlined.FamilyRestroom
import androidx.compose.material.icons.outlined.Flight
import androidx.compose.material.icons.outlined.Healing
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Mosque
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.SelfImprovement
import androidx.compose.material.icons.outlined.Umbrella
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.outlined.Wc
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sabbeh.app.R
import com.sabbeh.core.arabic.ArabicNormalizer

@Composable
fun AzkarScreen(
    onCategoryClick: (key: String) -> Unit,
    onGroupClick: (AzkarGroup) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AzkarViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = modifier
            .fillMaxSize()
            .testTag("azkar_screen"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.azkar_title),
                    style = MaterialTheme.typography.headlineMedium
                )
                Text(
                    text = stringResource(R.string.azkar_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        azkarGrid(
            state = state,
            onCategoryClick = onCategoryClick,
            onGroupClick = onGroupClick
        )
    }
}

/**
 * Morning and evening are one wide entry that opens a tabbed screen. Every
 * other thematic group is a card that opens its categories as tabs on
 * [AzkarGroupScreen].
 */
private fun LazyGridScope.azkarGrid(
    state: AzkarUiState,
    onCategoryClick: (key: String) -> Unit,
    onGroupClick: (AzkarGroup) -> Unit
) {
    when {
        state.isLoading -> item(span = { GridItemSpan(maxLineSpan) }) {
            Box(
                modifier = Modifier.fillMaxWidth().padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        }
        state.sections.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) {
            EmptyAzkar()
        }
        else -> {
            val groups = AzkarGroups.group(state.sections)
            groups.firstOrNull { it.group == AzkarGroup.MORNING_EVENING }?.let { group ->
                item(span = { GridItemSpan(maxLineSpan) }) {
                    WideGroupCard(
                        group = AzkarGroup.MORNING_EVENING,
                        count = group.sections.size,
                        onClick = { onGroupClick(AzkarGroup.MORNING_EVENING) }
                    )
                }
            }

            val nested = groups.filter {
                it.group != AzkarGroup.MORNING_EVENING &&
                    it.group != AzkarGroup.UNCATEGORIZED
            }
            if (nested.isNotEmpty()) {
                groupHeaderItem(R.string.azkar_sections_header, nested.size)
                items(nested, key = { "group_${it.group.name}" }) { group ->
                    GroupCard(
                        group = group.group,
                        count = group.sections.size,
                        onClick = { onGroupClick(group.group) }
                    )
                }
            }

            groups.firstOrNull { it.group == AzkarGroup.UNCATEGORIZED }?.let { group ->
                groupHeaderItem(R.string.azkar_uncategorized, group.sections.size)
                categoryItems(group, onCategoryClick)
            }
        }
    }
}

private fun LazyGridScope.groupHeaderItem(@StringRes titleRes: Int, count: Int) {
    item(span = { GridItemSpan(maxLineSpan) }) {
        GroupHeader(title = stringResource(titleRes), count = count)
    }
}

private fun LazyGridScope.categoryItems(
    group: AzkarGroupSection,
    onCategoryClick: (key: String) -> Unit
) {
    items(group.sections, key = { "category_${it.key}" }) { section ->
        CategoryCard(
            title = section.title ?: stringResource(R.string.azkar_uncategorized),
            count = section.zekrs.size,
            key = section.key,
            onClick = { onCategoryClick(section.key) }
        )
    }
}

@Composable
private fun GroupHeader(title: String, count: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = stringResource(R.string.azkar_group_categories, count),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
internal fun GroupCard(group: AzkarGroup, count: Int, onClick: () -> Unit) {
    val title = stringResource(group.titleRes)
    OutlinedCard(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1.05f)
            .testTag("azkar_group_${group.name}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = categoryIcon(title),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = stringResource(R.string.azkar_group_categories, count),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** Full-width entry used for the Morning/Evening collection. */
@Composable
internal fun WideGroupCard(group: AzkarGroup, count: Int, onClick: () -> Unit) {
    val title = stringResource(group.titleRes)
    OutlinedCard(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("azkar_group_${group.name}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = categoryIcon(title),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(text = title, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = stringResource(R.string.azkar_group_categories, count),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
internal fun CategoryCard(title: String, count: Int, key: String, onClick: () -> Unit) {
    OutlinedCard(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1.05f)
            .testTag("azkar_category_$key")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = categoryIcon(title),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = stringResource(R.string.azkar_category_count, count),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private val CATEGORY_ICONS: List<Pair<ImageVector, List<String>>> = listOf(
    Icons.Outlined.WbSunny to listOf("صباح", "شروق"),
    Icons.Outlined.NightsStay to listOf("مساء", "ليل"),
    Icons.Outlined.Bedtime to listOf("نوم", "رقاد"),
    Icons.Outlined.Alarm to listOf("استيقاظ"),
    Icons.Outlined.Wc to listOf("خلاء"),
    Icons.Outlined.WaterDrop to listOf("وضوء"),
    Icons.Outlined.Mosque to listOf(
        "مسجد",
        "اذان",
        "صلا",
        "تشهد",
        "سجود",
        "ركوع",
        "وتر",
        "استخار"
    ),
    Icons.Outlined.Restaurant to listOf("طعام", "اكل", "افطار", "صائم", "عطاس", "ضيف"),
    Icons.Outlined.Flight to listOf(
        "سفر",
        "ركوب",
        "قرية",
        "سوق",
        "حج",
        "عمرة",
        "صفا",
        "عرفة",
        "هلال"
    ),
    Icons.Outlined.Healing to listOf("مريض", "مرض", "ميت", "قبر", "جناز", "تعزية", "مصيبة"),
    Icons.Outlined.FamilyRestroom to listOf("زوج", "متزوج", "مولود", "اولاد"),
    Icons.Outlined.Umbrella to listOf("مطر", "ريح", "رعد", "استسقاء"),
    Icons.Outlined.Checkroom to listOf("ثوب", "لبس"),
    Icons.Outlined.Home to listOf("منزل", "بيت"),
    Icons.Outlined.SelfImprovement to listOf("هم", "حزن", "كرب", "غضب", "وسوس", "شيطان")
)

private fun categoryIcon(title: String): ImageVector {
    val normalized = ArabicNormalizer.normalizeForSearch(title)
    return CATEGORY_ICONS
        .firstOrNull { (_, keywords) -> keywords.any(normalized::contains) }
        ?.first
        ?: Icons.Outlined.AutoStories
}

@Composable
internal fun EmptyAzkar() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.Outlined.Mosque,
            contentDescription = null,
            modifier = Modifier.size(44.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Text(
            text = stringResource(R.string.azkar_empty_title),
            style = MaterialTheme.typography.titleLarge
        )
        Text(
            text = stringResource(R.string.azkar_empty_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
