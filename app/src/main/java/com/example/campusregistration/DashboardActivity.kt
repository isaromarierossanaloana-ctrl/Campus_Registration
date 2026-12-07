package com.example.campusregistration

import android.content.Intent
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.campusregistration.data.ApiClient
import com.example.campusregistration.data.ApiResult
import com.example.campusregistration.data.JobSummary
import com.example.campusregistration.data.SessionManager
import com.example.campusregistration.data.UserSession
import com.example.campusregistration.ui.ErrorBanner
import com.example.campusregistration.ui.theme.CAMPUSREGISTRATIONTheme
import com.example.campusregistration.ui.theme.CancelledBg
import com.example.campusregistration.ui.theme.CancelledFg
import com.example.campusregistration.ui.theme.InProgressBg
import com.example.campusregistration.ui.theme.InProgressFg
import com.example.campusregistration.ui.theme.PendingBg
import com.example.campusregistration.ui.theme.PendingFg
import com.example.campusregistration.ui.theme.ReadyBg
import com.example.campusregistration.ui.theme.ReadyFg
import kotlinx.coroutines.launch

class DashboardActivity : ComponentActivity() {
    private var refreshTick by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val sessionManager = SessionManager(this)
        val user = sessionManager.getUser()
        if (user == null) {
            signOutAndGoToLogin(sessionManager)
            return
        }

