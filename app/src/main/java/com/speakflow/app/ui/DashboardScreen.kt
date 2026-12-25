package com.speakflow.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.speakflow.app.data.InterviewMode
import com.speakflow.app.R
import com.speakflow.app.data.PracticeType
import com.speakflow.app.data.QuestionStore
import kotlin.math.roundToInt

@Composable
fun DashboardScreen(
    store: QuestionStore,
    revision: Int,
    speechRate: Float,
    onSpeechRateChange: (Float) -> Unit,
    onImport: (PracticeType) -> Unit,
    onStartPractice: (PracticeType, Boolean, InterviewMode) -> Unit,
    onStoreChanged: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 18.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = painterResource(R.drawable.ic_launcher_foreground),
                    contentDescription = "SpeakFlow microphone",
                    modifier = Modifier.size(40.dp),
                )
                Column(modifier = Modifier.padding(start = 10.dp)) {
                    Text("SpeakFlow", fontSize = 23.sp, fontWeight = FontWeight.Bold)
                }
            }
            SpeechRateSelector(speechRate = speechRate, onRateSelected = onSpeechRateChange)
        }

        Spacer(Modifier.height(27.dp))
        Text("Choose your practice", fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        Text(
            "Build confidence one response at a time.",
            color = TextSecondary,
            modifier = Modifier.padding(top = 5.dp, bottom = 18.dp),
        )

        PracticeType.entries.forEach { type ->
            PracticeTaskCard(
                type = type,
                store = store,
                revision = revision,
                onImport = { onImport(type) },
                onStartPractice = { onlyUncompleted, interviewMode ->
                    onStartPractice(type, onlyUncompleted, interviewMode)
                },
                onStoreChanged = onStoreChanged,
            )
            Spacer(Modifier.height(16.dp))
        }

        Text(
            "Everything stays on this device. Imported questions and practice progress are stored locally.",
            color = TextSecondary,
            fontSize = 12.sp,
            modifier = Modifier.padding(top = 2.dp, bottom = 12.dp),
        )
    }
}

@Composable
private fun SpeechRateSelector(speechRate: Float, onRateSelected: (Float) -> Unit) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(SurfaceCard)
            .padding(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf(0.8f, 1.0f, 1.2f).forEach { rate ->
            val selected = speechRate == rate
            FilterChip(
                selected = selected,
                onClick = { onRateSelected(rate) },
                label = { Text("${rate}x", fontSize = 11.sp, fontWeight = FontWeight.Medium) },
                modifier = Modifier.padding(horizontal = 1.dp),
                shape = CircleShape,
                border = null,
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = BlueAccent,
                    selectedLabelColor = Color.White,
                    containerColor = Color.Transparent,
                    labelColor = TextSecondary,
                ),
            )
        }
    }
}

