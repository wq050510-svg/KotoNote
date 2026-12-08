package com.kotonote.app.ui.detail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kotonote.app.data.local.WordEntity
import com.kotonote.app.domain.model.WordExample
import com.kotonote.app.domain.model.joinCategoryTags
import com.kotonote.app.domain.model.parseCategoryTags
import com.kotonote.app.ui.components.PitchAccentView

private val DEFAULT_SUGGESTED_CATEGORIES = listOf(
    "日常动作", "饮食", "出行", "职场", "校园", "情感", "时间", "自然", "敬语", "副词表达"
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditWordSheet(
    word: WordEntity?,
    examples: List<WordExample>,
    suggestedCategories: List<String> = emptyList(),
    onDismiss: () -> Unit,
    onSave: (
        word: String,
        hiragana: String,
        pitchAccentInput: String,
        partOfSpeech: String,
        meaning: String,
        categoriesInput: String,
        usage: String,
        examples: List<EditableExample>
    ) -> Unit
) {
    val isCreateMode = word == null
    val keySeed = word?.id ?: -1L
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var wordText by remember(keySeed) { mutableStateOf(word?.word.orEmpty()) }
    var hiraganaText by remember(keySeed) { mutableStateOf(word?.hiragana.orEmpty()) }
    var pitchText by remember(keySeed) {
        mutableStateOf(
            if (word != null && word.pitchAccent >= 0) word.pitchAccent.toString() else ""
        )
    }
    var posText by remember(keySeed) { mutableStateOf(word?.partOfSpeech.orEmpty()) }
    var meaningText by remember(keySeed) { mutableStateOf(word?.meaning.orEmpty()) }
    var categoriesText by remember(keySeed) { mutableStateOf(word?.categories.orEmpty()) }
    var usageText by remember(keySeed) { mutableStateOf(word?.usage.orEmpty()) }

    var nextExampleId by remember(keySeed) { mutableIntStateOf(examples.size + 1) }
    val editableExamples = remember(keySeed) {
        mutableStateListOf<EditableExample>().apply {
            examples.forEachIndexed { idx, ex ->
                add(EditableExample(id = idx + 1, jp = ex.jp, cn = ex.cn))
            }
        }
    }

    val parsedPitch = pitchText.trim().toIntOrNull()?.takeIf { it >= 0 } ?: -1
    val selectedTags = remember(categoriesText) { parseCategoryTags(categoriesText) }
    val allCandidateTags = remember(suggestedCategories, selectedTags) {
        (suggestedCategories + DEFAULT_SUGGESTED_CATEGORIES + selectedTags)
            .distinct()
            .take(12)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = if (isCreateMode) "手动录入词条" else "编辑词条",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )

            OutlinedTextField(
                value = wordText,
                onValueChange = { wordText = it },
                label = { Text("单词 / 汉字 *") },
                placeholder = { Text("例如：桜 / 食べる") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )
            OutlinedTextField(
                value = hiraganaText,
                onValueChange = { hiraganaText = it },
                label = { Text("平假名读音 *") },
                placeholder = { Text("例如：さくら / たべる") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )

            if (hiraganaText.isNotBlank()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "音调实时预览",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        PitchAccentView(
                            hiragana = hiraganaText.trim(),
                            pitchAccent = parsedPitch,
                            kanaFontSize = 18.sp,
                            lineHeightDp = 14.dp,
                            showPatternLabel = true
                        )
                    }
                }
            }

            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(
                    items = listOf(-1 to "不标", 0 to "⓪", 1 to "①", 2 to "②", 3 to "③", 4 to "④"),
                    key = { it.first }
                ) { (value, label) ->
                    FilterChip(
                        selected = parsedPitch == value,
                        onClick = {
                            pitchText = if (value < 0) "" else value.toString()
                        },
                        label = { Text(label, maxLines = 1) }
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = pitchText,
                    onValueChange = { pitchText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("音调核数字") },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(12.dp)
                )
                OutlinedTextField(
                    value = posText,
                    onValueChange = { posText = it },
                    label = { Text("词性") },
                    placeholder = { Text("如：名词 / 五段他动词") },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )
            }

            OutlinedTextField(
                value = meaningText,
                onValueChange = { meaningText = it },
                label = { Text("中文释义") },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            )

            OutlinedTextField(
                value = categoriesText,
                onValueChange = { categoriesText = it },
                label = { Text("分类标签（逗号分隔，或点选下方推荐）") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )

            if (allCandidateTags.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    allCandidateTags.forEach { tag ->
                        val isSelected = tag in selectedTags
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                val nextTags = if (isSelected) {
                                    selectedTags - tag
                                } else {
                                    selectedTags + tag
                                }
                                categoriesText = joinCategoryTags(nextTags)
                            },
                            label = { Text(tag) }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = usageText,
                onValueChange = { usageText = it },
                label = { Text("常用搭配与用法") },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "例句",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                TextButton(
                    onClick = {
                        editableExamples.add(EditableExample(id = nextExampleId++))
                    }
                ) {
                    Icon(imageVector = Icons.Default.Add, contentDescription = null)
                    Text("添加例句")
                }
            }

            editableExamples.forEachIndexed { idx, item ->
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "例句 ${idx + 1}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        IconButton(onClick = { editableExamples.removeAt(idx) }) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = "删除例句"
                            )
                        }
                    }
                    OutlinedTextField(
                        value = item.jp,
                        onValueChange = { editableExamples[idx] = item.copy(jp = it) },
                        label = { Text("日语例句") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                    OutlinedTextField(
                        value = item.cn,
                        onValueChange = { editableExamples[idx] = item.copy(cn = it) },
                        label = { Text("中文翻译") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("取消")
                }
                Button(
                    onClick = {
                        onSave(
                            wordText,
                            hiraganaText,
                            pitchText,
                            posText,
                            meaningText,
                            categoriesText,
                            usageText,
                            editableExamples.toList()
                        )
                    },
                    modifier = Modifier.weight(1f),
                    enabled = wordText.isNotBlank() && hiraganaText.isNotBlank()
                ) {
                    Text(if (isCreateMode) "保存词条" else "保存修改")
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
