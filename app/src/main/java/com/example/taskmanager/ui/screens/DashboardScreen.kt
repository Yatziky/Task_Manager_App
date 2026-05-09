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
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VisibilityOff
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
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.FirebaseFirestore
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID

data class Employee(val uid: String, val name: String, val email: String)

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
    val auth = FirebaseAuth.getInstance()
    var currentUserName by remember { mutableStateOf(auth.currentUser?.displayName ?: "") }
    val userEmail = auth.currentUser?.email ?: ""
    val context = LocalContext.current
    
    var adminEmails by remember { mutableStateOf(listOf("yatziky@gmail.com")) }
    val isManager = adminEmails.contains(userEmail)
    
    val tasks = remember { mutableStateListOf<Task>() }
    var showAddDialog by remember { mutableStateOf(false) }
    var taskToEdit by remember { mutableStateOf<Task?>(null) } 
    var isLoading by remember { mutableStateOf(true) }
    var showAddManagerDialog by remember { mutableStateOf(false) }
    var showManageEmployeesDialog by remember { mutableStateOf(false) }
    var showProfileDialog by remember { mutableStateOf(false) }
    var isFirstLoad by remember { mutableStateOf(true) }

    // וידוא שהמשתמש עדיין מאושר (Active Ban Listener) וגם יצירת פרופיל רטרואקטיבי אם אין לו
    LaunchedEffect(Unit) {
        val uid = auth.currentUser?.uid
        if (uid != null) {
            db.collection("users").document(uid).addSnapshotListener { snap, _ ->
                if (snap != null) {
                    if (snap.exists() && snap.getBoolean("isApproved") == false) {
                        Toast.makeText(context, "הגישה נחסמה. המנהל הסיר אותך מהמערכת.", Toast.LENGTH_LONG).show()
                        auth.signOut()
                        onLogout()
                    } else if (!snap.exists() && auth.currentUser != null) {
                        // יצירת יוזר רטרואקטיבית לעובדים שנרשמו לפני העדכון הזה
                        db.collection("users").document(uid).set(mapOf(
                            "uid" to uid,
                            "email" to (auth.currentUser?.email ?: ""),
                            "name" to currentUserName,
                            "isApproved" to true,
                            "createdAt" to System.currentTimeMillis()
                        ))
                    }
                }
            }
        }
    }

    // האזנה למנהלים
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

    // האזנה למשימות בענן
    LaunchedEffect(Unit) {
        db.collection("tasks").addSnapshotListener { snapshot, error ->
            if (error != null) {
                isLoading = false
                return@addSnapshotListener
            }
            if (snapshot != null) {
                if (!isFirstLoad) {
                    for (dc in snapshot.documentChanges) {
                        if (dc.type == DocumentChange.Type.ADDED) {
                            try {
                                val newTask = Task.fromMap(dc.document.data, dc.document.id)
                                if (newTask.assignedTo.contains(currentUserName) && newTask.createdBy != currentUserName) {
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

    // סינון המשימות למשתמש הנוכחי
    val filteredTasks = tasks.filter { task ->
        if (task.isPrivate) {
            task.createdBy == currentUserName
        } else {
            isManager || task.assignedTo.contains(currentUserName) || task.assignedTo.contains("כולם") || task.createdBy == currentUserName
        }
    }
    
    // קטגוריות
    val allCategories = listOf("הכל") + filteredTasks.map { it.category.ifBlank { "כללי" } }.distinct().sorted()
    var selectedCategory by remember { mutableStateOf("הכל") }
    
    // סינון לפי קטגוריה ומיון סופי
    val currentSelectedCategory = if (allCategories.contains(selectedCategory)) selectedCategory else "הכל"
    val finalTasks = filteredTasks.filter { currentSelectedCategory == "הכל" || it.category == currentSelectedCategory }
        .sortedWith(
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
                            Text("שלום $currentUserName ${if(isManager) "(מנהל)" else ""}", fontSize = 14.sp, color = Color.LightGray)
                        }
                    },
                    navigationIcon = {
                        TextButton(onClick = onLogout) {
                            Text("התנתק", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    },
                    actions = {
                        if(isManager) {
                            IconButton(onClick = { showManageEmployeesDialog = true }) {
                                Icon(Icons.Default.PersonAdd, contentDescription = "ניהול עובדים", tint = Color.White)
                            }
                        }
                        IconButton(onClick = { showProfileDialog = true }) {
                            Icon(Icons.Default.Settings, contentDescription = "פרופיל", tint = Color.White)
                        }
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = Color(0xFF1E3A8A),
                        titleContentColor = Color.White
                    )
                )
            },
            floatingActionButton = {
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
        ) { paddingValues ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFFF8FAFC))
                    .padding(paddingValues)
            ) {
                // שורת טאבים (קטגוריות) - עיצוב חדש שפורס על המסך
                if (allCategories.size > 1) {
                    if (allCategories.size <= 4) {
                        TabRow(
                            selectedTabIndex = allCategories.indexOf(currentSelectedCategory).coerceAtLeast(0),
                            containerColor = Color.White,
                            contentColor = Color(0xFF3B82F6),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            allCategories.forEach { cat ->
                                val isSelected = currentSelectedCategory == cat
                                Tab(
                                    selected = isSelected,
                                    onClick = { selectedCategory = cat },
                                    text = { Text(cat, fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Bold) }
                                )
                            }
                        }
                    } else {
                        ScrollableTabRow(
                            selectedTabIndex = allCategories.indexOf(currentSelectedCategory).coerceAtLeast(0),
                            containerColor = Color.White,
                            contentColor = Color(0xFF3B82F6),
                            edgePadding = 0.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            allCategories.forEach { cat ->
                                val isSelected = currentSelectedCategory == cat
                                Tab(
                                    selected = isSelected,
                                    onClick = { selectedCategory = cat },
                                    text = { Text(cat, fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Bold) }
                                )
                            }
                        }
                    }
                }

                if (isLoading) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Color(0xFF3B82F6))
                    }
                }
                else if (finalTasks.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("אין משימות בקטגוריה זו!", color = Color.Gray, fontSize = 16.sp)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        contentPadding = PaddingValues(top = 8.dp, bottom = 80.dp)
                    ) {
                        items(finalTasks, key = { it.id }) { task ->
                            // מנהל יכול הכל, משתמש רגיל יכול רק במשימות שהוא יצר אישית
                            val canConfigure = isManager || task.createdBy == currentUserName
                            
                            TaskCard(
                                task = task,
                                canConfigure = canConfigure,
                                onDelete = { 
                                    if(canConfigure) db.collection("tasks").document(task.id).delete()
                                },
                                onEdit = { 
                                    if(canConfigure) {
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
                                    if(canConfigure) db.collection("tasks").document(task.id).update("isUrgent", !task.isUrgent)
                                }
                            )
                        }
                    }
                }
            } // End Box wrapping Content Tasks

            // דיאלוג לשינוי שם הפרופיל (כולל עדכון במשימות קיימות)
            if (showProfileDialog) {
                var newName by remember { mutableStateOf(currentUserName) }
                var isUpdating by remember { mutableStateOf(false) }
                AlertDialog(
                    onDismissRequest = { if(!isUpdating) showProfileDialog = false },
                    title = { Text("שינוי שם פרופיל", fontWeight = FontWeight.Bold) },
                    text = {
                        Column {
                            Text("איך תרצה שיקראו לך במערכת? (לשם זה ישויכו משימות חדשות):")
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(
                                value = newName,
                                onValueChange = { newName = it },
                                label = { Text("שם תצוגה") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    },
                    confirmButton = {
                        TextButton(
                            enabled = !isUpdating,
                            onClick = {
                                if (newName.isNotBlank() && newName != currentUserName) {
                                    isUpdating = true
                                    val updatedName = newName.trim()
                                    val oldName = currentUserName
                                    
                                    auth.currentUser?.updateProfile(
                                        UserProfileChangeRequest.Builder().setDisplayName(updatedName).build()
                                    )?.addOnSuccessListener {
                                        // עכשיו נעדכן את כל המשימות שבהן שמו הקודם הופיע (גם באלה ששויכו לו וגם בשל היוצר)
                                        db.collection("tasks").get().addOnSuccessListener { snaps ->
                                            db.runBatch { batch ->
                                                for (doc in snaps.documents) {
                                                    var needsUpdate = false
                                                    val assignedTo = doc.get("assignedTo") as? List<*> ?: emptyList<Any>()
                                                    val stringAssignedTo = assignedTo.mapNotNull { it as? String }
                                                    val createdBy = doc.getString("createdBy") ?: ""
                                                    
                                                    var newAssignedTo = stringAssignedTo
                                                    if (stringAssignedTo.contains(oldName)) {
                                                        newAssignedTo = stringAssignedTo.map { if (it == oldName) updatedName else it }
                                                        needsUpdate = true
                                                    }
                                                    
                                                    var newCreatedBy = createdBy
                                                    if (createdBy == oldName) {
                                                        newCreatedBy = updatedName
                                                        needsUpdate = true
                                                    }
                                                    
                                                    if (needsUpdate) {
                                                        batch.update(doc.reference, "assignedTo", newAssignedTo)
                                                        batch.update(doc.reference, "createdBy", newCreatedBy)
                                                    }
                                                }
                                            }.addOnCompleteListener {
                                                currentUserName = updatedName
                                                isUpdating = false
                                                showProfileDialog = false
                                                Toast.makeText(context, "השם עודכן בהצלחה בכל המערכת!", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }?.addOnFailureListener {
                                        isUpdating = false
                                        Toast.makeText(context, "שגיאה באבטחה - אנא התנתק והתחבר כדי לשנות שם", Toast.LENGTH_LONG).show()
                                    }
                                } else {
                                    showProfileDialog = false
                                }
                            }
                        ) { Text(if(isUpdating) "מעדכן..." else "שמור") }
                    },
                    dismissButton = {
                        TextButton(onClick = { if(!isUpdating) showProfileDialog = false }) { Text("ביטול") }
                    }
                )
            }

            if (showManageEmployeesDialog) {
                var employeesList by remember { mutableStateOf<List<Employee>>(emptyList()) }
                
                LaunchedEffect(Unit) {
                    db.collection("users").addSnapshotListener { snaps, _ ->
                        if (snaps != null) {
                            employeesList = snaps.documents.map {
                                Employee(it.id, it.getString("name") ?: "(ללא שם)", it.getString("email") ?: "")
                            }
                        }
                    }
                }

                AlertDialog(
                    onDismissRequest = { showManageEmployeesDialog = false },
                    title = { Text("ניהול עובדים באפליקציה", fontWeight = FontWeight.Bold) },
                    text = {
                        Column(modifier = Modifier.fillMaxWidth().heightIn(max = 400.dp)) {
                            Text("רשימת כל העובדים המורשים להשתמש במערכת כרגע:", fontSize = 14.sp, color = Color.Gray)
                            Spacer(modifier = Modifier.height(12.dp))
                            
                            LazyColumn {
                                items(employeesList, key = { it.uid }) { emp ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(emp.name, fontWeight = FontWeight.Bold)
                                            Text(emp.email, fontSize = 12.sp, color = Color.Gray)
                                        }
                                        // מחיקת עובד (מונעת גם מעצמו אם הוא מנסה למחוק את עצמו בטעות)
                                        if (emp.uid != auth.currentUser?.uid) {
                                            IconButton(
                                                onClick = {
                                                    db.collection("users").document(emp.uid).delete()
                                                    Toast.makeText(context, "החשבון נמחק בהצלחה!", Toast.LENGTH_SHORT).show()
                                                }
                                            ) {
                                                Icon(Icons.Default.Delete, contentDescription = "מחיקת חשבון", tint = Color.Red)
                                            }
                                        }
                                    }
                                    HorizontalDivider(color = Color(0xFFF1F5F9))
                                }
                            }
                            
                            Spacer(modifier = Modifier.height(16.dp))
                            Text("הוספת מנהלי מערכת:", fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(8.dp))
                            var newManagerEmail by remember { mutableStateOf("") }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(
                                    value = newManagerEmail,
                                    onValueChange = { newManagerEmail = it },
                                    label = { Text("אימייל מנהל") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f).height(60.dp)
                                )
                                IconButton(onClick = {
                                    if(newManagerEmail.isNotBlank()) {
                                        val updatedList = (adminEmails + newManagerEmail.trim().lowercase()).distinct()
                                        db.collection("settings").document("admins").set(mapOf("emails" to updatedList))
                                        newManagerEmail = ""
                                        Toast.makeText(context, "הרשאת מנהל ניתנה!", Toast.LENGTH_SHORT).show()
                                    }
                                }) { Icon(Icons.Default.Add, contentDescription = "הוסף", tint = Color(0xFF3B82F6)) }
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { showManageEmployeesDialog = false }) { Text("סגור חלונית") }
                    }
                )
            }

            if (showAddDialog) {
                AddTaskDialog(
                    taskToEdit = taskToEdit,
                    isManager = isManager,
                    currentUserName = currentUserName,
                    onDismiss = { 
                        showAddDialog = false
                        taskToEdit = null
                    },
                    onSave = { title, desc, assignedTo, category, deadline, isPrivate ->
                        val finalId = taskToEdit?.id ?: UUID.randomUUID().toString()
                        
                        val newTask = Task(
                            id = finalId,
                            title = title,
                            description = desc,
                            assignedTo = assignedTo,
                            category = category.ifBlank { "עבודה" },
                            createdBy = currentUserName,
                            deadline = deadline,
                            isUrgent = taskToEdit?.isUrgent ?: false,
                            status = taskToEdit?.status ?: TaskStatus.NOT_STARTED,
                            isPrivate = isPrivate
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
    canConfigure: Boolean,
    onDelete: () -> Unit,
    onEdit: () -> Unit,
    onStatusToggle: () -> Unit, 
    onUrgentToggle: () -> Unit
) {
    val cardBackgroundColor = if (task.isUrgent) Color(0xFFFEF2F2) else Color.White
    val cardBorder = if (task.isUrgent) BorderStroke(1.5.dp, Color(0xFFEF4444)) else null

    Card(
        modifier = Modifier.fillMaxWidth().clickable(enabled = canConfigure) { onEdit() },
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
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = task.title,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 19.sp,
                            color = Color(0xFF0F172A),
                            textAlign = TextAlign.Start
                        )
                        if (task.isPrivate) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.Default.VisibilityOff,
                                contentDescription = "משימה פרטית",
                                tint = Color.Gray,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    
                    StatusBadge(status = task.status, onClick = onStatusToggle)
                }
                
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (canConfigure || task.isUrgent) {
                        IconButton(onClick = onUrgentToggle, enabled = canConfigure) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = "סמן כדחוף",
                                tint = if (task.isUrgent) Color(0xFFEF4444) else Color(0xFFCBD5E1)
                            )
                        }
                    }
                    
                    if (canConfigure) {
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
            Spacer(modifier = Modifier.height(8.dp))
            
            // תגית קטגוריה וטעימות
            Box(modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(Color(0xFFF1F5F9)).padding(horizontal = 8.dp, vertical = 4.dp)) {
                 Text(text = "קטגוריה: ${task.category}", fontSize = 11.sp, color = Color.DarkGray, fontWeight = FontWeight.Bold)
            }
            
            Spacer(modifier = Modifier.height(8.dp))
            
            Text(
                text = task.description,
                fontSize = 17.sp,
                color = Color(0xFF1E293B),
                lineHeight = 26.sp,
                fontWeight = FontWeight.Medium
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
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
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
    isManager: Boolean,
    currentUserName: String,
    onDismiss: () -> Unit, 
    onSave: (title: String, desc: String, assignedTo: List<String>, category: String, deadline: LocalDate?, isPrivate: Boolean) -> Unit
) {
    var title by remember { mutableStateOf(taskToEdit?.title ?: "") }
    var description by remember { mutableStateOf(taskToEdit?.description ?: "") }
    var assignedToText by remember { mutableStateOf(taskToEdit?.assignedTo?.joinToString(", ") ?: if(!isManager) currentUserName else "") }
    // שינוי בחירת הקטגוריה המוגדרת מראש לאפס
    var category by remember { mutableStateOf(taskToEdit?.category?.let { if(it=="כללי") "" else it } ?: "") }
    var selectedDate by remember { mutableStateOf<LocalDate?>(taskToEdit?.deadline) }
    var isPrivateTask by remember { mutableStateOf(taskToEdit?.isPrivate ?: false) }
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
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                item {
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
                        value = category,
                        onValueChange = { category = it },
                        label = { Text("קטגוריה (לדוגמה: עבודה / בית)", color = Color.DarkGray) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true,
                        colors = customTextFieldColors
                    )

                    Spacer(modifier = Modifier.height(12.dp))
                    
                    if (isManager) {
                        OutlinedTextField(
                            value = assignedToText,
                            onValueChange = { assignedToText = it },
                            label = { Text("עובדים (הפרד בפסיק)", color = Color.DarkGray) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            singleLine = true,
                            colors = customTextFieldColors
                        )
                    } else {
                        // משתמש רגיל תמיד רואה שזה לעצמו
                        OutlinedTextField(
                            value = assignedToText,
                            onValueChange = { },
                            enabled = false,
                            label = { Text("משויך ל", color = Color.DarkGray) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = customTextFieldColors
                        )
                    }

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

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = isPrivateTask,
                            onCheckedChange = { isPrivateTask = it },
                            colors = CheckboxDefaults.colors(checkedColor = Color(0xFF3B82F6))
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(imageVector = Icons.Default.VisibilityOff, contentDescription = "פרטי", tint = Color.Gray)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("משימה פרטית (גלויה רק לי)", color = Color.DarkGray, fontWeight = FontWeight.Medium)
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
                                    val assignedList = assignedToText.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                                    onSave(title, description, assignedList, category, selectedDate, isPrivateTask)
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
}
