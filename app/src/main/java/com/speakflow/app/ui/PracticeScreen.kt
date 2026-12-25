package com.speakflow.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.media.ToneGenerator
import android.os.Build
import android.os.SystemClock
import android.speech.tts.UtteranceProgressListener
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.speakflow.app.SpeechController
import com.speakflow.app.data.PracticeQuestion
import com.speakflow.app.data.PracticeType
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import kotlin.math.ceil

private enum class PracticePhase {
    LISTENING,
    RECORDING,
    REVIEW,
}

private val SPEED_DRILL_DURATIONS = intArrayOf(45, 30, 20)

@Composable
fun PracticeScreen(
    type: PracticeType,
    questions: List<PracticeQuestion>,
    speechController: SpeechController,
    speechReady: Boolean,
    speechInitializationComplete: Boolean,
    speedDrill: Boolean,
    onCompleted: (String) -> Unit,
    onExit: () -> Unit,
) {
    val context = LocalContext.current
    val responseFile = remember { File(context.cacheDir, "last_response.m4a") }
    val toneGenerator = remember { ToneGenerator(AudioManager.STREAM_MUSIC, 80) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var drillRound by remember { mutableIntStateOf(0) }
    val durationSeconds = if (speedDrill) SPEED_DRILL_DURATIONS[drillRound] else type.durationSeconds
    val durationMs = durationSeconds * 1_000L
    val accent = if (type == PracticeType.LISTEN_REPEAT) BlueAccent else VioletAccent

    var questionIndex by remember { mutableIntStateOf(0) }
    var replayIndex by remember { mutableIntStateOf(0) }
    var phase by remember { mutableStateOf(PracticePhase.LISTENING) }
    var revealed by remember { mutableStateOf(false) }
    var timerRunning by remember { mutableStateOf(false) }
    var remainingMs by remember { mutableLongStateOf(durationMs) }
    var expectedUtteranceId by remember { mutableStateOf("") }
    var audioCaptured by remember { mutableStateOf(false) }
    var recordingError by remember { mutableStateOf(false) }
    var microphoneGranted by remember {
        mutableStateOf(
            context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    var permissionResolved by remember { mutableStateOf(microphoneGranted) }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var playbackActive by remember { mutableStateOf(false) }
    var speechError by remember { mutableStateOf(false) }

    val currentQuestion = questions.getOrNull(questionIndex)
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        microphoneGranted = granted
        permissionResolved = true
    }

    fun releaseRecorder(): Boolean {
        val activeRecorder = recorder ?: return false
        var stoppedSuccessfully = false
        try {
            activeRecorder.stop()
            stoppedSuccessfully = responseFile.exists() && responseFile.length() > 0L
        } catch (_: RuntimeException) {
            responseFile.delete()
        } finally {
            activeRecorder.release()
            recorder = null
        }
        return stoppedSuccessfully
    }

    fun stopPlayback() {
        player?.let { activePlayer ->
            try {
                activePlayer.stop()
            } catch (_: IllegalStateException) {
                // The player may already have completed.
            } finally {
                activePlayer.release()
            }
        }
        player = null
        playbackActive = false
    }

    fun beginRecording() {
        audioCaptured = false
        recordingError = false
        responseFile.delete()
        if (!microphoneGranted) return

        val newRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        try {
            newRecorder.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setOutputFile(responseFile.absolutePath)
                prepare()
                start()
            }
            recorder = newRecorder
        } catch (exception: IOException) {
            newRecorder.release()
            recordingError = true
            scope.launch { snackbarHostState.showSnackbar("Recording could not start: ${exception.localizedMessage ?: "I/O error"}") }
        } catch (exception: RuntimeException) {
            newRecorder.release()
            recordingError = true
            scope.launch { snackbarHostState.showSnackbar("Recording could not start: ${exception.localizedMessage ?: "microphone unavailable"}") }
        }
    }

    fun finishResponse() {
        if (phase != PracticePhase.RECORDING) return
        timerRunning = false
        remainingMs = 0L
        phase = PracticePhase.REVIEW
        revealed = true
        audioCaptured = releaseRecorder()
        toneGenerator.startTone(ToneGenerator.TONE_PROP_ACK, 180)
        if (recordingError) {
            scope.launch { snackbarHostState.showSnackbar("Your response was not recorded. Check microphone access and try again.") }
        } else if (microphoneGranted && !audioCaptured) {
            scope.launch { snackbarHostState.showSnackbar("No recording was saved. Replay the prompt to try again.") }
        }
    }

    val onSpeechDone = rememberUpdatedState<(String) -> Unit> { utteranceId ->
        scope.launch {
            if (utteranceId == expectedUtteranceId && phase == PracticePhase.LISTENING) {
                toneGenerator.startTone(ToneGenerator.TONE_PROP_BEEP, 200)
                phase = PracticePhase.RECORDING
                remainingMs = durationMs
                timerRunning = true
                beginRecording()
            }
        }
    }
    val onSpeechError = rememberUpdatedState<(String) -> Unit> { utteranceId ->
        scope.launch {
            if (utteranceId == expectedUtteranceId) {
                speechError = true
                revealed = true
                snackbarHostState.showSnackbar("The prompt could not be spoken. Check that an English voice is installed, then replay.")
            }
        }
    }

    LaunchedEffect(microphoneGranted) {
        if (microphoneGranted) {
            permissionResolved = true
        } else if (!permissionResolved) {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    LaunchedEffect(speechInitializationComplete, speechReady) {
        if (speechInitializationComplete && !speechReady) {
            speechError = true
            revealed = true
            snackbarHostState.showSnackbar(
                "Text-to-speech could not initialize. Check that an English voice is installed on your device.",
            )
        }
    }

    DisposableEffect(speechController) {
        speechController.setProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit

            override fun onDone(utteranceId: String?) {
                utteranceId?.let(onSpeechDone.value)
            }

            override fun onError(utteranceId: String?) {
                utteranceId?.let(onSpeechError.value)
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                utteranceId?.let(onSpeechError.value)
            }
        })
        onDispose {
            speechController.stop()
        }
    }

    DisposableEffect(toneGenerator) {
        onDispose {
            speechController.stop()
            recorder?.let { activeRecorder ->
                try {
                    activeRecorder.stop()
                } catch (_: RuntimeException) {
                    responseFile.delete()
                } finally {
                    activeRecorder.release()
                }
            }
            player?.release()
            toneGenerator.release()
            responseFile.delete()
        }
    }

    LaunchedEffect(
        speechReady,
        speechInitializationComplete,
        permissionResolved,
        questionIndex,
        replayIndex,
        drillRound,
        speedDrill,
    ) {
        val question = currentQuestion ?: return@LaunchedEffect
        if (!speechReady || !permissionResolved) return@LaunchedEffect
        timerRunning = false
        expectedUtteranceId = ""
        releaseRecorder()
        stopPlayback()
        responseFile.delete()
        audioCaptured = false
        speechError = false
        recordingError = false
        phase = PracticePhase.LISTENING
        revealed = speedDrill && drillRound > 0
        remainingMs = durationMs
        speechController.stop()
        if (speedDrill && drillRound > 0) {
            toneGenerator.startTone(ToneGenerator.TONE_PROP_BEEP, 200)
            phase = PracticePhase.RECORDING
            timerRunning = true
            beginRecording()
            return@LaunchedEffect
        }
        delay(400L)
        val utteranceId = "speakflow-${question.id}-$questionIndex-$replayIndex"
        expectedUtteranceId = utteranceId
        if (!speechController.speak(question.text, utteranceId)) {
            speechError = true
            revealed = true
            snackbarHostState.showSnackbar("Text-to-speech is not ready. Please try again.")
        }
    }

    LaunchedEffect(timerRunning, questionIndex, replayIndex, drillRound) {
        if (timerRunning) {
            val deadline = SystemClock.elapsedRealtime() + remainingMs
            while (true) {
                val timeLeft = (deadline - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
                remainingMs = timeLeft
                if (timeLeft == 0L) break
                delay(minOf(50L, timeLeft))
            }
            finishResponse()
        }
    }

    if (currentQuestion == null) {
        Column(
            modifier = Modifier.fillMaxSize().background(Background).padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("No questions are available for this session.", textAlign = TextAlign.Center)
            Button(onClick = onExit, modifier = Modifier.padding(top = 18.dp)) { Text("Back to Dashboard") }
        }
        return
    }

    val totalQuestions = questions.size
    val progress = (questionIndex + 1).toFloat() / totalQuestions

    Scaffold(
        containerColor = Background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { contentPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Background)
                .verticalScroll(rememberScrollState())
                .padding(contentPadding)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = {
                    timerRunning = false
                    expectedUtteranceId = ""
                    speechController.stop()
                    releaseRecorder()
                    stopPlayback()
                    onExit()
                }) {
                    Text("‹ Exit", color = TextPrimary, fontSize = 15.sp)
                }
                Text("Question ${questionIndex + 1} of $totalQuestions", fontWeight = FontWeight.SemiBold)
                TextButton(
                    onClick = { revealed = !revealed },
                    modifier = Modifier.semantics {
                        contentDescription = if (revealed) "Hide prompt text" else "Reveal prompt text"
                    },
                ) {
                    EyeIcon(revealed)
                }
            }
            if (speedDrill) {
                Text(
                    "Speed Drill: Round ${drillRound + 1} of 3 (${durationSeconds}s)",
                    color = VioletAccent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .padding(top = 5.dp)
                        .background(VioletAccent.copy(alpha = 0.14f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 13.dp, vertical = 8.dp),
                )
                Text(
                    when (drillRound) {
                        0 -> "Give a full, detailed answer."
                        1 -> "Summarize the same answer more tightly."
                        else -> "Keep only the core points and speak quickly."
                    },
                    color = TextSecondary,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 5.dp),
                )
            }
            androidx.compose.material3.LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                color = accent,
                trackColor = BorderColor,
            )

            Spacer(Modifier.height(27.dp))
            StatusBadge(phase, speechReady, speechInitializationComplete, speechError)
            Spacer(Modifier.height(16.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceCard, RoundedCornerShape(22.dp))
                    .padding(horizontal = 19.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (revealed) {
                    Text(
                        currentQuestion.text,
                        fontSize = 21.sp,
                        lineHeight = 30.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                    )
                } else {
                    Text(
                        "Audio Only Mode",
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 17.sp,
                    )
                    Text(
                        "Tap the eye icon to reveal text",
                        color = TextSecondary,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(top = 5.dp),
                    )
                    if (phase == PracticePhase.LISTENING && !speechError) {
                        Soundwave(modifier = Modifier.padding(top = 17.dp), color = accent)
                    }
                }
            }

            if (phase == PracticePhase.RECORDING) {
                CircularCountdown(
                    remainingMs = remainingMs,
                    durationMs = durationMs,
                    modifier = Modifier.padding(top = 24.dp),
                )
            } else if (phase == PracticePhase.LISTENING) {
                Text(
                    if (!speechReady) "Preparing speech engine…"
                    else if (speechError) "Check your installed English voice, then try again."
                    else "Listen carefully. Your response timer starts after the prompt.",
                    color = TextSecondary,
                    textAlign = TextAlign.Center,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 24.dp),
                )
            } else {
                Text(
                    if (audioCaptured) "Recording saved for playback."
                    else "Your response is ready to review.",
                    color = SuccessGreen,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 22.dp),
                )
            }

            if (!microphoneGranted) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp)
                        .background(RecordingRed.copy(alpha = 0.12f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Microphone access is off. Recording is unavailable.", color = TextSecondary, fontSize = 11.sp,
                        modifier = Modifier.weight(1f))
                    TextButton(onClick = {
                        permissionResolved = false
                        permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }) {
                        Text("Allow", color = RecordingRed, fontSize = 12.sp)
                    }
                }
            }

            Spacer(Modifier.height(26.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = {
                        timerRunning = false
                        expectedUtteranceId = ""
                        speechController.stop()
                        releaseRecorder()
                        stopPlayback()
                        responseFile.delete()
                        remainingMs = durationMs
                        audioCaptured = false
                        replayIndex++
                    },
                    enabled = speechReady,
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text(
                        if (speedDrill && drillRound > 0) "Restart Round" else "Replay Audio",
                        fontSize = 12.sp,
                    )
                }
                OutlinedButton(
                    onClick = {
                        if (playbackActive) {
                            stopPlayback()
                        } else if (audioCaptured && responseFile.exists()) {
                            val newPlayer = MediaPlayer()
                            try {
                                newPlayer.setDataSource(responseFile.absolutePath)
                                newPlayer.setOnCompletionListener { completedPlayer ->
                                    completedPlayer.release()
                                    if (player === completedPlayer) {
                                        player = null
                                        playbackActive = false
                                    }
                                }
                                newPlayer.prepare()
                                newPlayer.start()
                                player = newPlayer
                                playbackActive = true
                            } catch (exception: IOException) {
                                newPlayer.release()
                                scope.launch { snackbarHostState.showSnackbar("Playback failed: ${exception.localizedMessage ?: "I/O error"}") }
                            } catch (exception: IllegalStateException) {
                                newPlayer.release()
                                scope.launch { snackbarHostState.showSnackbar("Playback failed: audio could not be opened.") }
                            }
                        }
                    },
                    enabled = playbackActive || (phase == PracticePhase.REVIEW && audioCaptured),
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text(if (playbackActive) "Stop Playback" else "Play My Recording", fontSize = 12.sp)
                }
            }
            if (phase == PracticePhase.RECORDING) {
                Button(
                    onClick = { finishResponse() },
                    modifier = Modifier.fillMaxWidth().padding(top = 11.dp).height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = RecordingRed),
                ) {
                    Text("Stop Early", fontWeight = FontWeight.SemiBold)
                }
            }
            if (phase == PracticePhase.REVIEW) {
                Button(
                    onClick = {
                        timerRunning = false
                        expectedUtteranceId = ""
                        stopPlayback()
                        responseFile.delete()
                        audioCaptured = false
                        if (speedDrill && drillRound < SPEED_DRILL_DURATIONS.lastIndex) {
                            drillRound++
                        } else {
                            onCompleted(currentQuestion.id)
                            if (questionIndex == totalQuestions - 1) {
                                onExit()
                            } else {
                                drillRound = 0
                                questionIndex++
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().padding(top = 11.dp).height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                ) {
                    Text(
                        when {
                            speedDrill && drillRound < SPEED_DRILL_DURATIONS.lastIndex ->
                                "Next Round (${SPEED_DRILL_DURATIONS[drillRound + 1]}s)"
                            questionIndex == totalQuestions - 1 -> "Finish Session"
                            else -> "Next Question"
                        },
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun StatusBadge(
    phase: PracticePhase,
    speechReady: Boolean,
    speechInitializationComplete: Boolean,
    speechError: Boolean,
) {
    val color = when {
        speechError -> RecordingRed
        phase == PracticePhase.RECORDING -> RecordingRed
        phase == PracticePhase.REVIEW -> SuccessGreen
        else -> BlueAccent
    }
    val label = when {
        speechError && speechInitializationComplete && !speechReady -> "TEXT-TO-SPEECH UNAVAILABLE"
        speechError -> "AUDIO UNAVAILABLE — RETRY"
        phase == PracticePhase.RECORDING -> "SPEAK NOW — RECORDING"
        phase == PracticePhase.REVIEW -> "TIME'S UP — REVIEW"
        speechReady -> "LISTENING TO PROMPT..."
        speechInitializationComplete -> "TEXT-TO-SPEECH UNAVAILABLE"
        else -> "PREPARING AUDIO..."
    }
    val transition = rememberInfiniteTransition(label = "status-pulse")
    val alpha by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse),
        label = "pulse-alpha",
    )
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.15f))
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color.copy(alpha = if (phase == PracticePhase.RECORDING) alpha else 1f)),
        )
        Text(label, color = color, fontSize = 11.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 8.dp), letterSpacing = 0.5.sp)
    }
}

