package com.nemuria.miya.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import com.nemuria.miya.domain.model.VoiceAsset
import com.nemuria.miya.ui.theme.MiyaTheme

private val DayLabels = listOf("월", "화", "수", "목", "금", "토", "일")

@Composable
fun ProfileScreen(viewModel: ProfileViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsState()
    val colors = MiyaTheme.colors

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(colors.background).padding(16.dp),
    ) {
        item {
            Text("설정", style = MaterialTheme.typography.headlineSmall, color = colors.primary, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(24.dp))
        }

        item {
            Card(colors = CardDefaults.cardColors(containerColor = colors.surfaceA), shape = RoundedCornerShape(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("방송 알림 받기", color = colors.onSurfaceA, fontWeight = FontWeight.Bold)
                        Text("미야가 올린 방송을 시작 시각에 음성 알람으로 알려드려요.", color = colors.onSurfaceA.copy(alpha = 0.6f))
                    }
                    Switch(
                        checked = uiState.settings.enabled,
                        onCheckedChange = { viewModel.setEnabled(it) },
                        colors = SwitchDefaults.colors(checkedThumbColor = colors.primary),
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        item {
            VoiceSelector(
                voices = uiState.availableVoices,
                selectedVoiceId = uiState.settings.voiceId,
                onSelect = { viewModel.setVoiceId(it) },
            )
            Spacer(Modifier.height(24.dp))
        }

        item {
            Text("방해금지 시간", color = colors.primary, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
        }

        items(uiState.dndWindows) { window ->
            DndWindowRow(window = window, onChange = { viewModel.setDndWindow(it) })
            Spacer(Modifier.height(8.dp))
        }

        item { Spacer(Modifier.height(120.dp)) }
    }
}

@Composable
private fun VoiceSelector(
    voices: List<VoiceAsset>,
    selectedVoiceId: String,
    onSelect: (String) -> Unit,
) {
    val colors = MiyaTheme.colors
    var expanded by remember { mutableStateOf(false) }
    val selectedName = voices.find { it.id == selectedVoiceId }?.name ?: "선택 안 함"

    Card(colors = CardDefaults.cardColors(containerColor = colors.surfaceA), shape = RoundedCornerShape(16.dp)) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Text("알림 목소리", color = colors.onSurfaceA, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = { expanded = true }) {
                Text(selectedName, color = colors.primary)
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                voices.forEach { voice ->
                    DropdownMenuItem(
                        text = { Text(voice.name) },
                        onClick = {
                            onSelect(voice.id)
                            expanded = false
                        },
                    )
                }
            }
        }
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
                colors = SwitchDefaults.colors(checkedThumbColor = colors.primary),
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
