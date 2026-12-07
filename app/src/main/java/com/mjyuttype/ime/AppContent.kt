package com.mjyuttype.ime

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.mjyuttype.ime.app.about.AboutScreen
import com.mjyuttype.ime.app.cantonese.CantoneseScreen
import com.mjyuttype.ime.app.cantonese.ConfusionScreen
import com.mjyuttype.ime.app.cantonese.ExpressionsScreen
import com.mjyuttype.ime.app.home.DisplayLanguagesScreen
import com.mjyuttype.ime.app.home.HomeScreen
import com.mjyuttype.ime.app.home.InputMemoryScreen
import com.mjyuttype.ime.app.home.IntroductionsScreen
import com.mjyuttype.ime.app.home.TextToSpeechScreen
import com.mjyuttype.ime.app.romanization.JyutpingFinalsScreen
import com.mjyuttype.ime.app.romanization.JyutpingInitialsScreen
import com.mjyuttype.ime.app.romanization.JyutpingScreen
import com.mjyuttype.ime.app.romanization.JyutpingTonesScreen

@Composable
fun AppContent(navController: NavHostController) {
        NavHost(
                navController = navController,
                startDestination = Screen.Home.route
        ) {
                composable(route = Screen.Home.route) {
                        HomeScreen(navController = navController)
                }
                composable(route = Screen.Jyutping.route) {
                        JyutpingScreen(navController = navController)
                }
                composable(route = Screen.Cantonese.route) {
                        CantoneseScreen(navController = navController)
                }
                composable(route = Screen.About.route) {
                        AboutScreen()
                }
                composable(route = Screen.InputMemory.route) {
                        InputMemoryScreen()
                }
                composable(route = Screen.TextToSpeech.route) {
                        TextToSpeechScreen()
                }
                composable(route = Screen.Introductions.route) {
                        IntroductionsScreen()
                }
                composable(route = Screen.DisplayLanguages.route) {
                        DisplayLanguagesScreen()
                }
                composable(route = Screen.JyutpingInitials.route) {
                        JyutpingInitialsScreen()
                }
                composable(route = Screen.JyutpingFinals.route) {
                        JyutpingFinalsScreen()
                }
                composable(route = Screen.JyutpingTones.route) {
                        JyutpingTonesScreen()
                }
                composable(route = Screen.Expressions.route) {
                        ExpressionsScreen()
                }
                composable(route = Screen.Confusion.route) {
                        ConfusionScreen(navController = navController)
                }
        }
}
