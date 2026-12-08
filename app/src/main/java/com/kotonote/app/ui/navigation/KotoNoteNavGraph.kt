package com.kotonote.app.ui.navigation

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.kotonote.app.di.AppContainer
import com.kotonote.app.ui.detail.WordDetailScreen
import com.kotonote.app.ui.detail.WordDetailViewModel
import com.kotonote.app.ui.review.FlashcardReviewScreen
import com.kotonote.app.ui.review.FlashcardReviewViewModel
import com.kotonote.app.ui.settings.SettingsScreen
import com.kotonote.app.ui.settings.SettingsViewModel
import com.kotonote.app.ui.wordlist.WordListScreen
import com.kotonote.app.ui.wordlist.WordListViewModel

@Composable
fun KotoNoteNavGraph(appContainer: AppContainer) {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = Routes.WORD_LIST
    ) {
        composable(Routes.WORD_LIST) {
            val viewModel: WordListViewModel = viewModel(
                factory = WordListViewModel.factory(
                    wordRepository = appContainer.wordRepository,
                    settingsDataStore = appContainer.settingsDataStore,
                    audioPlayer = appContainer.audioPlayer
                )
            )
            WordListScreen(
                viewModel = viewModel,
                onWordClick = { wordId ->
                    navController.navigate(Routes.wordDetail(wordId))
                },
                onOpenFlashcards = {
                    navController.navigate(Routes.FLASHCARD_REVIEW)
                },
                onOpenSettings = {
                    navController.navigate(Routes.SETTINGS)
                }
            )
        }

        composable(
            route = Routes.WORD_DETAIL,
            arguments = listOf(
                navArgument("wordId") { type = NavType.LongType }
            )
        ) { backStackEntry ->
            val wordId = backStackEntry.arguments?.getLong("wordId") ?: 0L
            val viewModel: WordDetailViewModel = viewModel(
                key = "detail_$wordId",
                factory = WordDetailViewModel.factory(
                    wordId = wordId,
                    wordRepository = appContainer.wordRepository,
                    settingsDataStore = appContainer.settingsDataStore,
                    audioPlayer = appContainer.audioPlayer
                )
            )
            WordDetailScreen(
                viewModel = viewModel,
                onNavigateBack = { navController.popBackStack() },
                onNavigateToWord = { targetWordId ->
                    navController.navigate(Routes.wordDetail(targetWordId)) {
                        popUpTo(Routes.WORD_DETAIL) { inclusive = true }
                    }
                }
            )
        }

        composable(Routes.FLASHCARD_REVIEW) {
            val viewModel: FlashcardReviewViewModel = viewModel(
                factory = FlashcardReviewViewModel.factory(
                    wordRepository = appContainer.wordRepository,
                    settingsDataStore = appContainer.settingsDataStore,
                    audioPlayer = appContainer.audioPlayer
                )
            )
            FlashcardReviewScreen(
                viewModel = viewModel,
                onNavigateBack = {
                    appContainer.audioPlayer.stop()
                    navController.popBackStack()
                }
            )
        }

        composable(Routes.SETTINGS) {
            val viewModel: SettingsViewModel = viewModel(
                factory = SettingsViewModel.factory(
                    settingsDataStore = appContainer.settingsDataStore,
                    wordRepository = appContainer.wordRepository,
                    backupManager = appContainer.backupManager,
                    audioPlayer = appContainer.audioPlayer
                )
            )
            SettingsScreen(
                viewModel = viewModel,
                onNavigateBack = { navController.popBackStack() }
            )
        }
    }
}
