package com.example

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.ui.screens.*
import com.example.ui.theme.MyApplicationTheme
import com.example.viewmodel.ApkViewModel
import java.io.File

class MainActivity : ComponentActivity() {

    private val viewModel: ApkViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            MyApplicationTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val navController = rememberNavController()

                    NavHost(
                        navController = navController,
                        startDestination = "dashboard"
                    ) {
                        // 1. Dashboard (Main screen with imports and list)
                        composable("dashboard") {
                            DashboardScreen(
                                viewModel = viewModel,
                                onProjectSelected = { project ->
                                    viewModel.selectProject(project)
                                    navController.navigate("project_detail")
                                },
                                onNavigateToKeys = {
                                    navController.navigate("keys")
                                }
                            )
                        }

                        // 2. Project Workspace actions detail screen
                        composable("project_detail") {
                            ProjectDetailScreen(
                                viewModel = viewModel,
                                onNavigateToExplorer = {
                                    navController.navigate("explorer")
                                },
                                onNavigateToManifest = { readableManifest ->
                                    navController.navigate("editor/${Uri.encode(readableManifest.absolutePath)}")
                                },
                                onNavigateBack = {
                                    navController.popBackStack()
                                }
                            )
                        }

                        // 3. Project File Explorer tree view
                        composable("explorer") {
                            FileExplorerScreen(
                                viewModel = viewModel,
                                onNavigateToEditor = { editableFile ->
                                    navController.navigate("editor/${Uri.encode(editableFile.absolutePath)}")
                                },
                                onNavigateBack = {
                                    navController.popBackStack()
                                }
                            )
                        }

                        // 4. Advanced Code Editor and AI Auditor
                        composable("editor/{filePath}") { backStackEntry ->
                            val encodedPath = backStackEntry.arguments?.getString("filePath") ?: ""
                            val decodedPath = Uri.decode(encodedPath)
                            val fileToEdit = File(decodedPath)

                            EditorScreen(
                                viewModel = viewModel,
                                file = fileToEdit,
                                onNavigateBack = {
                                    navController.popBackStack()
                                }
                            )
                        }

                        // 5. Keystore Credentials Registry Manager
                        composable("keys") {
                            KeystoreManagerScreen(
                                viewModel = viewModel,
                                onNavigateBack = {
                                    navController.popBackStack()
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
