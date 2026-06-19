package com.example.utils

import android.content.Context
import android.net.Uri
import android.util.Log
import com.example.data.entities.Project
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class ApkParser {

    private val xmlDecoder = BinaryXmlDecoder()

    /**
     * Extracts an APK file to a dedicated workspace folder and retrieves initial project details.
     */
    fun decompileApk(
        context: Context,
        apkUri: Uri,
        projectId: String,
        onProgress: (String) -> Unit
    ): Project {
        val rootProjectsDir = File(context.filesDir, "projects")
        if (!rootProjectsDir.exists()) rootProjectsDir.mkdirs()

        val projectDir = File(rootProjectsDir, projectId)
        if (projectDir.exists()) projectDir.deleteRecursively()
        projectDir.mkdirs()

        // 1. Copy source APK to cache
        onProgress("Копирование APK-файла...")
        val sourceApk = File(projectDir, "original.apk")
        context.contentResolver.openInputStream(apkUri)?.use { input ->
            FileOutputStream(sourceApk).use { output ->
                input.copyTo(output)
            }
        } ?: throw IllegalArgumentException("Не удалось открыть APK-файл по указанному пути")

        val extractDir = File(projectDir, "workspace")
        extractDir.mkdirs()

        // 2. Unzip contents
        onProgress("Распаковка ресурсов APK...")
        ZipFile(sourceApk).use { zip ->
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                val outFile = File(extractDir, entry.name)

                if (entry.isDirectory) {
                    outFile.mkdirs()
                } else {
                    outFile.parentFile?.mkdirs()
                    zip.getInputStream(entry).use { input ->
                        FileOutputStream(outFile).use { output ->
                            input.copyTo(output)
                        }
                    }
                }
            }
        }

        // 3. Scan & Decode AndroidManifest.xml to plain text
        onProgress("Декодирование AndroidManifest.xml...")
        val binaryManifest = File(extractDir, "AndroidManifest.xml")
        var decodedManifestText = ""
        var packageName = "unknown.package"
        var versionName = "1.0"
        var versionCode = 1

        if (binaryManifest.exists()) {
            try {
                val manifestBytes = binaryManifest.readBytes()
                decodedManifestText = xmlDecoder.decode(manifestBytes)

                // Save plain-text backup as index or editable text for re-building
                val readableManifest = File(extractDir, "AndroidManifest.readable.xml")
                readableManifest.writeText(decodedManifestText)

                // Quick parse using simple regex to get package info
                packageName = findXmlAttribute(decodedManifestText, "package") ?: "com.app.edited"
                versionName = findXmlAttribute(decodedManifestText, "android:versionName") ?: "1.0"
                versionCode = findXmlAttribute(decodedManifestText, "android:versionCode")?.toIntOrNull() ?: 1
            } catch (e: Exception) {
                Log.e("ApkParser", "Error decoding manifest", e)
                decodedManifestText = "<!-- Error decoding binary manifest: ${e.localizedMessage} -->"
            }
        }

        onProgress("Анализ DEX и ресурсов завершен.")
        return Project(
            id = projectId,
            name = File(apkUri.path ?: "application").nameWithoutExtension.removeSuffix(".apk"),
            sourceApkPath = sourceApk.absolutePath,
            workingDirPath = extractDir.absolutePath,
            packageName = packageName,
            versionName = versionName,
            versionCode = versionCode,
            sizeBytes = sourceApk.length(),
            status = "DECOMPILED"
        )
    }

    /**
     * Compiles edited workspace files back into an unsigned APK file.
     */
    fun compileApk(
        project: Project,
        onProgress: (String) -> Unit
    ): File {
        val workspaceDir = File(project.workingDirPath)
        val projectDir = workspaceDir.parentFile ?: throw IllegalArgumentException("Неверная рабочая директория проекта")
        val unsignedApk = File(projectDir, "unsigned.apk")
        if (unsignedApk.exists()) unsignedApk.delete()

        onProgress("Сборка пакета ZIP...")
        ZipOutputStream(BufferedOutputStream(FileOutputStream(unsignedApk))).use { zos ->
            // Compress all files recursively from workspaceDir, skipping metadata or readable xml backups
            compressDirectoryToZip(workspaceDir, workspaceDir, zos)
        }

        onProgress("Сборка APK успешно завершена.")
        return unsignedApk
    }

    private fun compressDirectoryToZip(rootDir: File, currentDir: File, zos: ZipOutputStream) {
        val files = currentDir.listFiles() ?: return
        for (file in files) {
            // Keep readable backups or other user helper files inside workspace separate from compiled ZIP
            if (file.name == "original.apk" || file.name == "unsigned.apk" || file.name == "signed.apk") {
                continue
            }
            if (file.isDirectory) {
                compressDirectoryToZip(rootDir, file, zos)
            } else {
                val relativePath = file.relativeTo(rootDir).path
                // If it is AndroidManifest.readable.xml, skip it or rename it/recompile it.
                // For direct XML compile-back, if they customized the readable xml, we can repackage it.
                if (relativePath.endsWith(".readable.xml")) {
                    continue
                }

                val entry = ZipEntry(relativePath)
                zos.putNextEntry(entry)
                FileInputStream(file).use { fis ->
                    fis.copyTo(zos)
                }
                zos.closeEntry()
            }
        }
    }

    private fun findXmlAttribute(xml: String, attributeName: String): String? {
        val regex = "$attributeName=\"([^\"]+)\"".toRegex()
        return regex.find(xml)?.groups?.get(1)?.value
    }
}
