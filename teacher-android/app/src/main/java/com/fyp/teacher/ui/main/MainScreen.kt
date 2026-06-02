package com.fyp.teacher.ui.main

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fyp.teacher.ui.account.AccountScreen
import com.fyp.teacher.ui.home.HomeScreen
import com.fyp.teacher.ui.home.HomeViewModel
import com.fyp.teacher.ui.students.StudentsScreen
import com.fyp.teacher.ui.students.StudentsViewModel
import com.fyp.teacher.ui.theme.TeacherColors

@Composable
fun MainScreen(
    onOpenSession: (Long) -> Unit,
    onOpenLive: (Long) -> Unit,
    onOpenClassPhoto: (Long) -> Unit,
    onEnrollStudent: () -> Unit,
    onOpenStudent: (Long) -> Unit,
    onLogout: () -> Unit,
) {
    var tab by remember { mutableIntStateOf(0) }
    val homeVm: HomeViewModel = viewModel()
    val studentsVm: StudentsViewModel = viewModel()

    LaunchedEffect(Unit) {
        homeVm.refresh()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
                tonalElevation = 8.dp,
            ) {
                val colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = TeacherColors.Blue,
                    selectedTextColor = TeacherColors.Blue,
                    indicatorColor = TeacherColors.Blue.copy(alpha = 0.12f),
                    unselectedIconColor = TeacherColors.Muted,
                    unselectedTextColor = TeacherColors.Muted,
                )
                NavigationBarItem(
                    selected = tab == 0,
                    onClick = { tab = 0 },
                    icon = { Icon(Icons.Default.DateRange, contentDescription = "Sessions") },
                    label = { Text("Sessions") },
                    colors = colors,
                )
                NavigationBarItem(
                    selected = tab == 1,
                    onClick = {
                        tab = 1
                        studentsVm.refresh()
                    },
                    icon = { Icon(Icons.Default.School, contentDescription = "Students") },
                    label = { Text("Students") },
                    colors = colors,
                )
                NavigationBarItem(
                    selected = tab == 2,
                    onClick = { tab = 2 },
                    icon = { Icon(Icons.Default.Person, contentDescription = "Account") },
                    label = { Text("Account") },
                    colors = colors,
                )
            }
        },
    ) { padding ->
        when (tab) {
            0 -> HomeScreen(
                viewModel = homeVm,
                onOpenSession = onOpenSession,
                onOpenLive = onOpenLive,
                onOpenClassPhoto = onOpenClassPhoto,
                modifier = Modifier.padding(padding),
            )
            1 -> StudentsScreen(
                viewModel = studentsVm,
                onEnroll = onEnrollStudent,
                onOpenStudent = onOpenStudent,
                modifier = Modifier.padding(padding),
            )
            2 -> AccountScreen(
                onLogout = {
                    homeVm.logout()
                    onLogout()
                },
                modifier = Modifier.padding(padding),
            )
        }
    }
}
