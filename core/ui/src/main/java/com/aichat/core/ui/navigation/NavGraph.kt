package com.aichat.core.ui.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument

@Composable
fun AiChatNavGraph(
    navController: NavHostController,
    chatsScreen: @Composable () -> Unit,
    chatScreen: @Composable (String) -> Unit,
    createChatScreen: @Composable () -> Unit,
    settingsScreen: @Composable () -> Unit
) {
    NavHost(
        navController = navController,
        startDestination = Screen.Chats.route
    ) {
        composable(Screen.Chats.route) {
            chatsScreen()
        }

        composable(
            route = Screen.Chat.route,
            arguments = listOf(navArgument("chatId") { type = NavType.StringType })
        ) { backStackEntry ->
            val chatId = backStackEntry.arguments?.getString("chatId") ?: return@composable
            chatScreen(chatId)
        }

        composable(Screen.CreateChat.route) {
            createChatScreen()
        }

        composable(Screen.Settings.route) {
            settingsScreen()
        }
    }
}