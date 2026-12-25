package com.speakflow.app

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import com.speakflow.app.data.InterviewMode
import com.speakflow.app.data.PracticeQuestion
import com.speakflow.app.data.PracticeType
import com.speakflow.app.data.QuestionStore
import com.speakflow.app.ui.DashboardScreen
import com.speakflow.app.ui.ImportScreen
import com.speakflow.app.ui.PracticeScreen
import com.speakflow.app.ui.SpeakFlowTheme
import com.speakflow.app.ui.Background

class MainActivity : ComponentActivity() {
    private lateinit var speechController: SpeechController
    private var speechReady by mutableStateOf(false)
    private var speechInitializationComplete by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Background.toArgb()
        window.navigationBarColor = Background.toArgb()
        speechController = SpeechController(
            context = applicationContext,
            initialRate = QuestionStore(applicationContext).getSpeechRate(),
            onInitialized = { ready ->
                runOnUiThread {
                    speechReady = ready
                    speechInitializationComplete = true
                }
            },
        )

        val store = QuestionStore(applicationContext)
        setContent {
            SpeakFlowTheme {
                var screen by remember { mutableStateOf(AppScreen.DASHBOARD) }
                var importType by remember { mutableStateOf(PracticeType.LISTEN_REPEAT) }
                var practiceType by remember { mutableStateOf(PracticeType.LISTEN_REPEAT) }
                var practiceInterviewMode by remember { mutableStateOf(InterviewMode.STANDARD) }
                var speechRate by remember { mutableStateOf(store.getSpeechRate()) }
                var revision by remember { mutableIntStateOf(0) }
                var activeQuestions by remember { mutableStateOf(emptyList<PracticeQuestion>()) }

                BackHandler(enabled = screen != AppScreen.DASHBOARD) {
                    speechController.stop()
                    screen = AppScreen.DASHBOARD
                }

                when (screen) {
                    AppScreen.DASHBOARD -> DashboardScreen(
                        store = store,
                        revision = revision,
                        speechRate = speechRate,
                        onSpeechRateChange = { rate ->
                            speechRate = rate
                            store.setSpeechRate(rate)
                            speechController.setSpeechRate(rate)
                        },
                        onImport = { type ->
                            importType = type
                            screen = AppScreen.IMPORT
                        },
                        onStartPractice = { type, onlyUncompleted, interviewMode ->
                            practiceType = type
                            practiceInterviewMode = interviewMode
                            activeQuestions = store.getQuestions(type).filter {
                                !onlyUncompleted || !it.isCompleted
                            }
                            if (activeQuestions.isNotEmpty()) screen = AppScreen.PRACTICE
                        },
                        onStoreChanged = { revision++ },
                    )

                    AppScreen.IMPORT -> ImportScreen(
                        type = importType,
                        onBack = { screen = AppScreen.DASHBOARD },
                        onImport = { questions ->
                            store.addQuestions(importType, questions)
                            revision++
                            Toast.makeText(
                                this@MainActivity,
                                "Successfully imported ${questions.size} questions!",
                                Toast.LENGTH_SHORT,
                            ).show()
                            screen = AppScreen.DASHBOARD
                        },
                    )

                    AppScreen.PRACTICE -> {
                        PracticeScreen(
                            type = practiceType,
                            questions = activeQuestions,
                            speechController = speechController,
                            speechReady = speechReady,
                            speechInitializationComplete = speechInitializationComplete,
                            speedDrill = practiceType == PracticeType.INTERVIEW &&
                                practiceInterviewMode == InterviewMode.SPEED_DRILL,
                            onCompleted = { questionId ->
                                store.markCompleted(practiceType, questionId)
                                revision++
                            },
                            onExit = { screen = AppScreen.DASHBOARD },
                        )
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        if (::speechController.isInitialized) speechController.shutdown()
        super.onDestroy()
    }

    private enum class AppScreen {
        DASHBOARD,
        IMPORT,
        PRACTICE,
    }
}
