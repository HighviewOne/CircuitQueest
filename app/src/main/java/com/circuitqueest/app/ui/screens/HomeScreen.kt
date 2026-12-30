package com.circuitqueest.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.circuitqueest.app.data.content.Topic
import com.circuitqueest.app.data.content.TopicCategories
import com.circuitqueest.app.ui.components.CategoryHeader
import com.circuitqueest.app.ui.components.StreakRow
import com.circuitqueest.app.ui.components.TopicCard
import com.circuitqueest.app.ui.components.XpBar
import com.circuitqueest.app.ui.icons.SchematicIcons
import com.circuitqueest.app.ui.theme.CqBlue
import com.circuitqueest.app.ui.theme.CqGold
import com.circuitqueest.app.ui.theme.CqText
import com.circuitqueest.app.ui.theme.CqTextDim
import com.circuitqueest.app.ui.theme.CqTextFaint
import com.circuitqueest.app.ui.theme.JetBrainsMono
import com.circuitqueest.app.ui.theme.LocalCqPalette
import com.circuitqueest.app.ui.theme.MonoLabel
import com.circuitqueest.app.ui.theme.SpaceGrotesk
import com.circuitqueest.app.ui.theme.Spacing
import com.circuitqueest.app.viewmodel.HomeViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onTopicClick: (String) -> Unit,
    onToggleBlueprint: () -> Unit = {},
    blueprintMode: Boolean = false,
    onReview: () -> Unit = {}
) {
    val pal = LocalCqPalette.current
    val categorizedTopics by viewModel.categorizedTopics.collectAsStateWithLifecycle()
    val totalXp by viewModel.totalXp.collectAsStateWithLifecycle()
    val missedCount by viewModel.missedCount.collectAsStateWithLifecycle()
    val streak by viewModel.streak.collectAsStateWithLifecycle()
    var searchQuery by rememberSaveable { mutableStateOf("") }
    // Names of expanded categories; saveable so rotation doesn't collapse them.
    val expandedCategories = rememberSaveable(
        saver = listSaver(save = { it.toList() }, restore = { it.toMutableStateList() })
    ) {
        mutableStateListOf(TopicCategories.categories.first().name)
    }

    val currentTopicId = remember(categorizedTopics) {
        categorizedTopics.flatMap { it.topics }
            .firstOrNull { !it.isLocked && it.progress?.quizCompleted != true }
            ?.topic?.id
    }

    val isSearching = searchQuery.isNotBlank()

    Scaffold(containerColor = pal.bg) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = Spacing.s20),
            verticalArrangement = Arrangement.spacedBy(Spacing.s12)
        ) {
            // ── App header ──────────────────────────────────────────────
            item {
                Spacer(modifier = Modifier.height(Spacing.s4))
                // Wraps instead of squeezing the chips at large font sizes
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "CircuitQuEEst",
                        modifier = Modifier.align(Alignment.CenterVertically),
                        fontFamily = JetBrainsMono,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        letterSpacing = 0.9.sp,
                        color = CqText
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.s8)
                    ) {
                        // Review chip: only when there are missed questions to replay
                        if (missedCount > 0) {
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(100.dp))
                                    .background(CqGold.copy(alpha = 0.14f))
                                    .border(1.dp, CqGold, RoundedCornerShape(100.dp))
                                    .clickable(onClickLabel = "Review missed questions", role = Role.Button) { onReview() }
                                    .semantics {
                                        contentDescription = "$missedCount missed " +
                                            if (missedCount == 1) "question" else "questions"
                                    }
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(text = "⟲ $missedCount", style = MonoLabel, color = CqGold)
                            }
                        }
                        // Blueprint mode toggle
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(100.dp))
                                .background(
                                    if (blueprintMode) CqBlue.copy(alpha = 0.18f) else pal.surface
                                )
                                .border(
                                    1.dp,
                                    if (blueprintMode) CqBlue else pal.border,
                                    RoundedCornerShape(100.dp)
                                )
                                .toggleable(value = blueprintMode, role = Role.Switch) { onToggleBlueprint() }
                                .semantics { contentDescription = "Blueprint mode" }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = if (blueprintMode) "⊟ BP" else "⊞ BP",
                                style = MonoLabel,
                                color = if (blueprintMode) CqBlue else CqTextDim
                            )
                        }
                        // Level badge
                        val level = totalXp / 500 + 1
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(100.dp))
                                .background(pal.surface)
                                .border(1.dp, pal.border, RoundedCornerShape(100.dp))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "LVL $level",
                                style = MonoLabel,
                                color = CqTextDim
                            )
                        }
                    }
                }
            }

            // ── XP bar ──────────────────────────────────────────────────
            item {
                XpBar(totalXp = totalXp)
            }

            // ── Study streak ────────────────────────────────────────────
            if (streak.best > 0) {
                item { StreakRow(streak = streak) }
            }

            // ── Search field ────────────────────────────────────────────
            item {
                val searchShape = RoundedCornerShape(12.dp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(searchShape)
                        .background(pal.surface)
                        .border(1.dp, pal.border, searchShape)
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = CqTextFaint,
                            modifier = Modifier.size(16.dp)
                        )
                        Box(modifier = Modifier.weight(1f)) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = "Search quests, formulas, components…",
                                    fontFamily = SpaceGrotesk,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = CqTextFaint
                                )
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                singleLine = true,
                                textStyle = androidx.compose.ui.text.TextStyle(
                                    fontFamily = SpaceGrotesk,
                                    fontSize = 14.sp,
                                    color = CqText
                                ),
                                cursorBrush = SolidColor(CqText),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .semantics { contentDescription = "Search quests" }
                            )
                        }
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { searchQuery = "" }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Clear search",
                                    tint = CqTextFaint,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
            }

            // ── Content ─────────────────────────────────────────────────
            if (isSearching) {
                val query = searchQuery.trim()
                val filtered = categorizedTopics.flatMap { it.topics }
                    .filter { it.topic.matchesSearch(query) }

                if (filtered.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No quests found",
                                fontFamily = SpaceGrotesk,
                                fontSize = 15.sp,
                                color = CqTextDim
                            )
                        }
                    }
                } else {
                    items(filtered, key = { it.topic.id }) { state ->
                        val accent = SchematicIcons.accentForCategory(
                            categorizedTopics.find { cat ->
                                cat.topics.any { it.topic.id == state.topic.id }
                            }?.category?.name ?: ""
                        )
                        TopicCard(
                            topicId = state.topic.id,
                            topicNumber = state.topic.order,
                            title = state.topic.title,
                            subtitle = state.topic.subtitle,
                            topicIcon = state.topic.icon,
                            isLocked = state.isLocked,
                            isCurrent = state.topic.id == currentTopicId,
                            lessonCompleted = state.progress?.lessonCompleted == true,
                            quizCompleted = state.progress?.quizCompleted == true,
                            quizScore = state.progress?.bestScore?.takeIf { it > 0 },
                            totalQuestions = state.progress?.totalQuestions?.takeIf { it > 0 },
                            accentColor = accent,
                            onClick = { onTopicClick(state.topic.id) }
                        )
                    }
                }
            } else {
                categorizedTopics.forEach { categoryState ->
                    val categoryName = categoryState.category.name
                    val isExpanded = categoryName in expandedCategories
                    val completedCount = categoryState.topics.count {
                        it.progress?.quizCompleted == true
                    }
                    val categoryXp = categoryState.topics.sumOf {
                        it.progress?.xpEarned ?: 0
                    }
                    val accent = SchematicIcons.accentForCategory(categoryName)

                    item(key = "header_$categoryName") {
                        CategoryHeader(
                            imageVector = SchematicIcons.forCategory(categoryName),
                            name = categoryName,
                            completedCount = completedCount,
                            totalCount = categoryState.topics.size,
                            categoryXp = categoryXp,
                            accentColor = accent,
                            isExpanded = isExpanded,
                            onClick = {
                                if (isExpanded) {
                                    expandedCategories.remove(categoryName)
                                } else {
                                    expandedCategories.add(categoryName)
                                }
                            }
                        )
                    }

                    item(key = "topics_$categoryName") {
                        AnimatedVisibility(
                            visible = isExpanded,
                            enter = expandVertically(animationSpec = tween(200)),
                            exit = shrinkVertically(animationSpec = tween(200))
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(Spacing.s8),
                                modifier = Modifier.padding(top = Spacing.s8)
                            ) {
                                categoryState.topics.forEach { state ->
                                    TopicCard(
                                        topicId = state.topic.id,
                                        topicNumber = state.topic.order,
                                        title = state.topic.title,
                                        subtitle = state.topic.subtitle,
                                        topicIcon = state.topic.icon,
                                        isLocked = state.isLocked,
                                        isCurrent = state.topic.id == currentTopicId,
                                        lessonCompleted = state.progress?.lessonCompleted == true,
                                        quizCompleted = state.progress?.quizCompleted == true,
                                        quizScore = state.progress?.bestScore?.takeIf { it > 0 },
                                        totalQuestions = state.progress?.totalQuestions?.takeIf { it > 0 },
                                        accentColor = accent,
                                        onClick = { onTopicClick(state.topic.id) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(Spacing.s32)) }
        }
    }
}

/** Matches the title, subtitle, and lesson section headings/formulas, ignoring case. */
internal fun Topic.matchesSearch(query: String): Boolean {
    if (query.isBlank()) return true
    val haystack = sequenceOf(title, subtitle) +
        lesson.sections.asSequence().flatMap { sequenceOf(it.heading, it.formula.orEmpty()) }
    return haystack.any { it.contains(query, ignoreCase = true) }
}
