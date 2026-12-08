package com.kotonote.app.ui.wordlist

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kotonote.app.data.local.WordEntity
import com.kotonote.app.domain.pitch.formatPitchNumber

@Composable
fun AddWordDialog(
    state: AddWordDialogState,
    onInputChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onSubmit: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenManualCreate: () -> Unit,
    onOpenExistingWord: (Long) -> Unit,
    onOverwriteDuplicate: () -> Unit,
    onResetDuplicate: () -> Unit
) {
    if (!state.isVisible) return

    val existing = state.duplicateExisting
    val candidate = state.duplicateCandidate

    if (existing != null && candidate != null) {
        DuplicateWordConfirmDialog(
            existing = existing,
            candidate = candidate,
            onDismiss = onDismiss,
            onBack = onResetDuplicate,
            onOpenExisting = { onOpenExistingWord(existing.id) },
            onOverwrite = onOverwriteDuplicate
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("添加日语词条") },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (!state.hasApiKey) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = "尚未配置 DeepSeek API Key",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "配置后可自动生成假名、音调核、释义与例句；也可以直接手动录入词条。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = onOpenSettings) {
                                    Text("配置 API Key")
                                }
                                Button(onClick = onOpenManualCreate) {
                                    Text("手动录入")
                                }
                            }
                        }
                    }
                } else {
                    Text(
                        text = "输入日文汉字、假名或短语，DeepSeek 将自动补全假名、音调、释义与例句。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = state.inputText,
                        onValueChange = onInputChange,
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !state.isLoading,
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        placeholder = { Text("例如：桜、食べます、頑張る") },
                        trailingIcon = {
                            if (state.inputText.isNotEmpty() && !state.isLoading) {
                                IconButton(onClick = { onInputChange("") }) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "清除"
                                    )
                                }
                            }
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { onSubmit() })
                    )

                    if (state.isLoading) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "正在通过 DeepSeek 解析词条…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (!state.errorMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = state.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                        if (state.isAuthError) {
                            TextButton(onClick = onOpenSettings) {
                                Text("前往设置检查 API Key")
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    TextButton(
                        onClick = onOpenManualCreate,
                        enabled = !state.isLoading
                    ) {
                        Icon(
                            imageVector = Icons.Default.EditNote,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("不查词，直接手动录入")
                    }
                }
            }
        },
        confirmButton = {
            if (state.hasApiKey) {
                Button(
                    onClick = onSubmit,
                    enabled = !state.isLoading && state.inputText.isNotBlank()
                ) {
                    Text("查询并保存")
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !state.isLoading
            ) {
                Text("取消")
            }
        }
    )
}

@Composable
private fun DuplicateWordConfirmDialog(
    existing: WordEntity,
    candidate: WordEntity,
    onDismiss: () -> Unit,
    onBack: () -> Unit,
    onOpenExisting: () -> Unit,
    onOverwrite: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("词库中已存在该词条") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "「${existing.word}」已在您的词书中，您可以直接查看已有记录，或使用新解析内容覆盖更新（将保留收藏和复习进度）。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = "已有词条 · ${existing.hiragana} ${formatPitchNumber(existing.pitchAccent)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = existing.meaning,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = "新解析 · ${candidate.hiragana} ${formatPitchNumber(candidate.pitchAccent)}",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = candidate.meaning,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onOpenExisting) {
                    Text("查看已有")
                }
                Button(onClick = onOverwrite) {
                    Text("覆盖更新")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onBack) {
                Text("返回")
            }
        }
    )
}