@Composable
private fun PracticeTaskCard(
    type: PracticeType,
    store: QuestionStore,
    revision: Int,
    onImport: () -> Unit,
    onStartPractice: (Boolean, InterviewMode) -> Unit,
    onStoreChanged: () -> Unit,
) {
    val questions = remember(revision, type) { store.getQuestions(type) }
    var onlyUncompleted by remember(revision, type) {
        mutableStateOf(store.shouldPracticeUncompletedOnly(type))
    }
    var interviewMode by remember(revision, type) {
        mutableStateOf(store.getInterviewMode())
    }
    var resetDialog by remember { mutableStateOf(false) }
    var clearDialog by remember { mutableStateOf(false) }
    val accent = if (type == PracticeType.LISTEN_REPEAT) BlueAccent else VioletAccent
    val completed = questions.count { it.isCompleted }
    val available = if (onlyUncompleted) questions.size - completed else questions.size
    val subtitle = if (type == PracticeType.LISTEN_REPEAT) {
        "12s response timer • Audio memory & pronunciation"
    } else if (interviewMode == InterviewMode.SPEED_DRILL) {
        "45-30-20s response timer • Fluency & compression"
    } else {
        "45s response timer • Spontaneous speaking & fluency"
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceCard),
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (type == PracticeType.LISTEN_REPEAT) "01" else "02",
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(accent.copy(alpha = 0.16f))
                        .padding(horizontal = 11.dp, vertical = 8.dp),
                    color = accent,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                )
                Column(modifier = Modifier.padding(start = 12.dp)) {
                    Text(type.title, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                    Text(subtitle, color = TextSecondary, fontSize = 12.sp)
                }
            }

            if (type == PracticeType.INTERVIEW) {
                Text(
                    "Interview mode",
                    color = TextSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 15.dp, bottom = 4.dp),
                )
                listOf(
                    InterviewMode.STANDARD to ("Standard Mode" to "45s"),
                    InterviewMode.SPEED_DRILL to ("45-30-20 Speed Drill" to "45 / 30 / 20s"),
                ).forEach { (mode, labels) ->
                    val selected = interviewMode == mode
                    FilterChip(
                        selected = selected,
                        onClick = {
                            interviewMode = mode
                            store.setInterviewMode(mode)
                        },
                        label = {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(labels.first, fontSize = 13.sp)
                                Text(labels.second, fontSize = 12.sp)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(13.dp),
                        border = null,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accent.copy(alpha = 0.2f),
                            selectedLabelColor = TextPrimary,
                            containerColor = Background,
                            labelColor = TextSecondary,
                        ),
                    )
                }
                Spacer(Modifier.height(8.dp))
            }

            Spacer(Modifier.height(20.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("$completed / ${questions.size} Completed", color = TextSecondary, fontSize = 13.sp)
                Text("${(completed.toFloat() / questions.size.coerceAtLeast(1) * 100).roundToInt()}%",
                    color = accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            androidx.compose.material3.LinearProgressIndicator(
                progress = { completed.toFloat() / questions.size.coerceAtLeast(1) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                color = accent,
                trackColor = BorderColor,
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Practice Uncompleted Only", fontSize = 13.sp, color = TextPrimary)
                Switch(
                    checked = onlyUncompleted,
                    onCheckedChange = {
                        onlyUncompleted = it
                        store.setPracticeUncompletedOnly(type, it)
                    },
                )
            }

            Button(
                onClick = {
                    onStartPractice(
                        onlyUncompleted,
                        if (type == PracticeType.INTERVIEW) interviewMode else InterviewMode.STANDARD,
                    )
                },
                enabled = available > 0,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = accent),
            ) {
                Text("Start Practice", fontWeight = FontWeight.SemiBold)
            }
            if (available == 0) {
                Text(
                    if (questions.isEmpty()) "Import questions to start practicing."
                    else "All questions are completed. Turn off the filter to practice again.",
                    color = TextSecondary,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 7.dp),
                )
            }
            OutlinedButton(
                onClick = onImport,
                modifier = Modifier.fillMaxWidth().padding(top = 9.dp).height(45.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text("Import Questions", color = accent)
            }

            Divider(
                color = BorderColor,
                modifier = Modifier.padding(vertical = 14.dp),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = { resetDialog = true }, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
                    Text("Reset Progress", fontSize = 12.sp, color = TextSecondary)
                }
                TextButton(onClick = { clearDialog = true }, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
                    Text("Clear All Questions", fontSize = 12.sp, color = RecordingRed)
                }
            }
        }
    }

    if (resetDialog) {
        AlertDialog(
            onDismissRequest = { resetDialog = false },
            title = { Text("Reset progress?") },
            text = { Text("All ${type.title} questions will be marked as uncompleted.") },
            confirmButton = {
                TextButton(onClick = {
                    store.resetProgress(type)
                    resetDialog = false
                    onStoreChanged()
                }) { Text("Reset") }
            },
            dismissButton = { TextButton(onClick = { resetDialog = false }) { Text("Cancel") } },
            containerColor = SurfaceCard,
        )
    }
    if (clearDialog) {
        AlertDialog(
            onDismissRequest = { clearDialog = false },
            title = { Text("Clear all questions?") },
            text = { Text("This permanently removes all ${type.title} questions and their progress from this device.") },
            confirmButton = {
                TextButton(onClick = {
                    store.clearQuestions(type)
                    clearDialog = false
                    onStoreChanged()
                }) { Text("Clear all", color = RecordingRed) }
            },
            dismissButton = { TextButton(onClick = { clearDialog = false }) { Text("Cancel") } },
            containerColor = SurfaceCard,
        )
    }
}