        setContent {
            CAMPUSREGISTRATIONTheme {
                DashboardScreen(
                    user = user,
                    refreshTrigger = refreshTick,
                    onSubmitNewJob = {
                        val intent = Intent(this, SubmitEditJobActivity::class.java).apply {
                            putExtra(SubmitEditJobActivity.EXTRA_MODE, SubmitEditJobActivity.MODE_SUBMIT)
                        }
                        startActivity(intent)
                    },
                    onOpenStaffJobs = {
                        val intent = Intent(this, JobListActivity::class.java).apply {
                            putExtra(JobListActivity.EXTRA_LIST_MODE, JobListActivity.MODE_STAFF_JOBS)
                        }
                        startActivity(intent)
                    },
                    onOpenOperatorActive = {
                        val intent = Intent(this, JobListActivity::class.java).apply {
                            putExtra(JobListActivity.EXTRA_LIST_MODE, JobListActivity.MODE_OPERATOR_ACTIVE)
                        }
                        startActivity(intent)
                    },
                    onOpenOperatorCancelled = {
                        val intent = Intent(this, JobListActivity::class.java).apply {
                            putExtra(JobListActivity.EXTRA_LIST_MODE, JobListActivity.MODE_OPERATOR_CANCELLED)
                        }
                        startActivity(intent)
                    },
                    onOperatorRegisterRequest = {
                        val intent = Intent(this, SubmitEditJobActivity::class.java).apply {
                            putExtra(SubmitEditJobActivity.EXTRA_MODE, SubmitEditJobActivity.MODE_OPERATOR_REGISTER)
                        }
                        startActivity(intent)
                    },
                    onOpenStatus = { status ->
                        val intent = Intent(this, JobListActivity::class.java).apply {
                            putExtra(JobListActivity.EXTRA_LIST_MODE, "status_$status")
                        }
                        startActivity(intent)
                    },
                    onManageAccounts = {
                        startActivity(Intent(this, AccountManagementActivity::class.java))
                    },
                    onSignOut = {
                        signOutAndGoToLogin(sessionManager)
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshTick++
    }

    private fun signOutAndGoToLogin(sessionManager: SessionManager) {
        sessionManager.clear()
        val intent = Intent(this, LoginActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        startActivity(intent)
        finish()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DashboardScreen(
    user: UserSession,
    refreshTrigger: Int,
    onSubmitNewJob: () -> Unit,
    onOpenStaffJobs: () -> Unit,
    onOpenOperatorActive: () -> Unit,
    onOpenOperatorCancelled: () -> Unit,
    onOperatorRegisterRequest: () -> Unit,
    onOpenStatus: (String) -> Unit,
    onManageAccounts: () -> Unit,
    onSignOut: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var summary by remember { mutableStateOf(JobSummary()) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var isConnectionError by remember { mutableStateOf(false) }

    fun loadSummary() {
        isLoading = true
        errorMsg = null
        isConnectionError = false
        scope.launch {
            when (val res = ApiClient.getRequests(user.userId, "active")) {
                is ApiResult.Success -> {
                    summary = res.data.summary
                    isLoading = false
                }
                is ApiResult.Error -> {
                    isLoading = false
                    errorMsg = res.message
                    isConnectionError = res.isConnectionError
                }
            }
        }
    }

    androidx.compose.runtime.LaunchedEffect(refreshTrigger) {
        loadSummary()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Campus Print Centre", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text("${user.fullName}  ·  ${user.roleDisplayName}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.82f))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    actionIconContentColor = MaterialTheme.colorScheme.onPrimary
                ),
                actions = {
                    TextButton(onClick = { loadSummary() }) {
                        Text("↻", color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.titleLarge)
                    }
                    TextButton(onClick = onSignOut) {
                        Text("⇥", color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.titleLarge)
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (isLoading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            // User Identity Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Welcome, ${user.fullName}",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = user.roleDisplayName,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Text(
                            text = "@${user.username}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (errorMsg != null) {
                ErrorBanner(
                    message = errorMsg!!,
                    isConnectionError = isConnectionError,
                    onRetry = { loadSummary() }
                )
            }

            Text("Job status", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SummaryStatCard("Pending", summary.pending, PendingBg, PendingFg, Modifier.weight(1f)) { onOpenStatus("pending") }
                SummaryStatCard("In Progress", summary.inProgress, InProgressBg, InProgressFg, Modifier.weight(1f)) { onOpenStatus("in_progress") }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SummaryStatCard("Ready", summary.ready, ReadyBg, ReadyFg, Modifier.weight(1f)) { onOpenStatus("ready") }
                SummaryStatCard("Cancelled", summary.cancelled, CancelledBg, CancelledFg, Modifier.weight(1f)) { onOpenStatus("cancelled") }
            }

            Text(
                text = "Available Actions",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            if (user.isStaffRequester) {
                DashboardActionCard(
                    title = "Submit Print Job",
                    description = "Enter document title, page count, copies, print mode, and upload a PDF.",
                    buttonLabel = "Submit New Job",
                    isPrimary = true,
                    onClick = onSubmitNewJob
                )
                DashboardActionCard(
                    title = "My Print Jobs",
                    description = "Track job status (Pending, In Progress, Ready), view PDF, or edit/cancel pending jobs.",
                    buttonLabel = "View My Jobs",
                    isPrimary = false,
                    onClick = onOpenStaffJobs
                )
            } else if (user.isPrintOperator) {
                DashboardActionCard(
                    title = "Staff accounts",
                    description = "Create staff and operator accounts, or reset a password for someone who is locked out.",
                    buttonLabel = "Manage Accounts",
                    isPrimary = false,
                    onClick = onManageAccounts
                )
                DashboardActionCard(
                    title = "Active Print Jobs",
                    description = "View active jobs with requester names, open uploaded PDFs, and advance status from Pending -> In Progress -> Ready.",
                    buttonLabel = "Process Active Jobs",
                    isPrimary = true,
                    onClick = onOpenOperatorActive
                )
                DashboardActionCard(
                    title = "Cancelled Jobs History",
                    description = "Review soft-deleted jobs retained in history along with requester info and uploaded PDFs.",
                    buttonLabel = "View Cancelled History",
                    isPrimary = false,
                    onClick = onOpenOperatorCancelled
                )
                DashboardActionCard(
                    title = "Register Staff Request",
                    description = "Register a walk-in print job with PDF and assign it to a Staff Requester.",
                    buttonLabel = "Register Staff Request",
                    isPrimary = false,
                    onClick = onOperatorRegisterRequest
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun SummaryStatCard(
    label: String,
    count: Int,
    bgColor: androidx.compose.ui.graphics.Color,
    fgColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = bgColor),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = fgColor
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = fgColor
            )
        }
    }
}

@Composable
private fun DashboardActionCard(
    title: String,
    description: String,
    buttonLabel: String,
    isPrimary: Boolean,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (isPrimary) {
                Button(
                    onClick = onClick,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(buttonLabel)
                }
            } else {
                OutlinedButton(
                    onClick = onClick,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(buttonLabel)
                }
            }
        }
    }
}
