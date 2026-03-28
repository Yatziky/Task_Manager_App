package com.example.taskmanager.ui.screens

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import com.example.taskmanager.data.Task
import com.example.taskmanager.data.TaskStatus
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.FirebaseFirestore
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID

fun sendLocalNotification(context: Context, title: String, message: String) {
    val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    val channelId = "tasks_channel"
    
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val channel = NotificationChannel(channelId, "Tasks Notifications", NotificationManager.IMPORTANCE_HIGH)
        notificationManager.createNotificationChannel(channel)
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ActivityCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
        return
    }

    val notification = NotificationCompat.Builder(context, channelId)
        .setSmallIcon(android.R.drawable.ic_dialog_info)
        .setContentTitle(title)
        .setContentText(message)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setAutoCancel(true)
        .build()

    notificationManager.notify(System.currentTimeMillis().toInt(), notification)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(onLogout: () -> Unit) {
    val db = FirebaseFirestore.getInstance()
    val currentUser = FirebaseAuth.getInstance().currentUser
    val userName = currentUser?.displayName ?: ""
    val userEmail = currentUser?.email ?: ""
    val context = LocalContext.current
    
    var adminEmails by remember { mutableStateOf(listOf("yatziky@gmail.com")) }
    val isManager = adminEmails.contains(userEmail)
    
    val tasks = remember { mutableStateListOf<Task>() }
    var showAddDialog by remember { mutableStateOf(false) }
    var taskToEdit by remember { mutableStateOf<Task?>(null) } 
    var isLoading by remember { mutableStateOf(true) }
    var showAddManagerDialog by remember { mutableStateOf(false) }
    
    var isFirstLoad by remember { mutableStateOf(true) }

    // האזנה לרשימת המנהלים
    LaunchedEffect(Unit) {
        db.collection("settings").document("admins").addSnapshotListener { snapshot, _ ->
            if (snapshot != null && snapshot.exists()) {
                val list = snapshot.get("emails") as? List<*>
                if (list != null) {
                    adminEmails = (list.mapNotNull { it as? String } + "yatziky@gmail.com").distinct()
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        db.collection("tasks").addSnapshotListener { snapshot, error ->
            if (error != null) {
                isLoading = false
                return@addSnapshotListener
            }
            
            if (snapshot != null) {
                // התראות פוש מקומיות על משימות חדשות שנוספו
                if (!isFirstLoad) {
                    for (dc in snapshot.documentChanges) {
                        if (dc.type == DocumentChange.Type.ADDED) {
                            try {
                                val newTask = Task.fromMap(dc.document.data, dc.document.id)
                                // בודקים האם משימה חדשה שויכה אליי והיא לא אני יצרתי אותה
                                if (newTask.assignedTo.contains(userName) && newTask.createdBy != userName) {
                                    sendLocalNotification(context, "משימה חדשה!", "הוקצתה לך משימה: ${newTask.title}")
                                }
                            } catch (e: Exception) { }
                        }
                    }
                }
                
                tasks.clear()
                for (document in snapshot.documents) {
                    val data = document.data
                    if (data != null) {
                        try {
                            tasks.add(Task.fromMap(data, document.id))
                        } catch (e: Exception) { }
                    }
                }
                isFirstLoad = false
            }
            isLoading = false
        }
    }

    val filteredTasks = if (isManager) tasks else tasks.filter { it.assignedTo.contains(userName) }
    
    val sortedTasks = filteredTasks.sortedWith(
        compareByDescending<Task> { it.isUrgent }
            .thenBy { it.deadline ?: LocalDate.MAX }
    )

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Scaffold(
            topBar = {
                CenterAlignedTopAppBar(
                    title = { 
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("משימות לביצוע", fontWeight = FontWeight.ExtraBold, fontSize = 22.sp)
                            Text("שלום $userName ${if(isManager) "(מנהל)" else ""}", fontSize = 14.sp, color = Color.LightGray)
                        }
                    },
                    actions = {
                        if(isManager) {
                            IconButton(onClick = { showAddManagerDialog = true }) {
                                Icon(Icons.Default.PersonAdd, contentDescription = "הוסף מנהל", tint = Color.White)
                            }
                        }
                        TextButton(onClick = onLogout) {
                            Text("התנתק", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = Color(0xFF1E3A8A),
                        titleContentColor = Color.White
                    )
                )
            },
            floatingActionButton = {
                if (isManager) {
                    FloatingActionButton(
                        onClick = { 
                            taskToEdit = null
                            showAddDialog = true 
                        },
                        containerColor = Color(0xFF3B82F6),
                        contentColor = Color.White,
                        shape = CircleShape,
                        elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 8.dp)
                    ) {
                        Icon(imageVector = Icons.Default.Add, contentDescription = "הוסף משימה", modifier = Modifier.size(32.dp))
                    }
                }
            }
        ) { paddingValues ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFFF8FAFC))
                    .padding(paddingValues)
            ) {
                if (isLoading) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Color(0xFF3B82F6))
                    }
                }
                else if (filteredTasks.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("אין משימות לביצוע כרגע!", color = Color.Gray, fontSize = 16.sp)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        contentPadding = PaddingValues(top = 16.dp, bottom = 80.dp)
                    ) {
                        item {
                            Text(
                                text = "המשימות הפעילות",
                                fontWeight = FontWeight.Bold,
                                fontSize = 20.sp,
                                color = Color(0xFF334155),
                                modifier = Modifier.padding(bottom = 8.dp)
                            )
                        }
                        
                        items(sortedTasks, key = { it.id }) { task ->
                            TaskCard(
                                task = task,
                                isManager = isManager,
                                onDelete = { 
                                    if(isManager) db.collection("tasks").document(task.id).delete()
                                },
                                onEdit = { 
                                    if(isManager) {
                                        taskToEdit = task
                                        showAddDialog = true
                                    }
                                },
                                onStatusToggle = {
                                    val nextStatus = when (task.status) {
                                        TaskStatus.NOT_STARTED -> TaskStatus.IN_PROGRESS
                                        TaskStatus.IN_PROGRESS -> TaskStatus.DONE
                                        TaskStatus.DONE -> TaskStatus.NOT_STARTED
                                    }
                                    db.collection("tasks").document(task.id).update("status", nextStatus.name)
                                },
                                onUrgentToggle = {
                                    if(isManager) db.collection("tasks").document(task.id).update("isUrgent", !task.isUrgent)
                                }
                            )
                        }
                    }
                }
            }
            
            if (showAddManagerDialog) {
                var newManagerEmail by remember { mutableStateOf("") }
                AlertDialog(
                    onDismissRequest = { showAddManagerDialog = false },
                    title = { Text("הוספת מנהל מערכת") },
                    text = {
                        Column {
                            Text("הקלד את כתובת הדוא\"ל של המשתמש שתרצה להעניק לו הרשאות מנהל:")
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(
                                value = newManagerEmail,
                                onValueChange = { newManagerEmail = it },
                                label = { Text("אימייל") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                if (newManagerEmail.isNotBlank()) {
                                    val updatedList = (adminEmails + newManagerEmail.trim().lowercase()).distinct()
                                    db.collection("settings").document("admins").set(mapOf("emails" to updatedList))
                                    Toast.makeText(context, "המנהל התווסף בהצלחה!", Toast.LENGTH_SHORT).show()
                                    showAddManagerDialog = false
                                }
                            }
                        ) { Text("תוסיף אותו") }
                    },
                    dismissButton = {
                        TextButton(onClick = { showAddManagerDialog = false }) { Text("ביטול") }
                    }
                )
            }

            if (showAddDialog) {
                AddTaskDialog(
                    taskToEdit = taskToEdit,
                    onDismiss = { 
                        showAddDialog = false
                        taskToEdit = null
                    },
                    onSave = { title, desc, assignedTo, deadline ->
                        val finalId = taskToEdit?.id ?: UUID.randomUUID().toString()
                        
                        val newTask = Task(
                            id = finalId,
                            title = title,
                            description = desc,
                            assignedTo = assignedTo.split(",").map { it.trim() }.filter { it.isNotEmpty() },
                            createdBy = userName,
                            deadline = deadline,
                            isUrgent = taskToEdit?.isUrgent ?: false,
                            status = taskToEdit?.status ?: TaskStatus.NOT_STARTED
                        )
                        
                        db.collection("tasks").document(finalId).set(newTask.toMap())
                        showAddDialog = false
                        taskToEdit = null
                    }
                )
            }
        }
    }
}

