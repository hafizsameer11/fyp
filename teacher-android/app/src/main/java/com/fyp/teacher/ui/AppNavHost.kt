package com.fyp.teacher.ui

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.fyp.teacher.TeacherApp
import com.fyp.teacher.ui.auth.LoginScreen
import com.fyp.teacher.ui.auth.LoginViewModel
import com.fyp.teacher.ui.auth.RegisterScreen
import com.fyp.teacher.ui.auth.RegisterViewModel
import com.fyp.teacher.ui.live.LiveCameraScreen
import com.fyp.teacher.ui.live.LiveSessionViewModel
import com.fyp.teacher.ui.main.MainScreen
import com.fyp.teacher.ui.photo.ClassPhotoScreen
import com.fyp.teacher.ui.photo.ClassPhotoViewModel
import com.fyp.teacher.ui.session.SessionDetailScreen
import com.fyp.teacher.ui.session.SessionDetailViewModel
import com.fyp.teacher.ui.students.StudentDetailScreen
import com.fyp.teacher.ui.students.StudentDetailViewModel
import com.fyp.teacher.ui.students.StudentEnrollScreen
import com.fyp.teacher.ui.students.StudentEnrollViewModel
import kotlinx.coroutines.flow.first

@Composable
fun AppNavHost() {
    val nav = rememberNavController()
    val application = LocalContext.current.applicationContext as Application
    val tokenStore = (application as TeacherApp).container.tokenStore

    NavHost(navController = nav, startDestination = "bootstrap") {
        composable("bootstrap") {
            BootstrapScreen()
            LaunchedEffect(Unit) {
                val t = tokenStore.token.first()
                if (t.isNullOrBlank()) {
                    nav.navigate("login") {
                        popUpTo("bootstrap") { inclusive = true }
                    }
                } else {
                    nav.navigate("main") {
                        popUpTo("bootstrap") { inclusive = true }
                    }
                }
            }
        }
        composable("login") {
            val vm: LoginViewModel = viewModel()
            LoginScreen(
                onLoggedIn = {
                    nav.navigate("main") {
                        popUpTo(0) { inclusive = true }
                    }
                },
                onRegister = { nav.navigate("register") },
                viewModel = vm,
            )
        }
        composable("register") {
            val vm: RegisterViewModel = viewModel()
            RegisterScreen(
                onRegistered = {
                    nav.navigate("main") {
                        popUpTo(0) { inclusive = true }
                    }
                },
                onGoLogin = { nav.popBackStack() },
                viewModel = vm,
            )
        }
        composable("main") {
            MainScreen(
                onOpenSession = { id -> nav.navigate("session/$id") },
                onOpenLive = { id -> nav.navigate("live/$id") },
                onOpenClassPhoto = { id -> nav.navigate("photo/$id") },
                onEnrollStudent = { nav.navigate("student_enroll") },
                onOpenStudent = { id -> nav.navigate("student/$id") },
                onLogout = {
                    nav.navigate("login") {
                        popUpTo(0) { inclusive = true }
                    }
                },
            )
        }
        composable("student_enroll") {
            val vm: StudentEnrollViewModel = viewModel()
            StudentEnrollScreen(
                viewModel = vm,
                onBack = { nav.popBackStack() },
            )
        }
        composable(
            route = "student/{studentId}",
            arguments = listOf(navArgument("studentId") { type = NavType.LongType }),
        ) { entry ->
            val studentId = entry.arguments!!.getLong("studentId")
            val vm: StudentDetailViewModel = viewModel(
                factory = StudentDetailViewModel.factory(application, studentId),
            )
            StudentDetailScreen(
                studentId = studentId,
                viewModel = vm,
                onBack = { nav.popBackStack() },
            )
        }
        composable(
            route = "session/{sessionId}",
            arguments = listOf(navArgument("sessionId") { type = NavType.LongType }),
        ) { entry ->
            val sessionId = entry.arguments!!.getLong("sessionId")
            val vm: SessionDetailViewModel = viewModel(
                factory = SessionDetailViewModel.factory(application, sessionId),
            )
            SessionDetailScreen(
                sessionId = sessionId,
                viewModel = vm,
                onBack = { nav.popBackStack() },
                onOpenLive = { nav.navigate("live/$sessionId") },
                onOpenClassPhoto = { nav.navigate("photo/$sessionId") },
            )
        }
        composable(
            route = "live/{sessionId}",
            arguments = listOf(navArgument("sessionId") { type = NavType.LongType }),
        ) { entry ->
            val sessionId = entry.arguments!!.getLong("sessionId")
            val vm: LiveSessionViewModel = viewModel(factory = LiveSessionViewModel.factory(application, sessionId))
            LiveCameraScreen(
                sessionId = sessionId,
                viewModel = vm,
                onBack = { nav.popBackStack() },
            )
        }
        composable(
            route = "photo/{sessionId}",
            arguments = listOf(navArgument("sessionId") { type = NavType.LongType }),
        ) { entry ->
            val sessionId = entry.arguments!!.getLong("sessionId")
            val vm: ClassPhotoViewModel = viewModel(
                factory = ClassPhotoViewModel.factory(application, sessionId),
            )
            ClassPhotoScreen(
                sessionId = sessionId,
                viewModel = vm,
                onBack = { nav.popBackStack() },
                onDone = {
                    nav.navigate("session/$sessionId") {
                        popUpTo("photo/$sessionId") { inclusive = true }
                    }
                },
            )
        }
    }
}
