package com.nemuria.miya.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.nemuria.miya.domain.model.DndWindow
import com.nemuria.miya.ui.theme.MiyaTheme

private val DayLabels = listOf("월", "화", "수", "목", "금", "토", "일")

@Composable
fun ProfileScreen(
    viewModel: ProfileViewModel = hiltViewModel(),
    onBack: () -> Unit = {},
) {
    val uiState by viewModel.uiState.collectAsState()
    val colors = MiyaTheme.colors

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .padding(16.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "뒤로가기",
                    tint = colors.primary,
                    modifier = Modifier
                        .size(28.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onBack,
                        ),
                )
                Text(
                    "설정",
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.primary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 12.dp),
                )
            }
            Spacer(Modifier.height(24.dp))
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("방해금지 시간", color = colors.primary, fontWeight = FontWeight.Bold)
                BulkDndButton(onApply = { start, end -> viewModel.applyDndToAllDays(start, end) })
            }
            Spacer(Modifier.height(8.dp))
        }

        items(uiState.dndWindows) { window ->
            DndWindowRow(window = window, onChange = { viewModel.setDndWindow(it) })
            Spacer(Modifier.height(8.dp))
        }

        item { Spacer(Modifier.height(120.dp)) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BulkDndButton(onApply: (startMinute: Int, endMinute: Int) -> Unit) {
    val colors = MiyaTheme.colors
    var editingStart by remember { mutableStateOf(false) }
    var editingEnd by remember { mutableStateOf(false) }
    var pendingStartMinute by remember { mutableStateOf(0) }

    TextButton(onClick = { editingStart = true }) {
        Text("요일 일괄 설정", color = colors.primary, fontWeight = FontWeight.Bold)
    }

    if (editingStart) {
        val state = rememberTimePickerState(initialHour = 22, initialMinute = 0)
        AlertDialog(
            onDismissRequest = { editingStart = false },
            title = { Text("시작 시간 (모든 요일)") },
            confirmButton = {
                TextButton(onClick = {
                    pendingStartMinute = state.hour * 60 + state.minute
                    editingStart = false
                    editingEnd = true
                }) { Text("다음") }
            },
            dismissButton = { TextButton(onClick = { editingStart = false }) { Text("취소") } },
            text = { TimePicker(state = state) },
        )
    }

    if (editingEnd) {
        val state = rememberTimePickerState(initialHour = 7, initialMinute = 0)
        AlertDialog(
            onDismissRequest = { editingEnd = false },
            title = { Text("종료 시간 (모든 요일)") },
            confirmButton = {
                TextButton(onClick = {
                    onApply(pendingStartMinute, state.hour * 60 + state.minute)
                    editingEnd = false
                }) { Text("적용") }
            },
            dismissButton = { TextButton(onClick = { editingEnd = false }) { Text("취소") } },
            text = { TimePicker(state = state) },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DndWindowRow(window: DndWindow, onChange: (DndWindow) -> Unit) {
    val colors = MiyaTheme.colors
    var editingStart by remember { mutableStateOf(false) }
    var editingEnd by remember { mutableStateOf(false) }

    Card(colors = CardDefaults.cardColors(containerColor = colors.surfaceA), shape = RoundedCornerShape(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = DayLabels[window.dayOfWeek - 1],
                color = colors.onSurfaceA,
                modifier = Modifier.padding(end = 12.dp),
            )
            TextButton(onClick = { editingStart = true }, enabled = window.enabled) {
                Text("%02d:%02d".format(window.startMinute / 60, window.startMinute % 60), color = colors.primary)
            }
            Text("~", color = colors.onSurfaceA.copy(alpha = 0.5f))
            TextButton(onClick = { editingEnd = true }, enabled = window.enabled) {
                Text("%02d:%02d".format(window.endMinute / 60, window.endMinute % 60), color = colors.primary)
            }
            Spacer(Modifier.weight(1f))
            Switch(
                checked = window.enabled,
                onCheckedChange = { onChange(window.copy(enabled = it)) },
                colors = MiyaTheme.switchColors,
            )
        }
    }

    if (editingStart) {
        val state = rememberTimePickerState(
            initialHour = window.startMinute / 60,
            initialMinute = window.startMinute % 60,
        )
        AlertDialog(
            onDismissRequest = { editingStart = false },
            confirmButton = {
                TextButton(onClick = {
                    onChange(window.copy(startMinute = state.hour * 60 + state.minute))
                    editingStart = false
                }) { Text("확인") }
            },
            dismissButton = { TextButton(onClick = { editingStart = false }) { Text("취소") } },
            text = { TimePicker(state = state) },
        )
    }

    if (editingEnd) {
        val state = rememberTimePickerState(
            initialHour = window.endMinute / 60,
            initialMinute = window.endMinute % 60,
        )
        AlertDialog(
            onDismissRequest = { editingEnd = false },
            confirmButton = {
                TextButton(onClick = {
                    onChange(window.copy(endMinute = state.hour * 60 + state.minute))
                    editingEnd = false
                }) { Text("확인") }
            },
            dismissButton = { TextButton(onClick = { editingEnd = false }) { Text("취소") } },
            text = { TimePicker(state = state) },
        )
    }
}
