package com.kotonote.app.ui.review

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kotonote.app.domain.review.ReviewRating
import com.kotonote.app.domain.review.SrsScheduler
import com.kotonote.app.ui.components.PitchAccentView
import com.kotonote.app.ui.components.SpeakerIconButton

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FlashcardReviewScreen(
    viewModel: FlashcardReviewViewModel,
    onNavigateBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.events.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("闪卡复习") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "返回"
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.loadDeck() }) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "重新抽题"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ReviewScope.entries.forEach { scope ->
                    FilterChip(
                        selected = uiState.scope == scope,
                        onClick = { viewModel.onSelectScope(scope) },
                        label = { Text(scope.label) }
                    )
                }
            }

            if (!uiState.isCompleted && uiState.totalCards > 0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = uiState.hideKanaOnFront,
                        onClick = viewModel::onToggleHideKana,
                        label = { Text(if (uiState.hideKanaOnFront) "正卡隐藏假名" else "正卡显示假名") }
                    )
                    if (!uiState.hideKanaOnFront) {
                        FilterChip(
                            selected = uiState.showPitchOnFront,
                            onClick = viewModel::onToggleShowPitch,
                            label = { Text("音调线") }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                val progress = ((uiState.currentIndex + 1).toFloat() / uiState.totalCards.toFloat())
                    .coerceIn(0f, 1f)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "第 ${uiState.currentIndex + 1} / ${uiState.totalCards} 张",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "已评 ${uiState.totalReviewed} 词",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            when {
                uiState.isLoading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
                uiState.isCompleted || uiState.currentWord == null -> {
                    ReviewCompletedCard(
                        scope = uiState.scope,
                        totalReviewed = uiState.totalReviewed,
                        againCount = uiState.againCount,
                        hardCount = uiState.hardCount,
                        goodCount = uiState.goodCount,
                        onPracticeAll = { viewModel.loadDeck(ReviewScope.ALL) },
                        onRestart = { viewModel.loadDeck() },
                        onBack = onNavigateBack
                    )
                }
                else -> {
                    val word = uiState.currentWord!!
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !uiState.isAnswerRevealed) {
                                    viewModel.onRevealAnswer()
                                },
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(22.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    SpeakerIconButton(
                                        isPlaying = uiState.playingKey == "review_${word.id}",
                                        onClick = viewModel::onSpeakCurrentWord
                                    )
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                Text(
                                    text = word.word,
                                    style = MaterialTheme.typography.displaySmall,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    textAlign = TextAlign.Center
                                )

                                Spacer(modifier = Modifier.height(12.dp))

                                if (!uiState.hideKanaOnFront || uiState.isAnswerRevealed) {
                                    PitchAccentView(
                                        hiragana = word.hiragana,
                                        pitchAccent = if (uiState.showPitchOnFront || uiState.isAnswerRevealed) {
                                            word.pitchAccent
                                        } else {
                                            -1
                                        },
                                        kanaFontSize = 20.sp,
                                        lineHeightDp = 14.dp,
                                        showPatternLabel = uiState.isAnswerRevealed
                                    )
                                } else {
                                    Text(
                                        text = "回想读音与中文释义，点击翻看答案",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                if (uiState.isAnswerRevealed) {
                                    Spacer(modifier = Modifier.height(18.dp))
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(14.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            if (word.partOfSpeech.isNotBlank()) {
                                                Text(
                                                    text = word.partOfSpeech,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                            Text(
                                                text = word.meaning.ifBlank { "暂无释义" },
                                                style = MaterialTheme.typography.titleMedium.copy(
                                                    fontWeight = FontWeight.SemiBold
                                                ),
                                                color = MaterialTheme.colorScheme.onBackground
                                            )
                                            val firstExample = uiState.currentExamples.firstOrNull()
                                            if (firstExample != null) {
                                                Text(
                                                    text = firstExample.jp,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onBackground
                                                )
                                                if (firstExample.cn.isNotBlank()) {
                                                    Text(
                                                        text = firstExample.cn,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                            if (word.usage.isNotBlank()) {
                                                Text(
                                                    text = word.usage,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        if (!uiState.isAnswerRevealed) {
                            Button(
                                onClick = viewModel::onRevealAnswer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 24.dp),
                                contentPadding = PaddingValues(vertical = 14.dp)
                            ) {
                                Text("显示答案")
                            }
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 24.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = { viewModel.onRateCard(ReviewRating.AGAIN) },
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = MaterialTheme.colorScheme.errorContainer,
                                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = ReviewRating.AGAIN.label,
                                            style = MaterialTheme.typography.labelLarge,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                        Text(
                                            text = SrsScheduler.intervalHint(word, ReviewRating.AGAIN),
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }

                                OutlinedButton(
                                    onClick = { viewModel.onRateCard(ReviewRating.HARD) },
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = "模糊",
                                            style = MaterialTheme.typography.labelLarge,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                        Text(
                                            text = SrsScheduler.intervalHint(word, ReviewRating.HARD),
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }

                                Button(
                                    onClick = { viewModel.onRateCard(ReviewRating.GOOD) },
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = ReviewRating.GOOD.label,
                                            style = MaterialTheme.typography.labelLarge,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                        Text(
                                            text = SrsScheduler.intervalHint(word, ReviewRating.GOOD),
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReviewCompletedCard(
    scope: ReviewScope,
    totalReviewed: Int,
    againCount: Int,
    hardCount: Int,
    goodCount: Int,
    onPracticeAll: () -> Unit,
    onRestart: () -> Unit,
    onBack: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (totalReviewed == 0) "当前暂无${scope.label}" else "本轮复习完成",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )

            Text(
                text = if (totalReviewed == 0) {
                    "可以切换至“全部词条”自由复习，或先收藏重点词条。"
                } else {
                    "本次共完成 $totalReviewed 词：已掌握 $goodCount · 有点模糊 $hardCount · 不认识 $againCount"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onBack) {
                    Text("返回词书")
                }
                if (totalReviewed == 0 && scope != ReviewScope.ALL) {
                    Button(onClick = onPracticeAll) {
                        Text("复习全部词条")
                    }
                } else if (totalReviewed > 0) {
                    Button(onClick = onRestart) {
                        Text("再复习一轮")
                    }
                }
            }
        }
    }
}
