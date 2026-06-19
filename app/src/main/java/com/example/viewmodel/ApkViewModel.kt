package com.example.viewmodel

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppDatabase
import com.example.data.entities.CustomKeystore
import com.example.data.entities.Project
import com.example.utils.ApkParser
import com.example.utils.AppSigner
import com.example.utils.GeminiHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class ApkViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getDatabase(application)
    private val projectDao = db.projectDao()
    private val keystoreDao = db.keystoreDao()

    private val apkParser = ApkParser()
    private val appSigner = AppSigner()

    // Exposed States
    val projects: StateFlow<List<Project>> = projectDao.getAllProjects()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val keystores: StateFlow<List<CustomKeystore>> = keystoreDao.getAllKeystores()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _selectedProject = MutableStateFlow<Project?>(null)
    val selectedProject: StateFlow<Project?> = _selectedProject.asStateFlow()

    private val _currentPath = MutableStateFlow<String>("")
    val currentPath: StateFlow<String> = _currentPath.asStateFlow()

    private val _currentFileList = MutableStateFlow<List<File>>(emptyList())
    val currentFileList: StateFlow<List<File>> = _currentFileList.asStateFlow()

    private val _openedFileContent = MutableStateFlow<String>("")
    val openedFileContent: StateFlow<String> = _openedFileContent.asStateFlow()

    private val _openedFilePath = MutableStateFlow<String>("")
    val openedFilePath: StateFlow<String> = _openedFilePath.asStateFlow()

    private val _logs = MutableStateFlow<String>("")
    val logs: StateFlow<String> = _logs.asStateFlow()

    private val _isAnalyzing = MutableStateFlow(false)
    val isAnalyzing: StateFlow<Boolean> = _isAnalyzing.asStateFlow()

    private val _aiResponse = MutableStateFlow("")
    val aiResponse: StateFlow<String> = _aiResponse.asStateFlow()

    private val _aiLoading = MutableStateFlow(false)
    val aiLoading: StateFlow<Boolean> = _aiLoading.asStateFlow()

    init {
        // Build a default keystore on startup if nothing exists, so they can sign immediately!
        viewModelScope.launch {
            keystoreDao.getAllKeystores().first().ifEmpty {
                generateDefaultKeystore()
            }
        }
    }

    fun addLog(message: String) {
        _logs.update { it + "[$message]\n" }
    }

    fun clearLogs() {
        _logs.value = ""
    }

    /**
     * Import a raw APK using SAF, unzip it, parse AndroidManifest, create a new local Project environment
     */
    fun importAndDecompileApk(uri: Uri) {
        viewModelScope.launch {
            _isAnalyzing.value = true
            clearLogs()
            addLog("Инициализация проекта...")
            val projectId = UUID.randomUUID().toString().take(8)

            try {
                val project = withContext(Dispatchers.IO) {
                    apkParser.decompileApk(getApplication(), uri, projectId) { step ->
                        viewModelScope.launch { addLog(step) }
                    }
                }
                projectDao.insertProject(project)
                _selectedProject.value = project
                addLog("Проект '${project.name}' успешно импортирован!")
            } catch (e: Exception) {
                Log.e("ApkViewModel", "Decompile error", e)
                addLog("Ошибка импорта: ${e.localizedMessage}")
            } finally {
                _isAnalyzing.value = false
            }
        }
    }

    /**
     * Load folder structure inside the working directory of the project
     */
    fun selectProject(project: Project) {
        _selectedProject.value = project
        _currentPath.value = project.workingDirPath
        refreshFileList()
    }

    fun navigateToFolder(folder: File) {
        _currentPath.value = folder.absolutePath
        refreshFileList()
    }

    fun navigateBackFolder(): Boolean {
        val selected = _selectedProject.value ?: return false
        val currentFile = File(_currentPath.value)
        if (currentFile.absolutePath == selected.workingDirPath) {
            return false // Already at root
        }
        val parent = currentFile.parentFile
        if (parent != null && parent.absolutePath.startsWith(selected.workingDirPath)) {
            _currentPath.value = parent.absolutePath
            refreshFileList()
            return true
        }
        return false
    }

    fun refreshFileList() {
        val path = _currentPath.value
        if (path.isNotEmpty()) {
            val folder = File(path)
            if (folder.exists() && folder.isDirectory) {
                val files = folder.listFiles()?.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() })) ?: emptyList()
                _currentFileList.value = files
            }
        }
    }

    /**
     * Delete a file or folder from the workspace
     */
    fun deleteWorkspaceFile(file: File) {
        viewModelScope.launch(Dispatchers.IO) {
            if (file.exists()) {
                file.deleteRecursively()
                refreshFileList()
            }
        }
    }

    /**
     * Create a new file or directory in the current workspace directory
     */
    fun createNewItem(name: String, isFolder: Boolean) {
        val currentFolder = File(_currentPath.value)
        if (currentFolder.exists() && currentFolder.isDirectory) {
            val target = File(currentFolder, name)
            viewModelScope.launch(Dispatchers.IO) {
                if (isFolder) {
                    target.mkdirs()
                } else {
                    target.createNewFile()
                }
                refreshFileList()
            }
        }
    }

    /**
     * Open text file in editor
     */
    fun openFileForEditing(file: File) {
        _openedFilePath.value = file.absolutePath
        viewModelScope.launch(Dispatchers.IO) {
            _openedFileContent.value = if (file.exists()) file.readText(Charsets.UTF_8) else ""
        }
    }

    /**
     * Save text file editing changes
     */
    fun saveFileContent(content: String) {
        val path = _openedFilePath.value
        if (path.isNotEmpty()) {
            _openedFileContent.value = content
            viewModelScope.launch(Dispatchers.IO) {
                File(path).writeText(content, Charsets.UTF_8)
            }
        }
    }

    /**
     * Compile modified workspace back into unsigned APK package
     */
    fun buildProjectApk(project: Project, onComplete: (File?) -> Unit) {
        viewModelScope.launch {
            _isAnalyzing.value = true
            clearLogs()
            addLog("Запуск компиляции APK...")
            try {
                val unsignedApk = withContext(Dispatchers.IO) {
                    apkParser.compileApk(project) { step ->
                        viewModelScope.launch { addLog(step) }
                    }
                }
                projectDao.updateProject(project.copy(status = "REBUILT"))
                addLog("Сборка завершена. Файл unsigned.apk готов.")
                onComplete(unsignedApk)
            } catch (e: Exception) {
                addLog("Ошибка компиляции: ${e.localizedMessage}")
                onComplete(null)
            } finally {
                _isAnalyzing.value = false
            }
        }
    }

    /**
     * Sign the raw APK file using the selected Custom Keystore
     */
    fun signBuiltApk(project: Project, keystoreId: String) {
        viewModelScope.launch {
            _isAnalyzing.value = true
            clearLogs()
            addLog("Запуск процесса цифровой подписи...")
            try {
                val projectDir = File(project.workingDirPath).parentFile ?: throw IllegalArgumentException("Директория проекта недоступна")
                val unsignedApk = File(projectDir, "unsigned.apk")
                if (!unsignedApk.exists()) {
                    addLog("Рекомендуется сначала пересобрать (Build) APK!")
                    // Try to auto-compile
                    addLog("Пытаемся собрать APK автоматически перед подписью...")
                    apkParser.compileApk(project) { step -> viewModelScope.launch { addLog(step) } }
                }

                val signedApk = File(projectDir, "signed_aligned.apk")
                if (signedApk.exists()) signedApk.delete()

                val dbKeystores = keystores.value
                val selectedKeystore = dbKeystores.find { it.id == keystoreId } ?: dbKeystores.firstOrNull()
                
                if (selectedKeystore == null) {
                    addLog("Ошибка: Ключ для подписи не найден.")
                    return@launch
                }

                val keystoreFile = File(selectedKeystore.filePath)
                addLog("Используем ключ: ${selectedKeystore.alias}")
                
                withContext(Dispatchers.IO) {
                    // Sign using standard password "android" / "android" for on-device keys
                    val config = AppSigner.KeyConfig(
                        alias = selectedKeystore.alias,
                        storePass = "android".toCharArray(),
                        keyPass = "android".toCharArray()
                    )
                    appSigner.signApk(unsignedApk, signedApk, keystoreFile, config)
                }

                projectDao.updateProject(project.copy(status = "SIGNED"))
                addLog("Подпись успешно завершена!")
                addLog("Готовый файл сохранен в:")
                addLog(signedApk.absolutePath)
            } catch (e: Exception) {
                Log.e("ApkViewModel", "Signing error", e)
                addLog("Ошибка подписи: ${e.localizedMessage}")
            } finally {
                _isAnalyzing.value = false
            }
        }
    }

    /**
     * Generate custom standard developer key on disk and save registry reference to database
     */
    fun generateKeystore(alias: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val keyId = UUID.randomUUID().toString().take(6)
            val keysFolder = File(getApplication<Application>().filesDir, "keys")
            if (!keysFolder.exists()) keysFolder.mkdirs()

            val file = File(keysFolder, "$keyId.jks")
            val config = AppSigner.KeyConfig(
                alias = alias,
                storePass = "android".toCharArray(),
                keyPass = "android".toCharArray()
            )

            try {
                appSigner.createKeystore(file, config)
                val entity = CustomKeystore(
                    id = keyId,
                    alias = alias,
                    filePath = file.absolutePath
                )
                keystoreDao.insertKeystore(entity)
            } catch (e: Exception) {
                Log.e("ApkViewModel", "Keystore gen error", e)
            }
        }
    }

    private suspend fun generateDefaultKeystore() {
        withContext(Dispatchers.IO) {
            val keysFolder = File(getApplication<Application>().filesDir, "keys")
            if (!keysFolder.exists()) keysFolder.mkdirs()

            val defaultFile = File(keysFolder, "default_debug.jks")
            if (!defaultFile.exists()) {
                val config = AppSigner.KeyConfig(
                    alias = "androiddebugkey",
                    storePass = "android".toCharArray(),
                    keyPass = "android".toCharArray(),
                    cn = "Android Debug",
                    o = "Android"
                )
                try {
                    appSigner.createKeystore(defaultFile, config)
                    val keyReference = CustomKeystore(
                        id = "default",
                        alias = "androiddebugkey",
                        filePath = defaultFile.absolutePath
                    )
                    keystoreDao.insertKeystore(keyReference)
                } catch (e: Exception) {
                    Log.e("ApkViewModel", "Default key creation failed", e)
                }
            }
        }
    }

    /**
     * AI Assistant for smali explanation, layout analysis and security auditing
     */
    fun askAiToAuditFile(fileName: String, fileContent: String, taskType: String = "EXPLAIN") {
        viewModelScope.launch {
            _aiLoading.value = true
            _aiResponse.value = "ИИ анализирует файл..."

            val systemPrompt = "You are an elite expert Android reverse engineer and specialized Android security analyst. Provide a brief, compact and highly professional explanation or audit of the file provided by the user. Speak strictly in Russian."
            val userPrompt = when (taskType) {
                "EXPLAIN" -> "Объясни назначение и структуру этого файла ($fileName). Что он делает в контексте APK приложения?\n\nФрагмент содержимого:\n```\n$fileContent\n```"
                "SEC_AUDIT" -> "Проведи экспресс-аудит безопасности для этого файла ($fileName). Укажи на возможные уязвимости, вредоносные внедрения, или сомнительные права/вызовы.\n\nФрагмент содержимого:\n```\n$fileContent\n```"
                else -> "Проанализируй следующий фрагмент файла ($fileName):\n\n```\n$fileContent\n```"
            }

            try {
                val response = GeminiHelper.askGemini(userPrompt, systemPrompt)
                _aiResponse.value = response
            } catch (e: Exception) {
                _aiResponse.value = "Ошибка AI-ассистента: ${e.localizedMessage}"
            } finally {
                _aiLoading.value = false
            }
        }
    }

    private val _aiEditLoading = MutableStateFlow(false)
    val aiEditLoading: StateFlow<Boolean> = _aiEditLoading.asStateFlow()

    private val _aiEditError = MutableStateFlow<String?>(null)
    val aiEditError: StateFlow<String?> = _aiEditError.asStateFlow()

    /**
     * AI Assistant direct custom prompts
     */
    fun askAiCustomPrompt(prompt: String) {
        viewModelScope.launch {
            _aiLoading.value = true
            _aiResponse.value = "ИИ обрабатывает ваш вопрос..."
            try {
                val response = GeminiHelper.askGemini(prompt)
                _aiResponse.value = response
            } catch (e: Exception) {
                _aiResponse.value = "Ошибка: ${e.localizedMessage}"
            } finally {
                _aiLoading.value = false
            }
        }
    }

    /**
     * AI code generation/rewriting editor integration
     */
    fun editCodeWithAi(fileName: String, fileContent: String, instruction: String, onComplete: (String) -> Unit) {
        viewModelScope.launch {
            _aiEditLoading.value = true
            _aiEditError.value = null
            val systemPrompt = "You are an elite expert Android reverse engineer, system developer and programmer. Modify the following source code according to the instructions. You MUST respond with ONLY the complete modified source code. Do NOT wrap the code in markdown code blocks like ```smali, ```xml, or ```. Under no circumstances should you include any prefix, suffix, remarks, formatting, explanation, or conversational commentary. RETURN ONLY THE EXACT MODIFIED CONTENT."
            val userPrompt = "Instructions:\n$instruction\n\nOriginal Content of $fileName:\n$fileContent"

            try {
                var response = GeminiHelper.askGemini(userPrompt, systemPrompt)
                response = response.trim()
                // Safely clean any accidental markdown wrapper returned by Gemini
                if (response.startsWith("```")) {
                    val lines = response.lines()
                    if (lines.size >= 2) {
                        var middleLines = lines.drop(1)
                        if (lines.last() == "```") {
                            middleLines = middleLines.dropLast(1)
                        }
                        response = middleLines.joinToString("\n")
                    }
                }
                onComplete(response)
            } catch (e: Exception) {
                _aiEditError.value = "Ошибка авто-редактирования: ${e.localizedMessage}"
            } finally {
                _aiEditLoading.value = false
            }
        }
    }

    /**
     * Clears local cache and project directories to save space
     */
    fun deleteProject(project: Project) {
        viewModelScope.launch(Dispatchers.IO) {
            val projectDir = File(File(getApplication<Application>().filesDir, "projects"), project.id)
            if (projectDir.exists()) {
                projectDir.deleteRecursively()
            }
            projectDao.deleteProjectById(project.id)
            if (_selectedProject.value?.id == project.id) {
                _selectedProject.value = null
            }
        }
    }
}
