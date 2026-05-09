package com.example.taskmanager.data

import java.time.LocalDate

enum class TaskStatus {
    NOT_STARTED, IN_PROGRESS, DONE
}

data class Task(
    val id: String = "",
    val title: String = "",
    val description: String = "",
    val status: TaskStatus = TaskStatus.NOT_STARTED,
    val assignedTo: List<String> = emptyList(),
    val deadline: LocalDate? = null,
    val createdBy: String = "",
    val isUrgent: Boolean = false,
    val category: String = "עבודה",
    val isPrivate: Boolean = false
) {
    fun toMap(): Map<String, Any?> {
        return mapOf(
            "id" to id,
            "title" to title,
            "description" to description,
            "status" to status.name,
            "assignedTo" to assignedTo,
            "deadline" to deadline?.toEpochDay(),
            "createdBy" to createdBy,
            "isUrgent" to isUrgent,
            "category" to category,
            "isPrivate" to isPrivate
        )
    }

    companion object {
        fun fromMap(map: Map<String, Any>, documentId: String): Task {
            return Task(
                id = documentId, // נשתמש ב-ID של המסמך בפיירבייס
                title = map["title"] as? String ?: "",
                description = map["description"] as? String ?: "",
                status = try { TaskStatus.valueOf(map["status"] as? String ?: "NOT_STARTED") } catch (e: Exception) { TaskStatus.NOT_STARTED },
                assignedTo = (map["assignedTo"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList(),
                deadline = (map["deadline"] as? Number)?.toLong()?.let { LocalDate.ofEpochDay(it) },
                createdBy = map["createdBy"] as? String ?: "",
                isUrgent = map["isUrgent"] as? Boolean ?: false,
                category = map["category"] as? String ?: "עבודה",
                isPrivate = map["isPrivate"] as? Boolean ?: false
            )
        }
    }
}
