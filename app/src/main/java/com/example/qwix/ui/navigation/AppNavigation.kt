package com.example.qwix.ui.navigation

import androidx.compose.runtime.Composable
import android.content.Intent
import android.net.Uri
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.qwix.utils.UpdateChecker
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.example.qwix.model.Database
import com.example.qwix.utils.Session
import com.example.qwix.view.GameListScreen
import com.example.qwix.view.GameScreen
import com.example.qwix.view.LoginScreen
import com.example.qwix.view.RegisterScreen
import com.example.qwix.view.StatsScreen
import com.example.qwix.viewmodel.StatsViewModel
import com.example.qwix.viewmodel.factories.StatsViewModelFactory
import com.example.qwix.viewmodel.GameListViewModel
import com.example.qwix.viewmodel.GameViewModel
import com.example.qwix.viewmodel.LoginViewModel
import com.example.qwix.viewmodel.RegisterViewModel
import com.example.qwix.viewmodel.factories.GameListViewModelFactory
import com.example.qwix.viewmodel.factories.GameViewModelFactory
import com.example.qwix.viewmodel.factories.LoginViewModelFactory
import com.example.qwix.viewmodel.factories.RegisterViewModelFactory

@Composable
fun AppNavigation(
    navController: NavHostController,
    db: Database
) {
    // Firebase Auth garde la session sur l'appareil : si un utilisateur est déjà connecté,
    // on arrive directement sur la liste des parties.
    val start = remember { if (Session.isLoggedIn) "GameList" else "Login" }
    val context = LocalContext.current

    // Si la session est restaurée après l'affichage de l'écran de connexion, on y va quand même.
    DisposableEffect(Unit) {
        val auth = Firebase.auth
        val listener = FirebaseAuth.AuthStateListener { a ->
            if (a.currentUser != null && navController.currentDestination?.route == "Login") {
                navController.navigate("GameList") {
                    popUpTo("Login") { inclusive = true }
                    launchSingleTop = true
                }
            }
        }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }

    // Au lancement : y a-t-il une version plus récente publiée sur GitHub ?
    var update by remember { mutableStateOf<UpdateChecker.Update?>(null) }
    LaunchedEffect(Unit) {
        update = UpdateChecker.check(UpdateChecker.installedVersion(context))
    }
    update?.let { u ->
        AlertDialog(
            onDismissRequest = { update = null },
            title = { Text("Mise à jour disponible") },
            text = {
                Text("La version ${u.version} de Qwix est disponible (tu as la ${UpdateChecker.installedVersion(context)}). " +
                    "Télécharge l'APK puis ouvre-le pour l'installer.")
            },
            confirmButton = {
                Button(onClick = {
                    update = null
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u.downloadUrl)))
                }) { Text("Télécharger") }
            },
            dismissButton = {
                TextButton(onClick = { update = null }) { Text("Plus tard") }
            }
        )
    }

    NavHost(navController = navController, startDestination = start) {

        composable("Login") {
            val vm: LoginViewModel = viewModel(factory = LoginViewModelFactory())
            val success by vm.loginSuccess.collectAsStateWithLifecycle()
            val error by vm.error.collectAsStateWithLifecycle()

            LoginScreen(
                initialEmail = Session.lastEmail(context),
                error = error,
                onLoginClick = { email, password ->
                    Session.saveEmail(context, email)
                    vm.login(email, password)
                },
                onRegisterClick = { navController.navigate("Register") }
            )

            LaunchedEffect(success) {
                if (success) {
                    navController.navigate("GameList") {
                        popUpTo("Login") { inclusive = true }
                        launchSingleTop = true
                    }
                }
            }
        }

        composable("Register") {
            val vm: RegisterViewModel = viewModel(factory = RegisterViewModelFactory(db))
            val success by vm.registerSuccess.collectAsStateWithLifecycle()
            val error by vm.error.collectAsStateWithLifecycle()

            RegisterScreen(
                error = error,
                onRegisterClick = vm::register,
                onLoginClick = { navController.popBackStack() }
            )

            LaunchedEffect(success) {
                if (success) {
                    navController.navigate("GameList") {
                        popUpTo("Login") { inclusive = true }
                        launchSingleTop = true
                    }
                }
            }
        }

        // Vue de choix des parties
        composable("GameList") {
            val vm: GameListViewModel = viewModel(factory = GameListViewModelFactory(db))
            GameListScreen(
                vm = vm,
                onOpenGame = { id -> navController.navigate("Game/$id") { launchSingleTop = true } },
                onOpenStats = { navController.navigate("Stats/${vm.myUid}") { launchSingleTop = true } },
                onLoggedOut = {
                    navController.navigate("Login") {
                        popUpTo("GameList") { inclusive = true }
                        launchSingleTop = true
                    }
                }
            )
        }

        composable(
            route = "Game/{gameId}",
            arguments = listOf(navArgument("gameId") { type = NavType.StringType })
        ) { backStackEntry ->
            val gameId = backStackEntry.arguments?.getString("gameId") ?: ""
            val vm: GameViewModel = viewModel(factory = GameViewModelFactory(db, gameId))
            GameScreen(
                vm = vm,
                onOpenStats = { uid -> navController.navigate("Stats/$uid") { launchSingleTop = true } },
                onBack = {
                    // Retour à la liste des parties, même si la pile a été reconstruite.
                    if (!navController.popBackStack("GameList", inclusive = false)) {
                        navController.navigate("GameList") {
                            popUpTo(0)
                            launchSingleTop = true
                        }
                    }
                }
            )
        }

        // Statistiques d'un joueur
        composable(
            route = "Stats/{uid}",
            arguments = listOf(navArgument("uid") { type = NavType.StringType })
        ) { backStackEntry ->
            val uid = backStackEntry.arguments?.getString("uid") ?: ""
            val vm: StatsViewModel = viewModel(factory = StatsViewModelFactory(db, uid))
            StatsScreen(vm = vm, onBack = { navController.popBackStack() })
        }
    }
}
