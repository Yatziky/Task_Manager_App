package com.example.taskmanager

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.*
import com.example.taskmanager.worker.TaskNotificationWorker
import com.example.taskmanager.ui.screens.DashboardScreen
import com.example.taskmanager.ui.screens.LoginScreen
import com.example.taskmanager.ui.theme.TaskManagerTheme
import com.google.firebase.auth.FirebaseAuth
import java.util.concurrent.TimeUnit

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 101)
        }
        
        // מפעיל את תזמון סוכן הרקע לבדיקה יומית ב-8:30 (בימי א'-ה')
        TaskNotificationWorker.scheduleNext(this)
        
        enableEdgeToEdge()
        setContent {
            TaskManagerTheme {
                var currentScreen by remember { mutableStateOf(if (FirebaseAuth.getInstance().currentUser != null) "Dashboard" else "Login") }
                
                if (currentScreen == "Login") {
                    LoginScreen(onLoginSuccess = { currentScreen = "Dashboard" })
                } else {
                    DashboardScreen(onLogout = { 
                        FirebaseAuth.getInstance().signOut()
                        currentScreen = "Login" 
                    })
                }
            }
        }
    }
}