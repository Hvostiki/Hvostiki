package com.bobryanskiy.hvostiki.presentation.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.bobryanskiy.hvostiki.core.viewmodel.SessionViewModel
import com.bobryanskiy.hvostiki.core.viewmodel.StartState
import com.bobryanskiy.hvostiki.feature.auth.presentation.AuthScreen
import com.bobryanskiy.hvostiki.feature.pair.presentation.CreatePairScreen
import com.bobryanskiy.hvostiki.feature.pair.presentation.JoinPairScreen
import com.bobryanskiy.hvostiki.feature.pair.presentation.PairActiveScreen
import com.bobryanskiy.hvostiki.feature.pair.presentation.PairWaitingScreen
import com.bobryanskiy.hvostiki.feature.pet.presentation.CreatePetScreen
import com.bobryanskiy.hvostiki.feature.pet.presentation.PetScreen
import com.bobryanskiy.hvostiki.feature.pet.presentation.RenamePetScreen
import com.bobryanskiy.hvostiki.feature.profile.presentation.EditNicknameScreen
import com.bobryanskiy.hvostiki.feature.profile.presentation.ProfileScreen
import com.bobryanskiy.hvostiki.feature.profile.presentation.SettingsScreen
import com.bobryanskiy.hvostiki.presentation.screen.MainScreen

@Composable
fun AppNavGraph(
    modifier: Modifier = Modifier,
    sessionViewModel: SessionViewModel
) {
    val startState by sessionViewModel.startState.collectAsStateWithLifecycle()
    val navController = rememberNavController()

    when (val state = startState) {
        StartState.Loading -> StartupSplash()
        is StartState.Ready -> {
            val startDestination = remember {
                when {
                    state.activePetId != null -> AppRoute.Pet(state.activePetId)
                    state.pendingPairId != null -> AppRoute.JoinPair(state.pendingPairId)
                    else -> AppRoute.Main
                }
            }
            AppNavHost(
                modifier = modifier,
                navController = navController,
                startDestination = startDestination
            )
        }
    }
}
@Composable
private fun StartupSplash() {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator()
    }
}
@Composable
private fun AppNavHost(
    startDestination: AppRoute,
    modifier: Modifier = Modifier,
    navController: NavHostController
) {

    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = modifier
    ) {
        composable<AppRoute.Main> {
            MainScreen(
                onNavigateToAuth = { navController.navigate(AppRoute.Auth) },
                onNavigateToProfile = { navController.navigate(AppRoute.Profile) },
                onNavigateToSettings = { navController.navigate(AppRoute.Settings) },
                onNavigateToGame = { navController.navigate(AppRoute.CreatePet) },
                onNavigateToPairConnect = { navController.navigate(AppRoute.JoinPair()) }
            )
        }

        composable<AppRoute.CreatePet> {
            CreatePetScreen(
                onNavigateBack = { navController.popBackStack() },
                onNavigateToPet = { petId ->
                    navController.navigate(AppRoute.Pet(petId)) {
                        popUpTo<AppRoute.Main> { inclusive = true }
                    }
                }
            )
        }

        composable<AppRoute.Pet> {
            PetScreen(
                onNavigateToCreatePair = { petId -> navController.navigate(AppRoute.CreatePair(petId)) },
                onNavigateToPairWaiting = { pairId -> navController.navigate(AppRoute.PairWaiting(pairId)) },
                onNavigateToPairActive = { pairId -> navController.navigate(AppRoute.PairActive(pairId)) },
                onNavigateToProfile = { navController.navigate(AppRoute.Profile) },
                onNavigateToMain = {
                    navController.navigate(AppRoute.Main) {
                        popUpTo(0) { inclusive = true }
                    }
                },
                onRenamePet = { petId -> navController.navigate(AppRoute.RenamePet(petId)) }
            )
        }

        composable<AppRoute.Profile> {
            ProfileScreen(
                onNavigateBack = { navController.popBackStack() },
                onNavigateToLogin = {
                    navController.navigate(AppRoute.Auth) {
                        popUpTo<AppRoute.Profile> { inclusive = true }
                        launchSingleTop = true
                    }
                },
                onNavigateToSettings = {navController.navigate(AppRoute.Settings)},
                onNavigateToEditNickname = { navController.navigate(AppRoute.EditNickname) }
            )
        }

        composable<AppRoute.Auth> {
            AuthScreen(
                navController = navController,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable<AppRoute.Settings> {
            SettingsScreen(onNavigateBack = { navController.popBackStack() })
        }

        composable<AppRoute.CreatePair> {
            CreatePairScreen(
                onNavigateBack = { navController.popBackStack() },
                onPairCreated = { pairId ->
                    navController.navigate(AppRoute.PairWaiting(pairId)) {
                        popUpTo<AppRoute.CreatePair> { inclusive = true }
                    }
                },
                onNavigateToAuth = {
                    navController.navigate(AppRoute.Auth) {
                        popUpTo<AppRoute.CreatePair> { inclusive = true }
                        launchSingleTop = true
                    }
                }
            )
        }

        composable<AppRoute.PairWaiting> {
            PairWaitingScreen(
                onNavigateBack = { navController.popBackStack() },
                onPairActivated = {
                    navController.popBackStack()
                }
            )
        }

        composable<AppRoute.PairActive> {
            PairActiveScreen(
                onNavigateBack = { navController.popBackStack() },
                onPairReopened = { id ->
                    navController.navigate(AppRoute.PairWaiting(id)) {
                        popUpTo(
                            AppRoute.PairActive(id)
                        ) { inclusive = true }
                    }
                },
                onSessionEnded = {
                    navController.popBackStack()
                }
            )
        }

        composable<AppRoute.JoinPair> {
            JoinPairScreen(
                onNavigateBack = { navController.popBackStack() },
                onJoinedSuccess = { petId ->
                    navController.navigate(AppRoute.Pet(petId = petId)) {}
                }
            )
        }

        composable<AppRoute.RenamePet> {
            RenamePetScreen(
                onNavigateBack = { navController.popBackStack() },
                onRenamed = { navController.popBackStack() }
            )
        }

        composable<AppRoute.EditNickname> {
            EditNicknameScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }
    }
}