@Composable
private fun Soundwave(modifier: Modifier = Modifier, color: Color) {
    val transition = rememberInfiniteTransition(label = "prompt-wave")
    val levels = (0..6).map { index ->
        transition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(420, delayMillis = index * 65),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "wave-$index",
        )
    }
    Row(
        modifier = modifier.height(30.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        levels.forEach { level ->
            Box(
                Modifier
                    .size(width = 4.dp, height = (24 * level.value).dp)
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}

@Composable
private fun CircularCountdown(remainingMs: Long, durationMs: Long, modifier: Modifier = Modifier) {
    val progress = (remainingMs.toFloat() / durationMs).coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = tween(durationMillis = 100),
        label = "countdown-progress",
    )
    val color = if (remainingMs <= 5_000L) RecordingRed else BlueAccent
    val seconds = ceil(remainingMs / 1_000.0).toInt().coerceAtLeast(0)
    Box(
        modifier = modifier.size(172.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawArc(
                color = BorderColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                style = Stroke(width = 9.dp.toPx(), cap = StrokeCap.Round),
            )
            drawArc(
                color = color,
                startAngle = -90f,
                sweepAngle = 360f * animatedProgress,
                useCenter = false,
                style = Stroke(width = 9.dp.toPx(), cap = StrokeCap.Round),
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("$seconds", fontSize = 52.sp, fontWeight = FontWeight.Bold, color = color)
            Text("SECONDS", color = TextSecondary, fontSize = 10.sp, letterSpacing = 1.1.sp)
        }
    }
}

@Composable
private fun EyeIcon(revealed: Boolean) {
    Canvas(
        modifier = Modifier
            .size(24.dp)
            .semantics {
                contentDescription = if (revealed) "Prompt text is visible" else "Prompt text is hidden"
            },
    ) {
        val eye = androidx.compose.ui.graphics.Path().apply {
            moveTo(size.width * 0.08f, size.height * 0.5f)
            quadraticTo(size.width * 0.5f, size.height * 0.05f, size.width * 0.92f, size.height * 0.5f)
            quadraticTo(size.width * 0.5f, size.height * 0.95f, size.width * 0.08f, size.height * 0.5f)
            close()
        }
        drawPath(eye, TextPrimary, style = Stroke(width = 1.8.dp.toPx()))
        drawCircle(TextPrimary, radius = size.minDimension * 0.12f, center = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f))
        if (!revealed) {
            drawLine(
                color = Background,
                start = androidx.compose.ui.geometry.Offset(size.width * 0.2f, size.height * 0.8f),
                end = androidx.compose.ui.geometry.Offset(size.width * 0.8f, size.height * 0.2f),
                strokeWidth = 4.dp.toPx(),
            )
            drawLine(
                color = TextPrimary,
                start = androidx.compose.ui.geometry.Offset(size.width * 0.2f, size.height * 0.8f),
                end = androidx.compose.ui.geometry.Offset(size.width * 0.8f, size.height * 0.2f),
                strokeWidth = 1.8.dp.toPx(),
            )
        }
    }
}
