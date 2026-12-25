package com.speakflow.app.data

import android.content.Context
import android.util.Log
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.util.UUID

enum class PracticeType(
    val key: String,
    val title: String,
    val durationSeconds: Int,
) {
    LISTEN_REPEAT("listen_repeat", "Listen & Repeat", 12),
    INTERVIEW("interview", "Take an Interview", 45),
}

enum class InterviewMode {
    STANDARD,
    SPEED_DRILL,
}

data class PracticeQuestion(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val isCompleted: Boolean = false,
)

class QuestionStore(context: Context) {
    private val preferences = context.getSharedPreferences("speakflow_data", Context.MODE_PRIVATE)

    fun getQuestions(type: PracticeType): List<PracticeQuestion> {
        val key = questionKey(type)
        if (!preferences.contains(key)) {
            val initialQuestions = defaultQuestions(type)
            saveQuestions(type, initialQuestions)
            return initialQuestions
        }

        return try {
            val json = JSONArray(preferences.getString(key, "[]") ?: "[]")
            List(json.length()) { index ->
                val item = json.getJSONObject(index)
                PracticeQuestion(
                    id = item.optString("id").ifBlank { UUID.randomUUID().toString() },
                    text = item.optString("text"),
                    isCompleted = item.optBoolean("isCompleted", false),
                )
            }.filter { it.text.isNotBlank() }
        } catch (exception: JSONException) {
            Log.e(TAG, "Could not read saved questions for ${type.key}", exception)
            emptyList()
        }
    }

    fun addQuestions(type: PracticeType, texts: List<String>) {
        val current = getQuestions(type).toMutableList()
        current += texts.map { PracticeQuestion(text = it.trim()) }.filter { it.text.isNotEmpty() }
        saveQuestions(type, current)
    }

    fun markCompleted(type: PracticeType, questionId: String) {
        val updated = getQuestions(type).map { question ->
            if (question.id == questionId) question.copy(isCompleted = true) else question
        }
        saveQuestions(type, updated)
    }

    fun resetProgress(type: PracticeType) {
        saveQuestions(type, getQuestions(type).map { it.copy(isCompleted = false) })
    }

    fun clearQuestions(type: PracticeType) {
        saveQuestions(type, emptyList())
    }

    fun shouldPracticeUncompletedOnly(type: PracticeType): Boolean {
        val key = uncompletedKey(type)
        if (preferences.contains(key)) return preferences.getBoolean(key, false)
        return getQuestions(type).any { !it.isCompleted }
    }

    fun setPracticeUncompletedOnly(type: PracticeType, enabled: Boolean) {
        preferences.edit().putBoolean(uncompletedKey(type), enabled).apply()
    }

    fun getSpeechRate(): Float = preferences.getFloat(SPEECH_RATE_KEY, 1.0f)

    fun setSpeechRate(rate: Float) {
        preferences.edit().putFloat(SPEECH_RATE_KEY, rate).apply()
    }

    fun getInterviewMode(): InterviewMode =
        if (preferences.getString(INTERVIEW_MODE_KEY, InterviewMode.STANDARD.name) == InterviewMode.SPEED_DRILL.name) {
            InterviewMode.SPEED_DRILL
        } else {
            InterviewMode.STANDARD
        }

    fun setInterviewMode(mode: InterviewMode) {
        preferences.edit().putString(INTERVIEW_MODE_KEY, mode.name).apply()
    }

    private fun saveQuestions(type: PracticeType, questions: List<PracticeQuestion>) {
        val json = JSONArray()
        questions.forEach { question ->
            json.put(
                JSONObject()
                    .put("id", question.id)
                    .put("text", question.text)
                    .put("isCompleted", question.isCompleted),
            )
        }
        preferences.edit().putString(questionKey(type), json.toString()).apply()
    }

    private fun questionKey(type: PracticeType) = "questions_${type.key}"
    private fun uncompletedKey(type: PracticeType) = "uncompleted_only_${type.key}"

    private fun defaultQuestions(type: PracticeType): List<PracticeQuestion> {
        val texts = when (type) {
            PracticeType.LISTEN_REPEAT -> listOf(
                "A clear plan can make a difficult day feel much more manageable.",
                "The community garden gives neighbors a welcoming place to learn and work together.",
                "Although the first experiment produced unexpected results, the research team carefully repeated it.",
                "Taking a short walk between study sessions can help you return with better focus.",
                "The university library will extend its evening hours during the final examination period.",
                "Many people find that keeping a simple journal helps them reflect on their daily experiences.",
                "The report compares several approaches to reducing energy use in large public buildings.",
                "Please remember to bring your identification card when you visit the student services office.",
                "Advances in public transportation can improve access to jobs while reducing traffic congestion.",
                "By combining careful observation with reliable evidence, scientists can develop stronger explanations.",
            )
            PracticeType.INTERVIEW -> listOf(
                "What is one skill you would like to learn, and how would it improve your daily life?",
                "Do you think students should complete internships before they graduate? Why or why not?",
                "How has technology changed the way people communicate with their friends and family?",
                "Describe a place in your community that you would recommend to a visitor.",
                "What qualities make someone an effective leader in a group project?",
                "Would you rather work from home or in an office? Explain your preference.",
                "How can schools encourage students to become more environmentally responsible?",
                "Describe a challenge you overcame and what you learned from the experience.",
                "Do you think people should spend more time reading books? Why?",
                "What is one change that could make public transportation more convenient?",
            )
        }
        return texts.map { PracticeQuestion(text = it) }
    }

    private companion object {
        const val TAG = "SpeakFlow"
        const val SPEECH_RATE_KEY = "speech_rate"
        const val INTERVIEW_MODE_KEY = "interview_mode"
    }
}

fun parseImportedQuestions(input: String): List<String> {
    val cleaned = input.trim()
        .replace(Regex("^```(?:json)?\\s*", RegexOption.IGNORE_CASE), "")
        .replace(Regex("\\s*```$"), "")
        .trim()

    if (cleaned.isEmpty()) return emptyList()

    try {
        val array = JSONArray(cleaned)
        return List(array.length()) { index ->
            val value = array.get(index)
            require(value is String) { "Question arrays must contain only strings." }
            value.trim()
        }.filter { it.isNotEmpty() }
    } catch (_: JSONException) {
        // Plain text imports are intentionally supported when JSON parsing fails.
    } catch (_: IllegalArgumentException) {
        // Continue with the line-based parser for malformed or mixed input.
    }

    val leadingMarker = Regex("^\\s*(?:\\d+\\s*[.)]|[-*•])\\s*")
    return cleaned.lineSequence()
        .map { leadingMarker.replace(it, "").trim() }
        .filter { it.isNotEmpty() }
        .toList()
}
