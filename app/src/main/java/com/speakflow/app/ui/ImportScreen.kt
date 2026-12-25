package com.speakflow.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.speakflow.app.data.PracticeType
import com.speakflow.app.data.parseImportedQuestions

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportScreen(
    type: PracticeType,
    onBack: () -> Unit,
    onImport: (List<String>) -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    val accent = if (type == PracticeType.LISTEN_REPEAT) BlueAccent else VioletAccent
    var countText by remember { mutableStateOf("10") }
    var pastedText by remember { mutableStateOf("") }
    var copied by remember { mutableStateOf(false) }
    val promptCount = countText.toIntOrNull()?.takeIf { it > 0 }
    val parsedQuestions = remember(pastedText) { parseImportedQuestions(pastedText) }
    val prompt = if (type == PracticeType.LISTEN_REPEAT) {
        "Create ${promptCount ?: "{N}"} realistic English sentences of varying lengths, from short everyday statements to more complex academic sentences. They must be suitable for a 12-second listen-and-repeat speaking task. Return strictly a raw JSON array of strings, for example [\"Sentence 1...\", \"Sentence 2...\"]. Do not number the sentences. Do not include markdown, explanations, or any text outside the JSON array."
    } else {
        "Create ${promptCount ?: "{N}"} realistic TOEFL/IELTS-style open-ended English interview questions covering diverse topics such as technology, education, work, society, and daily life. Each question must be suitable for a 45-second spoken response. Return strictly a raw JSON array of strings, for example [\"Question 1?\", \"Question 2?\"]. Do not number the questions. Do not include markdown, explanations, or any text outside the JSON array."
    }

    Scaffold(
        containerColor = Background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Import Questions", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                        Text(type.title, color = TextSecondary, fontSize = 12.sp)
                    }
                },
                navigationIcon = {
                    TextButton(onClick = onBack) {
                        Text("‹ Back", color = TextPrimary, fontSize = 15.sp)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Background,
                    titleContentColor = TextPrimary,
                ),
            )
        },
    ) { contentPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Background)
                .verticalScroll(rememberScrollState())
                .padding(contentPadding)
                .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            SectionHeading("1", "Generate an AI prompt", accent)
            Text(
                "Choose how many questions you want an AI assistant to create.",
                color = TextSecondary,
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 8.dp, bottom = 13.dp),
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(10, 20, 30, 50).forEach { count ->
                    FilterChip(
                        selected = countText == count.toString(),
                        onClick = {
                            countText = count.toString()
                            copied = false
                        },
                        label = { Text(count.toString()) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accent,
                            selectedLabelColor = TextPrimary,
                        ),
                    )
                }
            }
            OutlinedTextField(
                value = countText,
                onValueChange = { value ->
                    if (value.length <= 7 && value.all { it.isDigit() }) {
                        countText = value
                        copied = false
                    }
                },
                label = { Text("Custom question count") },
                supportingText = {
                    if (promptCount == null) Text("Enter a whole number greater than zero.")
                    else Text("Any positive whole number is supported.")
                },
                isError = promptCount == null,
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(top = 5.dp),
                shape = RoundedCornerShape(14.dp),
            )

            Text("PROMPT PREVIEW", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 15.dp, bottom = 7.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceCard, RoundedCornerShape(16.dp))
                    .padding(15.dp),
            ) {
                Text(prompt, color = TextPrimary, fontSize = 13.sp, lineHeight = 20.sp)
            }
            Button(
                onClick = {
                    clipboard.setText(AnnotatedString(prompt))
                    copied = true
                },
                enabled = promptCount != null,
                modifier = Modifier.fillMaxWidth().padding(top = 11.dp).height(48.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = accent),
            ) {
                Text(if (copied) "Copied to Clipboard!" else "Copy Prompt", fontWeight = FontWeight.SemiBold)
            }

            Spacer(Modifier.height(27.dp))
            SectionHeading("2", "Paste & import", accent)
            Text(
                "Paste a JSON array or one question per line. Numbered and bulleted lines are supported.",
                color = TextSecondary,
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 8.dp, bottom = 10.dp),
            )

            OutlinedTextField(
                value = pastedText,
                onValueChange = {
                    pastedText = it
                    copied = false
                },
                modifier = Modifier.fillMaxWidth().height(210.dp),
                placeholder = { Text("Paste your questions here…") },
                shape = RoundedCornerShape(16.dp),
                supportingText = {
                    Text(
                        if (parsedQuestions.isEmpty()) "No questions detected yet."
                        else "${parsedQuestions.size} question${if (parsedQuestions.size == 1) "" else "s"} detected",
                    )
                },
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = { pastedText = clipboard.getText()?.text.orEmpty() },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(13.dp),
                ) {
                    Text("Paste from Clipboard", fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = {
                        pastedText = ""
                        copied = false
                    },
                    shape = RoundedCornerShape(13.dp),
                ) {
                    Text("Clear", fontSize = 12.sp)
                }
            }
            Button(
                onClick = { onImport(parsedQuestions) },
                enabled = parsedQuestions.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().padding(top = 15.dp, bottom = 16.dp).height(50.dp),
                shape = RoundedCornerShape(15.dp),
                colors = ButtonDefaults.buttonColors(containerColor = accent),
            ) {
                Text("Add to Question Pool", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun SectionHeading(number: String, title: String, accent: androidx.compose.ui.graphics.Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            number,
            modifier = Modifier
                .background(accent.copy(alpha = 0.18f), RoundedCornerShape(8.dp))
                .padding(horizontal = 9.dp, vertical = 5.dp),
            color = accent,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(title, modifier = Modifier.padding(start = 10.dp), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
    }
}
