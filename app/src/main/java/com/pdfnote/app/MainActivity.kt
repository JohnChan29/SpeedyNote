package com.pdfnote.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.pdfnote.ui.home.HomeScreen
import com.pdfnote.ui.home.HomeViewModel
import com.pdfnote.ui.theme.PDFNoteTheme
import com.pdfnote.ui.viewer.PdfViewerScreen
import com.pdfnote.ui.viewer.PdfViewerViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PDFNoteTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    PDFNoteApp(intent)
                }
            }
        }
    }
}

@Composable
fun PDFNoteApp(initialIntent: Intent? = null) {
    val navController = rememberNavController()
    val startDestination = if (initialIntent?.data != null || initialIntent?.hasExtra(Intent.EXTRA_STREAM) == true) {
        "viewer/from_intent"
    } else {
        "home"
    }

    NavHost(
        navController = navController, startDestination = startDestination,
        enterTransition = { slideIntoContainer(AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(250)) + fadeIn(animationSpec = tween(250)) },
        exitTransition = { slideOutOfContainer(AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(250)) + fadeOut(animationSpec = tween(250)) },
        popEnterTransition = { slideIntoContainer(AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(250)) + fadeIn(animationSpec = tween(250)) },
        popExitTransition = { slideOutOfContainer(AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(250)) + fadeOut(animationSpec = tween(250)) }
    ) {
        composable("home") {
            val homeViewModel: HomeViewModel = viewModel()
            HomeScreen(
                viewModel = homeViewModel,
                onNotebookClick = { notebookId -> navController.navigate("viewer/$notebookId") },
                onImportClick = { }
            )
        }

        composable(
            route = "viewer/{notebookId}",
            arguments = listOf(navArgument("notebookId") { type = NavType.StringType })
        ) {
            val viewerViewModel: PdfViewerViewModel = viewModel()
            PdfViewerScreen(viewModel = viewerViewModel, onBack = { navController.popBackStack() })
        }

        composable("viewer/from_intent") {
            val viewerViewModel: PdfViewerViewModel = viewModel()
            PdfViewerScreen(viewModel = viewerViewModel, onBack = { navController.popBackStack() })
        }
    }
}
