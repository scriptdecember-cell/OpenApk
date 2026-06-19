package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.entities.Project
import com.example.viewmodel.ApkViewModel
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectDetailScreen(
    viewModel: ApkViewModel,
    onNavigateToExplorer: () -> Unit,
    onNavigateToManifest: (File) -> Unit,
    onNavigateBack: () -> Unit
) {
    val project by viewModel.selectedProject.collectAsState()
    val isAnalyzing by viewModel.isAnalyzing.collectAsState()
    val logs by viewModel.logs.collectAsState()
    val keystores by viewModel.keystores.collectAsState()

    var showSignDialog by remember { mutableStateOf(false) }
    var selectedKeystoreId by remember { mutableStateOf("") }

    // Auto-select first keystore if available
    LaunchedEffect(keystores) {
        if (keystores.isNotEmpty() && selectedKeystoreId.isEmpty()) {
            selectedKeystoreId = keystores.first().id
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(project?.name ?: "Детали проекта", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Назад", tint = MaterialTheme.colorScheme.onBackground)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        val currentProject = project
        if (currentProject == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
                contentAlignment = Alignment.Center
            ) {
                Text("Проект не выбран.", color = MaterialTheme.colorScheme.onBackground)
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(innerPadding)
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    contentPadding = PaddingValues(bottom = 32.dp)
                ) {
                    // Application Quick specs Module
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(20.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(54.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Default.Android,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(36.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(16.dp))
                                    Column {
                                        Text(currentProject.name, color = MaterialTheme.colorScheme.onSurface, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                                        Text(currentProject.packageName, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                                    }
                                }

                                Divider(modifier = Modifier.padding(vertical = 16.dp), color = MaterialTheme.colorScheme.surfaceVariant)

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    InfoColumn(title = "Версия", value = currentProject.versionName)
                                    InfoColumn(title = "Код сборки", value = currentProject.versionCode.toString())
                                    val formattedSize = String.format("%.2f MB", currentProject.sizeBytes / (1024.0 * 1024.0))
                                    InfoColumn(title = "Размер APK", value = formattedSize)
                                }
                            }
                        }
                    }

                    // Key Actions Cards Grid
                    item {
                        Text("Инструменты управления", color = MaterialTheme.colorScheme.onBackground, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }

                    item {
                        ActionPanelCard(
                            title = "Проводник (Workspace)",
                            description = "Просмотр папок, редактирование ресурсов, smali и исходных скриптов.",
                            icon = Icons.Default.FolderZip,
                            onClick = onNavigateToExplorer,
                            tag = "navigate_explorer_button"
                        )
                    }

                    item {
                        ActionPanelCard(
                            title = "Конфигурация (AndroidManifest.xml)",
                            description = "Редактирование манифеста, изменение прав, разрешений, служб и пакетов.",
                            icon = Icons.Default.SettingsSuggest,
                            onClick = {
                                val manifestFile = File(currentProject.workingDirPath, "AndroidManifest.readable.xml")
                                onNavigateToManifest(manifestFile)
                            },
                            tag = "navigate_manifest_button"
                        )
                    }

                    item {
                        ActionPanelCard(
                            title = "Сборка (Build APK)",
                            description = "Собрать модифицированную рабочую область обратно в упакованный unsigned.apk.",
                            icon = Icons.Default.BuildCircle,
                            onClick = {
                                viewModel.buildProjectApk(currentProject) { }
                            },
                            tag = "build_apk_button"
                        )
                    }

                    item {
                        ActionPanelCard(
                            title = "Подписать APK (Sign APK)",
                            description = "Подписать пересобранный пакет цифровой подписью v1 для установки на Android.",
                            icon = Icons.Default.DomainVerification,
                            onClick = { showSignDialog = true },
                            tag = "sign_apk_button"
                        )
                    }
                }

                // Signing Certificate Picker dialog
                if (showSignDialog) {
                    AlertDialog(
                        onDismissRequest = { showSignDialog = false },
                        title = { Text("Выберите ключ подписи", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold) },
                        text = {
                            Column {
                                Text(
                                    "Ваше пересобранное приложение будет подписано цифровым сертификатом.",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 13.sp
                                )
                                Spacer(modifier = Modifier.height(16.dp))

                                if (keystores.isEmpty()) {
                                    Text("Доступные ключи отсутствуют. Перейдите в Менеджер Ключей.", color = MaterialTheme.colorScheme.error)
                                } else {
                                    keystores.forEach { ks ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(
                                                    if (selectedKeystoreId == ks.id) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                                                    else Color.Transparent
                                                )
                                                .clickable { selectedKeystoreId = ks.id }
                                                .padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            RadioButton(
                                                selected = selectedKeystoreId == ks.id,
                                                onClick = { selectedKeystoreId = ks.id }
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Column {
                                                Text(ks.alias, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                                Text(ks.filePath, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(8.dp))
                                    }
                                }
                            }
                        },
                        confirmButton = {
                            Button(
                                enabled = selectedKeystoreId.isNotEmpty(),
                                onClick = {
                                    showSignDialog = false
                                    viewModel.signBuiltApk(currentProject, selectedKeystoreId)
                                }
                            ) {
                                Text("Начать подпись")
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showSignDialog = false }) {
                                Text("Отмена")
                            }
                        },
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                }

                // Full overlay console loader
                if (isAnalyzing) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.8f))
                            .clickable(enabled = false) {},
                        contentAlignment = Alignment.Center
                    ) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth(0.9f)
                                .padding(16.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.height(16.dp))
                                Text("Выполнение операции...", color = Color.White, fontWeight = FontWeight.Bold)
                                Spacer(modifier = Modifier.height(12.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(200.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color.Black)
                                        .padding(12.dp)
                                ) {
                                    LazyColumn {
                                        item {
                                            Text(
                                                text = logs,
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.secondary
                                            )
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

@Composable
fun InfoColumn(title: String, value: String) {
    Column {
        Text(title, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
        Spacer(modifier = Modifier.height(2.dp))
        Text(value, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun ActionPanelCard(
    title: String,
    description: String,
    icon: ImageVector,
    onClick: () -> Unit,
    tag: String
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag(tag),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(12.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(description, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, lineHeight = 15.sp)
            }
            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
