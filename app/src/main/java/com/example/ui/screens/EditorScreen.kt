package com.example.ui.screens

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.viewmodel.ApkViewModel
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    viewModel: ApkViewModel,
    file: File,
    onNavigateBack: () -> Unit
) {
    val currentFileContent by viewModel.openedFileContent.collectAsState()
    val openedFilePath by viewModel.openedFilePath.collectAsState()
    val aiResponse by viewModel.aiResponse.collectAsState()
    val aiLoading by viewModel.aiLoading.collectAsState()

    var textState by remember { mutableStateOf("") }
    var showAiSlider by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    var selectedTab by remember { mutableStateOf(0) } // 0: Audit, 1: AI Edit
    var aiInstruction by remember { mutableStateOf("") }
    val aiEditLoading by viewModel.aiEditLoading.collectAsState()
    val aiEditError by viewModel.aiEditError.collectAsState()

    // Load file on enter
    LaunchedEffect(file) {
        viewModel.openFileForEditing(file)
    }

    // Sync state once loaded from IO
    LaunchedEffect(currentFileContent, openedFilePath) {
        if (openedFilePath == file.absolutePath) {
            textState = currentFileContent
        }
    }

    val darkTheme = androidx.compose.foundation.isSystemInDarkTheme()
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(file.name, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground, fontSize = 15.sp)
                        Text("Режим ручного редактирования", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Назад", tint = MaterialTheme.colorScheme.onBackground)
                    }
                },
                actions = {
                    IconButton(
                        onClick = { viewModel.saveFileContent(textState) },
                        modifier = Modifier.testTag("save_file_button")
                    ) {
                        Icon(Icons.Default.Save, contentDescription = "Сохранить", tint = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(onClick = { showAiSlider = !showAiSlider }) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = "Аудитор ИИ",
                            tint = MaterialTheme.colorScheme.secondary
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
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
        ) {
            // Main Text Editor Area with simulated syntax card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (darkTheme) Color(0xFF070B12) else Color(0xFFF3EDF7))
            ) {
                OutlinedTextField(
                    value = textState,
                    onValueChange = { textState = it },
                    textStyle = LocalTextStyle.current.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        color = if (darkTheme) Color(0xFFF1F5F9) else Color(0xFF1D1B20),
                        lineHeight = 16.sp
                    ),
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("code_text_editor"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent,
                        disabledBorderColor = Color.Transparent
                    )
                )
            }

            // Quick Operations Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = {
                        focusManager.clearFocus()
                        viewModel.askAiToAuditFile(file.name, textState, "EXPLAIN")
                        showAiSlider = true
                    },
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.weight(1f).padding(end = 4.dp)
                ) {
                    Icon(Icons.Default.Help, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Что делает код?", fontSize = 11.sp, maxLines = 1)
                }

                Button(
                    onClick = {
                        focusManager.clearFocus()
                        viewModel.askAiToAuditFile(file.name, textState, "SEC_AUDIT")
                        showAiSlider = true
                    },
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.weight(1f).padding(start = 4.dp).testTag("ai_audit_button")
                ) {
                    Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("ИИ Экспресс-Аудит", fontSize = 11.sp, maxLines = 1)
                }
            }

            // Expandable bottom sliding interactive AI analysis assistant
            AnimatedVisibility(
                visible = showAiSlider,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
            ) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(380.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (selectedTab == 0) "ИИ-Ассистент: Аналитика" else "ИИ-Ассистент: Авторедактор",
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 15.sp
                                )
                            }
                            IconButton(onClick = { showAiSlider = false }) {
                                Icon(Icons.Default.Close, contentDescription = "Закрыть", tint = MaterialTheme.colorScheme.onSurface)
                            }
                        }

                        // Tab selectors: Audit vs AI Editor
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { selectedTab = 0 },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (selectedTab == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = if (selectedTab == 0) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(vertical = 4.dp, horizontal = 8.dp)
                            ) {
                                Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Объяснение & Аудит", fontSize = 11.sp, maxLines = 1)
                            }

                            Button(
                                onClick = { selectedTab = 1 },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (selectedTab == 1) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = if (selectedTab == 1) MaterialTheme.colorScheme.onSecondary else MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(vertical = 4.dp, horizontal = 8.dp)
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("ИИ Редактор (Правка)", fontSize = 11.sp, maxLines = 1)
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.Black.copy(alpha = 0.5f))
                                .padding(12.dp)
                        ) {
                            if (selectedTab == 0) {
                                if (aiLoading) {
                                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            CircularProgressIndicator(color = MaterialTheme.colorScheme.secondary)
                                            Spacer(modifier = Modifier.height(12.dp))
                                            Text("ИИ проводит проверку...", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                                        }
                                    }
                                } else {
                                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                                        item {
                                            Text(
                                                text = aiResponse.ifEmpty { "Выберите проверку 'Что делает код?' или 'ИИ Экспресс-Аудит' выше, чтобы проанализировать этот код на безопасность." },
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = if (aiResponse.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else Color.LightGray,
                                                lineHeight = 20.sp
                                            )
                                        }
                                    }
                                }
                            } else {
                                if (aiEditLoading) {
                                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                                            Spacer(modifier = Modifier.height(12.dp))
                                            Text("ИИ переписывает код...", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                                        }
                                    }
                                } else {
                                    Column(modifier = Modifier.fillMaxSize()) {
                                        Text(
                                            text = "Какое изменение внести в код?",
                                            color = MaterialTheme.colorScheme.secondary,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 11.sp
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))

                                        OutlinedTextField(
                                            value = aiInstruction,
                                            onValueChange = { aiInstruction = it },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .weight(1f),
                                            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 12.sp, color = Color.White),
                                            placeholder = {
                                                Text(
                                                    "Например: 'Переведи тексты на русский', 'Измени проверку if (v1 == 0) на v1 == 1', 'Добавь комментарии к коду'",
                                                    fontSize = 11.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                                )
                                            },
                                            colors = OutlinedTextFieldDefaults.colors(
                                                focusedBorderColor = MaterialTheme.colorScheme.secondary,
                                                unfocusedBorderColor = MaterialTheme.colorScheme.surfaceVariant
                                            )
                                        )

                                        if (aiEditError != null) {
                                            Text(
                                                text = aiEditError ?: "",
                                                color = MaterialTheme.colorScheme.error,
                                                fontSize = 11.sp,
                                                modifier = Modifier.padding(top = 4.dp)
                                            )
                                        }

                                        Spacer(modifier = Modifier.height(8.dp))

                                        Button(
                                            onClick = {
                                                if (aiInstruction.isNotBlank()) {
                                                    focusManager.clearFocus()
                                                    viewModel.editCodeWithAi(file.name, textState, aiInstruction) { modifiedCode ->
                                                        if (modifiedCode.isNotBlank()) {
                                                            textState = modifiedCode
                                                        }
                                                        aiInstruction = ""
                                                    }
                                                }
                                            },
                                            enabled = aiInstruction.isNotBlank(),
                                            modifier = Modifier.fillMaxWidth().testTag("ai_apply_changes_button"),
                                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(vertical = 8.dp)
                                        ) {
                                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("Применить ИИ-правки", fontSize = 12.sp, fontWeight = FontWeight.Bold)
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
}
