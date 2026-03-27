package com.example.taskmanager.data

import java.time.LocalDate

enum class TaskStatus {
    NOT_STARTED, IN_PROGRESS, DONE
}

data class Task(
    val id: String,
    val title: String,
    val description: String,
    val status: TaskStatus = TaskStatus.NOT_STARTED,
    val assignedTo: List<String> = emptyList(),
    val deadline: LocalDate? = null,
    val createdBy: String
)

// Mock Data for now
val mockTasks = listOf(
    Task("1", "עיצוב הלוגו מחדש", "נא לעצב שלוש סקיצות חדשות ללוגו של החברה", TaskStatus.IN_PROGRESS, listOf("יוסי", "דנה"), LocalDate.now().plusDays(2), "המנהל"),
    Task("2", "קביעת פגישת צוות", "יש לתאם גוגל מיט לכל הצוות לשבוע הבא", TaskStatus.NOT_STARTED, listOf("רון"), LocalDate.now().plusDays(5), "המנהל"),
    Task("3", "הזמנת ציוד", "להזמין מסכים ומקלדות לעמדות החדשות", TaskStatus.DONE, listOf("דנה"), LocalDate.now().minusDays(1), "המנהל")
)
