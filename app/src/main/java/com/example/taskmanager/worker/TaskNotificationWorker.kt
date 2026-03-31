package com.example.taskmanager.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.taskmanager.ui.screens.sendLocalNotification
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import java.time.LocalDate

class TaskNotificationWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val currentHour = java.time.LocalTime.now().hour
        if (currentHour >= 21 || currentHour < 7) {
            // לא נריץ סריקות ולא נצפצף בשעות הלילה כדי לא להעיר את העובדים
            return Result.success()
        }

        val auth = FirebaseAuth.getInstance()
        val currentUser = auth.currentUser ?: return Result.success()
        val userName = currentUser.displayName ?: ""
        
        try {
            val db = FirebaseFirestore.getInstance()
            val snapshot = db.collection("tasks").whereArrayContains("assignedTo", userName).get().await()
            
            val prefs = applicationContext.getSharedPreferences("task_prefs", Context.MODE_PRIVATE)
            val seenTasks = prefs.getStringSet("seen_tasks", mutableSetOf()) ?: mutableSetOf()
            val newSeenTasks = mutableSetOf<String>()
            
            var newTasksCount = 0
            var approachingDeadlineCount = 0
            
            val today = LocalDate.now()
            val tomorrow = today.plusDays(1)

            for (document in snapshot.documents) {
                newSeenTasks.add(document.id)
                val isNew = !seenTasks.contains(document.id)
                val createdBy = document.getString("createdBy") ?: ""
                
                if (isNew && createdBy != userName) {
                    newTasksCount++
                }
                
                val deadlineEpoch = (document.get("deadline") as? Number)?.toLong()
                if (deadlineEpoch != null) {
                    val deadlineDate = LocalDate.ofEpochDay(deadlineEpoch)
                    val statusStr = document.getString("status") ?: "NOT_STARTED"
                    if (statusStr != "DONE" && (deadlineDate == today || deadlineDate == tomorrow)) {
                        approachingDeadlineCount++
                    }
                }
            }
            
            // שומרים את המשימות שראינו כדי לא לשלוח התראות כפולות
            prefs.edit().putStringSet("seen_tasks", newSeenTasks).apply()

            if (newTasksCount > 0) {
                sendLocalNotification(
                    applicationContext,
                    "משימות חדשות ממתינות לך!",
                    "$newTasksCount משימות הוקצו אליך לאחרונה, כנס לאפליקציה לבדוק."
                )
            }
            if (approachingDeadlineCount > 0) {
                sendLocalNotification(
                    applicationContext,
                    "תזכורת לתאריכי יעד ⏰",
                    "יש לך $approachingDeadlineCount משימות פעילות (שהדד-ליין שלהן היום או מחר)!"
                )
            }

            return Result.success()
        } catch (e: Exception) {
            return Result.retry()
        }
    }
}
