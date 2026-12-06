package ru.timer.app.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import kotlinx.coroutines.flow.collect
import ru.timer.app.App
import ru.timer.app.R
import ru.timer.app.domain.settings.AppSettings
import ru.timer.app.ui.editor.EditorScreen
import ru.timer.app.ui.exercise.ExerciseEditorScreen
import ru.timer.app.ui.exercise.ExerciseListScreen
import ru.timer.app.ui.library.LibraryScreen
import ru.timer.app.ui.onboarding.OnboardingScreen
import ru.timer.app.ui.settings.SettingsScreen
import ru.timer.app.ui.timer.TimerScreen
import ru.timer.app.ui.wakeword.WakeWordScreen

private data class TopLevelDestination(
    val route: String,
    @StringRes val labelRes: Int,
    val icon: ImageVector,
)

private val topLevelDestinations = listOf(
    TopLevelDestination(Routes.TIMER, R.string.nav_timer, Icons.Filled.PlayArrow),
    TopLevelDestination(Routes.EXERCISES, R.string.nav_exercises, Icons.Filled.Edit),
    TopLevelDestination(Routes.LIBRARY, R.string.nav_library, Icons.AutoMirrored.Filled.List),
    TopLevelDestination(Routes.SETTINGS, R.string.nav_settings, Icons.Filled.Settings),
)

@Composable
fun TimerApp() {
    val context = LocalContext.current
    val container = remember(context) { (context.applicationContext as App).container }
    LaunchedEffect(container) {
        container.mediaOptimizer.optimizeStale()
    }
    val settings by produceState<AppSettings?>(initialValue = null, container) {
        container.settingsRepository.settings.collect { value = it }
    }

    val currentSettings = settings
    if (currentSettings == null) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator()
        }
        return
    }

    // Стартовый экран фиксируется один раз: онбординг показывается только
    // при первом запуске, дальше навигация идёт по действиям пользователя.
    val startDestination = remember {
        when {
            !currentSettings.wakeWordChosen -> Routes.WAKE_WORD
            !currentSettings.onboardingCompleted -> Routes.ONBOARDING
            else -> Routes.TIMER
        }
    }
    TimerNavHost(startDestination = startDestination)
}

@Composable
private fun TimerNavHost(startDestination: String) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = topLevelDestinations.any { it.route == currentRoute }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (showBottomBar) {
                TimerBottomBar(
                    navController = navController,
                    currentRoute = currentRoute,
                )
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier.padding(innerPadding),
        ) {
            composable(Routes.TIMER) {
                TimerScreen()
            }
            composable(Routes.EXERCISES) {
                ExerciseListScreen(
                    onNew = { navController.navigate(Routes.exerciseEditor()) },
                    onEdit = { exerciseId ->
                        navController.navigate(Routes.exerciseEditor(exerciseId))
                    },
                )
            }
            composable(
                route = Routes.EXERCISE_EDITOR,
                arguments = listOf(
                    navArgument(Routes.EXERCISE_ID_ARG) {
                        type = NavType.LongType
                        defaultValue = -1L
                    },
                ),
            ) { backStackEntry ->
                val exerciseId = backStackEntry.arguments
                    ?.getLong(Routes.EXERCISE_ID_ARG)
                    ?: -1L
                ExerciseEditorScreen(
                    exerciseId = exerciseId,
                    onSaved = { navController.popBackStack() },
                    onBack = { navController.popBackStack() },
                )
            }
            composable(Routes.LIBRARY) {
                LibraryScreen(
                    onNewProgram = {
                        navController.navigate(Routes.editor())
                    },
                    onEditProgram = { programId ->
                        navController.navigate(Routes.editor(programId))
                    },
                    onProgramStarted = {
                        navController.navigate(Routes.TIMER) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                )
            }
            composable(Routes.SETTINGS) {
                SettingsScreen()
            }
            composable(
                route = Routes.EDITOR,
                arguments = listOf(
                    navArgument(Routes.PROGRAM_ID_ARG) {
                        type = NavType.LongType
                        defaultValue = -1L
                    },
                ),
            ) { backStackEntry ->
                val programId = backStackEntry.arguments
                    ?.getLong(Routes.PROGRAM_ID_ARG)
                    ?: -1L
                EditorScreen(
                    programId = programId,
                    onSaved = { navController.popBackStack() },
                    onBack = { navController.popBackStack() },
                )
            }
            composable(Routes.ONBOARDING) {
                OnboardingScreen(
                    onDone = {
                        navController.navigate(Routes.TIMER) {
                            popUpTo(Routes.ONBOARDING) { inclusive = true }
                        }
                    },
                )
            }
            composable(Routes.WAKE_WORD) {
                WakeWordScreen(
                    onDone = {
                        navController.navigate(Routes.ONBOARDING) {
                            popUpTo(Routes.WAKE_WORD) { inclusive = true }
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun TimerBottomBar(
    navController: NavHostController,
    currentRoute: String?,
) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            topLevelDestinations.forEach { destination ->
                val label = stringResource(destination.labelRes)
                val selected = currentRoute == destination.route
                val tint = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(role = Role.Tab) {
                            navController.navigate(destination.route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .width(52.dp)
                            .height(30.dp)
                            .clip(RoundedCornerShape(50))
                            .background(
                                if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    Color.Transparent
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = destination.icon,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Spacer(Modifier.height(1.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        color = tint,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}
