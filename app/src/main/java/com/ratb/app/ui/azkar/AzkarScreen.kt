package com.ratb.app.ui.azkar

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Flight
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Healing
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Mosque
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.Umbrella
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ratb.app.R
import com.ratb.core.arabic.ArabicNormalizer

@Composable
fun AzkarScreen(
    onGroupClick: (AzkarGroup) -> Unit,
    onCategoryClick: (String) -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: AzkarViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val dayPhase = rememberAzkarDayPhase()
    val groups = androidx.compose.runtime.remember(state.sections) {
        if (state.sections.isEmpty()) emptyList() else AzkarGroups.group(state.sections)
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = modifier
            .fillMaxSize()
            .testTag("azkar_screen"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(
                modifier = Modifier.padding(horizontal = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stringResource(R.string.azkar_title),
                    style = MaterialTheme.typography.headlineMedium.copy(fontSize = 28.sp)
                )
                Text(
                    text = stringResource(R.string.azkar_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        azkarGrid(
            state = state,
            groups = groups,
            dayPhase = dayPhase,
            onGroupClick = onGroupClick,
            onCategoryClick = onCategoryClick
        )
    }
}

/**
 * Morning and evening get the illustrated hero entry; every thematic group,
 * including morning/evening, also appears in the grid below it.
 */
private fun LazyGridScope.azkarGrid(
    state: AzkarUiState,
    groups: List<AzkarGroupSection>,
    dayPhase: AzkarDayPhase,
    onGroupClick: (AzkarGroup) -> Unit,
    onCategoryClick: (String) -> Unit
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
            groups.firstOrNull { it.group == AzkarGroup.MORNING_EVENING }?.let { group ->
                item(span = { GridItemSpan(maxLineSpan) }) {
                    MorningEveningHero(
                        dayPhase = dayPhase,
                        onClick = {
                            val target = when (dayPhase) {
                                AzkarDayPhase.MORNING ->
                                    group.sectionMatching(MORNING_KEYWORD)
                                AzkarDayPhase.EVENING ->
                                    group.sectionMatching(EVENING_KEYWORD)
                            }
                            if (target != null) {
                                onCategoryClick(target.key)
                            } else {
                                onGroupClick(group.group)
                            }
                        }
                    )
                }
            }

            groupHeaderItem(R.string.azkar_sections_header, groups.size)
            items(groups, key = { "group_${it.group.name}" }) { group ->
                val groupItem = group.group
                val onClick = androidx.compose.runtime.remember(groupItem, onGroupClick) {
                    { onGroupClick(groupItem) }
                }
                GroupCard(
                    group = groupItem,
                    count = group.sections.size,
                    onClick = onClick
                )
            }
        }
    }
}

private fun LazyGridScope.groupHeaderItem(@StringRes titleRes: Int, count: Int) {
    item(span = { GridItemSpan(maxLineSpan) }) {
        GroupHeader(title = stringResource(titleRes), count = count)
    }
}

@Composable
private fun GroupHeader(title: String, count: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(fontSize = 17.sp),
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = stringResource(R.string.azkar_group_categories, count),
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
            fontWeight = FontWeight.Normal,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** Illustrated full-width entry for the morning/evening collection. */
@Composable
private fun MorningEveningHero(dayPhase: AzkarDayPhase, onClick: () -> Unit) {
    val nightArt = dayPhase != AzkarDayPhase.MORNING
    val titleColor = if (nightArt) Color.White else Color(0xFF12474C)
    val titleRes = when (dayPhase) {
        AzkarDayPhase.MORNING -> R.string.azkar_group_morning
        AzkarDayPhase.EVENING -> R.string.azkar_group_evening
    }
    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(358f / 219f)
            .testTag("azkar_group_${AzkarGroup.MORNING_EVENING.name}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Image(
                painter = painterResource(
                    if (nightArt) R.drawable.hero_mosque_night else R.drawable.hero_mosque_day
                ),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
            Text(
                text = stringResource(titleRes),
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 20.sp),
                fontWeight = FontWeight.Bold,
                color = titleColor,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 16.dp, end = 20.dp)
            )
        }
    }
}

/** Finds the section whose written title contains the normalized keyword. */
private fun AzkarGroupSection.sectionMatching(keyword: String): AzkarSection? =
    sections.firstOrNull { section ->
        section.title?.let { title ->
            ArabicNormalizer.normalizeForSearch(title).contains(keyword)
        } == true
    }

private val MORNING_KEYWORD = ArabicNormalizer.normalizeForSearch("صباح")
private val EVENING_KEYWORD = ArabicNormalizer.normalizeForSearch("مساء")

@Composable
internal fun GroupCard(group: AzkarGroup, count: Int, onClick: () -> Unit) {
    val title = stringResource(group.titleRes)
    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(173f / 164f)
            .testTag("azkar_group_${group.name}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 15.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center
            ) {
                GroupCardIcon(group)
            }
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Normal,
                textAlign = TextAlign.End,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.azkar_group_categories, count),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Normal,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun GroupCardIcon(group: AzkarGroup) {
    val tint = MaterialTheme.colorScheme.onSecondaryContainer
    val icon = groupIcon(group)
    if (icon == null) {
        Icon(
            painter = painterResource(R.drawable.ic_group_distress_protection),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(24.dp)
        )
    } else {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(24.dp)
        )
    }
}

private fun groupIcon(group: AzkarGroup): ImageVector? = when (group) {
    AzkarGroup.MORNING_EVENING -> Icons.Outlined.WbSunny
    AzkarGroup.SLEEP_WAKING -> Icons.Outlined.Bedtime
    AzkarGroup.PRAYER -> Icons.Outlined.Mosque
    AzkarGroup.FOOD_DRINK -> Icons.Outlined.Restaurant
    AzkarGroup.TRAVEL_HAJJ -> Icons.Outlined.Flight
    AzkarGroup.CLEANSING_HOME -> Icons.Outlined.Home
    AzkarGroup.ILLNESS_DEATH -> Icons.Outlined.Healing
    AzkarGroup.DISTRESS_PROTECTION -> null
    AzkarGroup.DAILY_LIFE -> Icons.Outlined.Groups
    AzkarGroup.NATURE -> Icons.Outlined.Umbrella
    AzkarGroup.OTHER,
    AzkarGroup.UNCATEGORIZED -> Icons.Outlined.AutoStories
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
