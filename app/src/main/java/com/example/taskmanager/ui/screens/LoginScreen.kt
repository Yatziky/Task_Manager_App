package com.example.taskmanager.ui.screens

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.taskmanager.R
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.UserProfileChangeRequest

@Composable
fun LoginScreen(onLoginSuccess: () -> Unit) {
    var isRegisterMode by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var fullName by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    
    val context = LocalContext.current
    val auth = FirebaseAuth.getInstance()

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFFF8FAFC)),
            contentAlignment = Alignment.Center
        ) {
            ElevatedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                shape = RoundedCornerShape(24.dp),
                elevation = CardDefaults.elevatedCardElevation(12.dp),
                colors = CardDefaults.elevatedCardColors(containerColor = Color.White)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // כותרת בהתאם למצב
                    Text(
                        text = if (isRegisterMode) "הצטרפות למערכת" else "התחברות למערכת",
                        fontSize = 24.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF1E3A8A)
                    )
                    
                    Spacer(modifier = Modifier.height(8.dp))
                    
                    Text(
                        text = if (isRegisterMode) "הרשם עם הדוא\"ל והשם המלא שלך" else "הכנס דוא\"ל וסיסמה כדי להמשיך",
                        fontSize = 14.sp,
                        color = Color.Gray
                    )
                    
                    Spacer(modifier = Modifier.height(24.dp))

                    val textFieldColors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.Black,
                        unfocusedTextColor = Color.Black,
                        focusedBorderColor = Color(0xFF3B82F6),
                        unfocusedBorderColor = Color.LightGray
                    )

                    if (isRegisterMode) {
                        OutlinedTextField(
                            value = fullName,
                            onValueChange = { fullName = it },
                            label = { Text("שם מלא (יוצג לעובדים)") },
                            leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = textFieldColors
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                    }

                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text("דואר אלקטרוני") },
                        leadingIcon = { Icon(Icons.Default.Email, contentDescription = null) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = textFieldColors
                    )
                    
                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("סיסמה (לפחות 6 תווים)") },
                        leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = textFieldColors
                    )

                    Spacer(modifier = Modifier.height(24.dp))

                    if (isLoading) {
                        CircularProgressIndicator(color = Color(0xFF3B82F6))
                    } else {
                        Button(
                            onClick = {
                                if (email.isBlank() || password.isBlank() || (isRegisterMode && fullName.isBlank())) {
                                    Toast.makeText(context, "נא למלא את כל השדות", Toast.LENGTH_SHORT).show()
                                    return@Button
                                }
                                isLoading = true
                                
                                if (isRegisterMode) {
                                    auth.createUserWithEmailAndPassword(email, password)
                                        .addOnCompleteListener { task ->
                                            if (task.isSuccessful) {
                                                val user = auth.currentUser
                                                val profileUpdates = UserProfileChangeRequest.Builder()
                                                    .setDisplayName(fullName)
                                                    .build()
                                                user?.updateProfile(profileUpdates)?.addOnCompleteListener {
                                                    // יצירת תיעוד במסד הנתונים כדי שמנהלים יוכלו לראות ולנהל משתמשים
                                                    val userMap = mapOf(
                                                        "uid" to user.uid,
                                                        "email" to email,
                                                        "name" to fullName,
                                                        "isApproved" to true,
                                                        "createdAt" to System.currentTimeMillis()
                                                    )
                                                    com.google.firebase.firestore.FirebaseFirestore.getInstance()
                                                        .collection("users").document(user.uid).set(userMap)
                                                        .addOnCompleteListener {
                                                            isLoading = false
                                                            onLoginSuccess()
                                                        }
                                                }
                                            } else {
                                                isLoading = false
                                                Toast.makeText(context, "שגיאה ביצירת חשבון: ${task.exception?.message}", Toast.LENGTH_LONG).show()
                                            }
                                        }
                                } else {
                                    auth.signInWithEmailAndPassword(email, password)
                                        .addOnCompleteListener { task ->
                                            if (task.isSuccessful) {
                                                val uid = task.result?.user?.uid
                                                if (uid != null) {
                                                    com.google.firebase.firestore.FirebaseFirestore.getInstance()
                                                        .collection("users").document(uid).get()
                                                        .addOnSuccessListener { doc ->
                                                            if (doc.exists() && doc.getBoolean("isApproved") == false) {
                                                                auth.signOut()
                                                                isLoading = false
                                                                Toast.makeText(context, "הגישה נחסמה. מנהל המערכת השהה את המשתמש שלך.", Toast.LENGTH_LONG).show()
                                                            } else {
                                                                isLoading = false
                                                                onLoginSuccess()
                                                            }
                                                        }.addOnFailureListener {
                                                            isLoading = false
                                                            onLoginSuccess() // fallback
                                                        }
                                                } else {
                                                    isLoading = false
                                                    onLoginSuccess()
                                                }
                                            } else {
                                                isLoading = false
                                                Toast.makeText(context, "דוא\"ל או סיסמה שגויים", Toast.LENGTH_LONG).show()
                                            }
                                        }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF3B82F6))
                        ) {
                            Text(
                                text = if (isRegisterMode) "צור חשבון" else "התחבר",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    if (!isRegisterMode) {
                        Text(
                            text = "שכחת סיסמה? שחזר כאן",
                            color = Color(0xFF64748B),
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clickable {
                                    if (email.isBlank()) {
                                        Toast.makeText(context, "נא להקליד אימייל קודם כדי לשחזר סיסמה", Toast.LENGTH_SHORT).show()
                                    } else {
                                        auth.sendPasswordResetEmail(email)
                                            .addOnCompleteListener { task ->
                                                if (task.isSuccessful) {
                                                    Toast.makeText(context, "אימייל לאיפוס סיסמה נשלח בהצלחה!", Toast.LENGTH_LONG).show()
                                                } else {
                                                    Toast.makeText(context, "שגיאה שליחה: ${task.exception?.message}", Toast.LENGTH_LONG).show()
                                                }
                                            }
                                    }
                                }
                                .padding(8.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }

                    Text(
                        text = if (isRegisterMode) "כבר יש לך חשבון? התחבר כאן" else "אין לך חשבון? הרשם כאן",
                        color = Color(0xFF3B82F6),
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clickable { isRegisterMode = !isRegisterMode }
                            .padding(8.dp)
                    )
                }
            }
        }
    }
}
