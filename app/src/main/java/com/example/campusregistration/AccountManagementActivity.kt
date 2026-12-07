package com.example.campusregistration

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.campusregistration.data.ApiClient
import com.example.campusregistration.data.ApiResult
import com.example.campusregistration.data.SessionManager
import com.example.campusregistration.ui.theme.CAMPUSREGISTRATIONTheme
import kotlinx.coroutines.launch

class AccountManagementActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val operator = SessionManager(this).getUser()
        if (operator?.isPrintOperator != true) { finish(); return }
        setContent {
            CAMPUSREGISTRATIONTheme {
                AccountManagementScreen(operator.userId, onBack = { finish() })
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AccountManagementScreen(operatorId: Int, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var createMode by remember { mutableStateOf(true) }
    var fullName by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var role by remember { mutableStateOf("staff_requester") }
    var isLoading by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }

    fun submit() {
        if (username.trim().length < 3 || password.length < 8 || (createMode && fullName.trim().isEmpty())) {
            feedback = if (createMode) "Enter a name, username (at least 3 characters), and password (at least 8 characters)." else "Enter a username and new password (at least 8 characters)."
            isError = true
            return
        }
        isLoading = true
        feedback = null
        scope.launch {
            when (val result = ApiClient.manageAccount(
                operatorId = operatorId,
                action = if (createMode) "create" else "reset_password",
                fullName = fullName.trim(),
                username = username.trim(),
                password = password,
                role = role
            )) {
                is ApiResult.Success -> {
                    feedback = result.data
                    isError = false
                    if (createMode) { fullName = ""; username = ""; password = "" }
                }
                is ApiResult.Error -> { feedback = result.message; isError = true }
            }
            isLoading = false
        }
    }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text("Manage Accounts") },
            navigationIcon = { TextButton(onClick = onBack) { Text("←", style = MaterialTheme.typography.titleLarge) } }
        )
    }) { insets ->
        Column(
            modifier = Modifier.fillMaxSize().padding(insets).verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("Create accounts and help staff regain access.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (createMode) Button(onClick = { createMode = true }) { Text("New account") }
                else OutlinedButton(onClick = { createMode = true }) { Text("New account") }
                if (!createMode) Button(onClick = { createMode = false }) { Text("Reset password") }
                else OutlinedButton(onClick = { createMode = false }) { Text("Reset password") }
            }
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(if (createMode) "Create a team account" else "Reset a password", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    if (createMode) {
                        OutlinedTextField(fullName, { fullName = it }, label = { Text("Full name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                    OutlinedTextField(username, { username = it }, label = { Text("Username") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(password, { password = it }, label = { Text(if (createMode) "Temporary password (8+ characters)" else "New password (8+ characters)") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
                    if (createMode) {
                        Text("Account type", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (role == "staff_requester") Button(onClick = { role = "staff_requester" }) { Text("Staff") }
                            else OutlinedButton(onClick = { role = "staff_requester" }) { Text("Staff") }
                            if (role == "print_operator") Button(onClick = { role = "print_operator" }) { Text("Operator") }
                            else OutlinedButton(onClick = { role = "print_operator" }) { Text("Operator") }
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Button(onClick = ::submit, enabled = !isLoading, modifier = Modifier.fillMaxWidth()) {
                        Text(if (isLoading) "Please wait…" else if (createMode) "Create account" else "Update password")
                    }
                    feedback?.let { Text(it, color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary) }
                }
            }
        }
    }
}
