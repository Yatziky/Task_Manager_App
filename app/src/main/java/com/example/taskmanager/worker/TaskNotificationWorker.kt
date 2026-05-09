package com.example.taskmanager.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.taskmanager.ui.screens.sendLocalNotification
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.util.concurrent.TimeUnit
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.ExistingWorkPolicy

class TaskNotificationWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        fun scheduleNext(context: Context) {
            val now = LocalDateTime.now()
            var nextRun = now.withHour(8).withMinute(30).withSecond(0).withNano(0)
            
            if (now.isAfter(nextRun) || now.isEqual(nextRun)) {
                nextRun = nextRun.plusDays(1)
            }
            
            val delayMillis = ChronoUnit.MILLIS.between(now, nextRun)
            
            val request = OneTimeWorkRequestBuilder<TaskNotificationWorker>()
                .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
                .build()
                
            WorkManager.getInstance(context).enqueueUniqueWork(
                "DailyTaskCheck",
                ExistingWorkPolicy.REPLACE,
                request
            )
        }
    }

    override suspend fun doWork(): Result {
        // תמיד מתזמן מחדש למחר בשעה 8:30
        scheduleNext(applicationContext)

        val todayOfWeek = LocalDateTime.now().dayOfWeek
        if (todayOfWeek == DayOfWeek.FRIDAY || todayOfWeek == DayOfWeek.SATURDAY) {
            return Result.success() // לא מתריעים בסופ"ש
        }

        val auth = FirebaseAuth.getInstance()
        val currentUser = auth.currentUser ?: return Result.success()
        val userName = currentUser.displayName ?: ""
        
        try {
            val db = FirebaseFirestore.getInstance()
            // מביאים את כל המשימות כי אי אפשר לעשות OR פשוט בפיירבייס בשביל "כולם" ומשימות פרטיות
            val snapshot = db.collection("tasks").get().await()
            
            val prefs = applicationContext.getSharedPreferences("task_prefs", Context.MODE_PRIVATE)
            val seenTasks = prefs.getStringSet("seen_tasks", mutableSetOf()) ?: mutableSetOf()
            val newSeenTasks = mutableSetOf<String>()
            
            var newTasksCount = 0
            var approachingDeadlineCount = 0
            
            val today = LocalDate.now()
            val tomorrow = today.plusDays(1)

            for (document in snapshot.documents) {
                val assignedTo = (document.get("assignedTo") as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
                val createdBy = document.getString("createdBy") ?: ""
                val isPrivate = document.getBoolean("isPrivate") ?: false
                
                // בדיקה אם המשימה שייכת אלי
                val isRelevantForMe = if (isPrivate) {
                    createdBy == userName
                } else {
                    assignedTo.contains(userName) || assignedTo.contains("כולם") || createdBy == userName
                }
                
                if (!isRelevantForMe) continue

                newSeenTasks.add(document.id)
                val isNew = !seenTasks.contains(document.id)
                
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
