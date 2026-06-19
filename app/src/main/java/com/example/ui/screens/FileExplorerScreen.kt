package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.viewmodel.ApkViewModel
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun FileExplorerScreen(
    viewModel: ApkViewModel,
    onNavigateToEditor: (File) -> Unit,
    onNavigateBack: () -> Unit
) {
    val project by viewModel.selectedProject.collectAsState()
    val currentPath by viewModel.currentPath.collectAsState()
    val fileList by viewModel.currentFileList.collectAsState()

    var showCreateDialog by remember { mutableStateOf(false) }
    var createName by remember { mutableStateOf("") }
    var isCreateFolder by remember { mutableStateOf(false) }

    var selectedFileForAction by remember { mutableStateOf<File?>(null) }

    // Breadcrumbs calculations
    val rootDir = project?.workingDirPath ?: ""
    val relativePath = if (rootDir.isNotEmpty() && currentPath.startsWith(rootDir)) {
        val rel = currentPath.substring(rootDir.length)
        if (rel.isEmpty()) "workspace" else "workspace$rel"
    } else {
        "workspace"
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(project?.name ?: "Проводник", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground, fontSize = 16.sp)
                        Text(relativePath, color = MaterialTheme.colorScheme.primary, fontSize = 11.sp, maxLines = 1)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = {
                        val activeBack = viewModel.navigateBackFolder()
                        if (!activeBack) {
                            onNavigateBack()
                        }
                    }) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Назад", tint = MaterialTheme.colorScheme.onBackground)
                    }
                },
                actions = {
                    IconButton(onClick = { showCreateDialog = true }) {
                        Icon(Icons.Default.CreateNewFolder, contentDescription = "Создать элемент", tint = MaterialTheme.colorScheme.primary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
        ) {
            if (fileList.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            Icons.Default.FolderOpen,
                            contentDescription = null,
                            modifier = Modifier.size(48.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Папка пуста", color = MaterialTheme.colorScheme.onBackground, fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    items(fileList) { file ->
                        FileRow(
                            file = file,
                            onFolderClick = { viewModel.navigateToFolder(file) },
                            onFileClick = { onNavigateToEditor(file) },
                            onLongClick = { selectedFileForAction = file }
                        )
                        Divider(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    }
                }
            }

            // Create File/Folder Dialog
            if (showCreateDialog) {
                AlertDialog(
                    onDismissRequest = { showCreateDialog = false },
                    title = { Text("Создать элемент", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold) },
                    text = {
                        Column {
                            OutlinedTextField(
                                value = createName,
                                onValueChange = { createName = it },
                                label = { Text("Имя элемента") },
                                modifier = Modifier.fillMaxWidth().testTag("new_item_name_input"),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                                    focusedLabelColor = MaterialTheme.colorScheme.primary
                                )
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = isCreateFolder,
                                    onCheckedChange = { isCreateFolder = it }
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Создать как папку", color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    },
                    confirmButton = {
                        Button(
                            enabled = createName.trim().isNotEmpty(),
                            onClick = {
                                viewModel.createNewItem(createName.trim(), isCreateFolder)
                                createName = ""
                                isCreateFolder = false
                                showCreateDialog = false
                            }
                        ) {
                            Text("Создать")
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showCreateDialog = false }) {
                            Text("Отмена")
                        }
                    },
                    containerColor = MaterialTheme.colorScheme.surface
                )
            }

            // Delete verification dialog
            if (selectedFileForAction != null) {
                AlertDialog(
                    onDismissRequest = { selectedFileForAction = null },
                    title = { Text("Удалить элемент?", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold) },
                    text = {
                        Text(
                            "Вы уверены, что хотите окончательно удалить '${selectedFileForAction?.name}'? Данное действие необратимо.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    confirmButton = {
                        Button(
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                            onClick = {
                                selectedFileForAction?.let { viewModel.deleteWorkspaceFile(it) }
                                selectedFileForAction = null
                            }
                        ) {
                            Text("Удалить")
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { selectedFileForAction = null }) {
                            Text("Отмена")
                        }
                    },
                    containerColor = MaterialTheme.colorScheme.surface
                )
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun FileRow(
    file: File,
    onFolderClick: () -> Unit,
    onFileClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val isDir = file.isDirectory
    val icon = getFileIcon(file)
    val iconColor = if (isDir) Color(0xFFFBBF24) else getFileTypeColor(file)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = { if (isDir) onFolderClick() else onFileClick() },
                onLongClick = onLongClick
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color.Transparent),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconColor,
                modifier = Modifier.size(28.dp)
            )
        }

        Spacer(modifier = Modifier.width(16.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = file.name,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = if (isDir) FontWeight.SemiBold else FontWeight.Normal,
                fontSize = 14.sp,
                maxLines = 1
            )
            if (!isDir) {
                val sizeStr = if (file.length() > 1024 * 1024) {
                    String.format("%.2f MB", file.length() / (1024.0 * 1024.0))
                } else if (file.length() > 1024) {
                    String.format("%.1f KB", file.length() / 1024.0)
                } else {
                    "${file.length()} Bytes"
                }
                Text(
                    text = sizeStr,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp
                )
            }
        }

        Icon(
            imageVector = if (isDir) Icons.Default.ChevronRight else Icons.Default.EditNote,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
        )
    }
}

fun getFileIcon(file: File): ImageVector {
    if (file.isDirectory) return Icons.Default.Folder
    val name = file.name.lowercase()
    return when {
        name.endsWith(".smali") || name.endsWith(".java") -> Icons.Default.Code
        name.endsWith(".xml") || name.endsWith(".readable.xml") -> Icons.Default.Source
        name.endsWith(".png") || name.endsWith(".webp") || name.endsWith(".jpg") -> Icons.Default.Image
        name.endsWith(".json") || name.endsWith(".properties") || name.endsWith(".txt") -> Icons.Default.Description
        name.endsWith(".dex") -> Icons.Default.Memory
        name.endsWith(".arsc") -> Icons.Default.FactCheck
        else -> Icons.Default.InsertDriveFile
    }
}

fun getFileTypeColor(file: File): Color {
    val name = file.name.lowercase()
    return when {
         name.endsWith(".smali") -> Color(0xFF10B981) // Green
         name.endsWith(".xml") || name.endsWith(".readable.xml") -> Color(0xFF60A5FA) // Blue
         name.endsWith(".png") || name.endsWith(".webp") || name.endsWith(".jpg") -> Color(0xFFEC4899) // Pink
         name.endsWith(".dex") -> Color(0xFFA855F7) // Purple
         name.endsWith(".arsc") -> Color(0xFFF59E0B) // Amber
         else -> Color(0xFF94A3B8) // Slate Gray
    }
}