@Composable
fun TaskCard(
    task: Task, 
    isManager: Boolean,
    onDelete: () -> Unit,
    onEdit: () -> Unit,
    onStatusToggle: () -> Unit, 
    onUrgentToggle: () -> Unit
) {
    val cardBackgroundColor = if (task.isUrgent) Color(0xFFFEF2F2) else Color.White
    val cardBorder = if (task.isUrgent) BorderStroke(1.5.dp, Color(0xFFEF4444)) else null

    Card(
        modifier = Modifier.fillMaxWidth().clickable(enabled = isManager) { onEdit() },
        shape = RoundedCornerShape(20.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
        colors = CardDefaults.cardColors(containerColor = cardBackgroundColor),
        border = cardBorder
    ) {
        Column(
            modifier = Modifier.padding(20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.title,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 19.sp,
                        color = Color(0xFF0F172A),
                        textAlign = TextAlign.Start
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    
                    StatusBadge(status = task.status, onClick = onStatusToggle)
                }
                
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isManager || task.isUrgent) {
                        IconButton(onClick = onUrgentToggle, enabled = isManager) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = "סמן כדחוף",
                                tint = if (task.isUrgent) Color(0xFFEF4444) else Color(0xFFCBD5E1)
                            )
                        }
                    }
                    
                    if (isManager) {
                        IconButton(onClick = onEdit) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = "ערוך משימה",
                                tint = Color(0xFF64748B)
                            )
                        }
                        
                        IconButton(onClick = onDelete) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "מחק משימה",
                                tint = Color(0xFFEF4444)
                            )
                        }
                    }
                }
            }
            
            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = Color(0xFFE2E8F0), thickness = 1.dp)
            Spacer(modifier = Modifier.height(12.dp))
            
            Text(
                text = task.description,
                fontSize = 15.sp,
                color = Color(0xFF64748B),
                lineHeight = 22.sp
            )
            
            Spacer(modifier = Modifier.height(16.dp))
            
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val assignedText = if (task.assignedTo.isEmpty()) "לא שויך" else task.assignedTo.joinToString(", ")
                Text(
                    text = "עובדים: $assignedText",
                    fontSize = 13.sp,
                    color = Color(0xFF3B82F6),
                    fontWeight = FontWeight.Bold
                )
                
                task.deadline?.let {
                    val formattedDate = it.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))
                    Text(
                        text = "עד: $formattedDate",
                        fontSize = 13.sp,
                        color = if (task.status == TaskStatus.DONE) Color(0xFF94A3B8) else Color(0xFFF59E0B),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

// StatusBadge and AddTaskDialog omitted to keep file size small but I must include them because I overwrote the whole file!
// Wait - I need to include them.

@Composable
fun StatusBadge(status: TaskStatus, onClick: () -> Unit) {
    val (backgroundColor, textColor, text) = when (status) {
        TaskStatus.NOT_STARTED -> Triple(Color(0xFFFEE2E2), Color(0xFFB91C1C), "טרם הותחל")
        TaskStatus.IN_PROGRESS -> Triple(Color(0xFFDBEAFE), Color(0xFF1D4ED8), "בביצוע 🚀")
        TaskStatus.DONE -> Triple(Color(0xFFD1FAE5), Color(0xFF047857), "הושלם ✔️")
    }

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(backgroundColor)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(
            text = text,
            color = textColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddTaskDialog(
    taskToEdit: Task? = null,
    onDismiss: () -> Unit, 
    onSave: (title: String, desc: String, assignedTo: String, deadline: LocalDate?) -> Unit
) {
    var title by remember { mutableStateOf(taskToEdit?.title ?: "") }
    var description by remember { mutableStateOf(taskToEdit?.description ?: "") }
    var assignedTo by remember { mutableStateOf(taskToEdit?.assignedTo?.joinToString(", ") ?: "") }
    var selectedDate by remember { mutableStateOf<LocalDate?>(taskToEdit?.deadline) }
    var showDatePicker by remember { mutableStateOf(false) }

    val customTextFieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = Color.Black,
        unfocusedTextColor = Color.Black,
        focusedPlaceholderColor = Color.Gray,
        unfocusedPlaceholderColor = Color.Gray,
        focusedBorderColor = Color(0xFF3B82F6),
        unfocusedBorderColor = Color.Gray
    )

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    showDatePicker = false
                    datePickerState.selectedDateMillis?.let { millis ->
                        selectedDate = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()
                    }
                }) { Text("אישור") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("ביטול") }
            }
        ) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                DatePicker(state = datePickerState)
            }
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        ElevatedCard(
            shape = RoundedCornerShape(24.dp),
            elevation = CardDefaults.elevatedCardElevation(defaultElevation = 10.dp),
            colors = CardDefaults.elevatedCardColors(containerColor = Color.White),
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = if (taskToEdit != null) "עריכת משימה" else "יצירת משימה חדשה",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFF1E3A8A),
                    modifier = Modifier.padding(bottom = 20.dp)
                )

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("כותרת המשימה", color = Color.DarkGray) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    singleLine = true,
                    colors = customTextFieldColors
                )
                
                Spacer(modifier = Modifier.height(12.dp))
                
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("תיאור המשימה", color = Color.DarkGray) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(100.dp),
                    shape = RoundedCornerShape(12.dp),
                    maxLines = 4,
                    colors = customTextFieldColors
                )

                Spacer(modifier = Modifier.height(12.dp))
                
                OutlinedTextField(
                    value = assignedTo,
                    onValueChange = { assignedTo = it },
                    label = { Text("עובדים (הפרד בפסיק)", color = Color.DarkGray) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    singleLine = true,
                    colors = customTextFieldColors
                )

                Spacer(modifier = Modifier.height(16.dp))

                OutlinedCard(
                    onClick = { showDatePicker = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.outlinedCardColors(containerColor = Color(0xFFF1F5F9))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = selectedDate?.let { "יעד: ${it.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))}" } ?: "לחץ לבחירת דד-ליין",
                            color = selectedDate?.let { Color.Black } ?: Color.Gray,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                        Icon(imageVector = Icons.Default.DateRange, contentDescription = "תאריך", tint = Color(0xFF3B82F6))
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("ביטול", color = Color.Gray, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = {
                            if (title.isNotBlank() && description.isNotBlank()) {
                                onSave(title, description, assignedTo, selectedDate)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF3B82F6)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.padding(start = 8.dp)
                    ) {
                        Text("שמור משימה", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }
        }
    }
}
