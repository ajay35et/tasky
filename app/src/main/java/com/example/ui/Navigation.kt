package com.example.ui

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ui.screens.*
import com.example.ui.theme.rememberAnimationsEnabled

@Composable
fun TaskFlowNavHost(
    viewModel: TaskViewModel,
    onSplashFinished: () -> Unit = {}
) {
    val navController = rememberNavController()
    val animationsEnabled = rememberAnimationsEnabled()
    val enterDuration = if (animationsEnabled) 180 else 0
    val exitDuration = if (animationsEnabled) 140 else 0

    NavHost(
        navController = navController,
        startDestination = "splash",
        enterTransition = { fadeIn(animationSpec = tween(enterDuration)) },
        exitTransition = { fadeOut(animationSpec = tween(exitDuration)) },
        popEnterTransition = { fadeIn(animationSpec = tween(enterDuration)) },
        popExitTransition = { fadeOut(animationSpec = tween(exitDuration)) }
    ) {
        composable("splash") {
            SplashScreen(
                viewModel = viewModel,
                onNavigateToDashboard = {
                    onSplashFinished()
                    navController.navigate("dashboard") {
                        popUpTo("splash") { inclusive = true }
                    }
                }
            )
        }

        composable("dashboard") {
            DashboardScreen(
                viewModel = viewModel,
                onNavigateToTasks = { navController.navigate("tasks") { launchSingleTop = true } },
                onNavigateToCalendar = { navController.navigate("calendar") { launchSingleTop = true } },
                onNavigateToSettings = { navController.navigate("settings") { launchSingleTop = true } },
                onNavigateToCreateTask = { navController.navigate("add_edit_task") },
                onNavigateToTaskDetails = { id -> navController.navigate("task_details/$id") },
                onNavigateToEditTask = { id -> navController.navigate("add_edit_task?taskId=$id") }
            )
        }

        composable("calendar") {
            CalendarScreen(
                viewModel = viewModel,
                onNavigateToHome = { navController.navigate("dashboard") { popUpTo("dashboard") { inclusive = false }; launchSingleTop = true } },
                onNavigateToTasks = { navController.navigate("tasks") { launchSingleTop = true } },
                onNavigateToSettings = { navController.navigate("settings") { launchSingleTop = true } },
                onNavigateToCreateTask = { navController.navigate("add_edit_task") },
                onNavigateToCreateTaskWithDate = { dateMillis ->
                    navController.navigate("add_edit_task?initialDate=$dateMillis")
                },
                onNavigateToTaskDetails = { id -> navController.navigate("task_details/$id") }
            )
        }

        composable("tasks") {
            TasksScreen(
                viewModel = viewModel,
                onNavigateToHome = { navController.navigate("dashboard") { popUpTo("dashboard") { inclusive = false }; launchSingleTop = true } },
                onNavigateToCalendar = { navController.navigate("calendar") { launchSingleTop = true } },
                onNavigateToSettings = { navController.navigate("settings") { launchSingleTop = true } },
                onNavigateToCreateTask = { navController.navigate("add_edit_task") },
                onNavigateToTaskDetails = { id -> navController.navigate("task_details/$id") },
                onNavigateToEditTask = { id -> navController.navigate("add_edit_task?taskId=$id") }
            )
        }

        composable(
            route = "add_edit_task?taskId={taskId}&initialDate={initialDate}",
            arguments = listOf(
                navArgument("taskId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("initialDate") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) { backStackEntry ->
            val taskIdStr = backStackEntry.arguments?.getString("taskId")
            val taskId = taskIdStr?.toIntOrNull()
            val initialDateMillis = backStackEntry.arguments?.getString("initialDate")?.toLongOrNull()
            AddEditTaskScreen(
                viewModel = viewModel,
                taskId = taskId,
                initialDateMillis = initialDateMillis,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(
            route = "task_details/{taskId}",
            arguments = listOf(
                navArgument("taskId") {
                    type = NavType.IntType
                }
            )
        ) { backStackEntry ->
            val taskId = backStackEntry.arguments?.getInt("taskId") ?: -1
            TaskDetailsScreen(
                viewModel = viewModel,
                taskId = taskId,
                onNavigateBack = { navController.popBackStack() },
                onNavigateToEditTask = { id -> navController.navigate("add_edit_task?taskId=$id") }
            )
        }

        composable("settings") {
            SettingsScreen(
                viewModel = viewModel,
                onNavigateBack = { navController.popBackStack() }
            )
        }
    }
}
