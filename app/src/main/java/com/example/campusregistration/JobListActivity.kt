package com.example.campusregistration

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.campusregistration.data.ApiClient
import com.example.campusregistration.data.ApiResult
import com.example.campusregistration.data.PrintRequest
import com.example.campusregistration.data.SessionManager
import com.example.campusregistration.data.UserSession
import com.example.campusregistration.ui.ErrorBanner
import com.example.campusregistration.ui.StatusChip
import com.example.campusregistration.ui.theme.CAMPUSREGISTRATIONTheme
import com.example.campusregistration.ui.theme.CancelledFg
import com.example.campusregistration.ui.theme.ReadyFg
import kotlinx.coroutines.launch

class JobListActivity : ComponentActivity() {
    private var resumeRefreshTick by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val user = SessionManager(this).getUser()
        if (user == null) {
            finish()
            return
        }

        val listMode = intent.getStringExtra(EXTRA_LIST_MODE) ?: MODE_STAFF_JOBS

        setContent {
            CAMPUSREGISTRATIONTheme {
                JobListScreen(
                    user = user,
                    listMode = listMode,
                    resumeRefreshTick = resumeRefreshTick,
                    onBack = { finish() },
                    onOpenPdf = { req ->
                        val intent = Intent(this, PdfViewerActivity::class.java).apply {
                            putExtra(PdfViewerActivity.EXTRA_REQUEST_ID, req.requestId)
                            putExtra(PdfViewerActivity.EXTRA_DOCUMENT_TITLE, req.documentTitle)
                        }
                        startActivity(intent)
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        resumeRefreshTick++
    }

    companion object {
        const val EXTRA_LIST_MODE = "extra_list_mode"
        const val MODE_STAFF_JOBS = "staff_jobs"
        const val MODE_OPERATOR_ACTIVE = "operator_active"
        const val MODE_OPERATOR_CANCELLED = "operator_cancelled"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun JobListScreen(
    user: UserSession,
    listMode: String,
    resumeRefreshTick: Int,
    onBack: () -> Unit,
    onOpenPdf: (PrintRequest) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val isCancelledHistory = listMode == JobListActivity.MODE_OPERATOR_CANCELLED || listMode == "status_cancelled"
    val statusFilter = listMode.removePrefix("status_").takeIf { listMode.startsWith("status_") }
    val isOperatorActive = user.isPrintOperator && !isCancelledHistory
    val isStaffView = user.isStaffRequester
    val apiView = when {
        isCancelledHistory -> "cancelled"
        statusFilter != null -> statusFilter
        else -> "active"
    }

    var jobs by remember { mutableStateOf<List<PrintRequest>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var actionInProgressId by remember { mutableStateOf<Int?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var isConnectionError by remember { mutableStateOf(false) }

    var pendingCancelTarget by remember { mutableStateOf<PrintRequest?>(null) }

    fun loadJobs() {
        isLoading = true
        errorMsg = null
        isConnectionError = false
        scope.launch {
            when (val res = ApiClient.getRequests(user.userId, apiView)) {
                is ApiResult.Success -> {
                    jobs = res.data.requests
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

    val formLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        loadJobs()
    }

    LaunchedEffect(resumeRefreshTick) {
        loadJobs()
    }

    fun confirmCancel(req: PrintRequest) {
        actionInProgressId = req.requestId
        errorMsg = null
        isConnectionError = false
        scope.launch {
            when (val res = ApiClient.cancelRequest(user.userId, req.requestId)) {
                is ApiResult.Success -> {
                    actionInProgressId = null
                    Toast.makeText(context, "Job cancelled and moved to history.", Toast.LENGTH_SHORT).show()
                    loadJobs()
                }
                is ApiResult.Error -> {
                    actionInProgressId = null
                    errorMsg = res.message
                    isConnectionError = res.isConnectionError
                }
            }
        }
    }

    fun advanceStatus(req: PrintRequest, nextStatus: String) {
        actionInProgressId = req.requestId
        errorMsg = null
        isConnectionError = false
        scope.launch {
            when (val res = ApiClient.updateStatus(user.userId, req.requestId, nextStatus)) {
                is ApiResult.Success -> {
                    actionInProgressId = null
                    val label = if (nextStatus == "in_progress") "In Progress" else "Ready"
                    Toast.makeText(context, "Job moved to $label.", Toast.LENGTH_SHORT).show()
                    loadJobs()
                }
                is ApiResult.Error -> {
                    actionInProgressId = null
                    errorMsg = res.message
                    isConnectionError = res.isConnectionError
                }
            }
        }
    }

    if (pendingCancelTarget != null) {
        val target = pendingCancelTarget!!
        AlertDialog(
            onDismissRequest = { pendingCancelTarget = null },
            title = { Text("Cancel Print Job?") },
            text = {
                Text(
                    "Are you sure you want to cancel \"${target.documentTitle}\"? " +
                        "The job will be removed from your active list and kept in the operator's cancelled history."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingCancelTarget = null
                        confirmCancel(target)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CancelledFg)
                ) {
                    Text("Yes, Cancel Job")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingCancelTarget = null }) {
                    Text("Keep Job")
                }
            }
        )
    }

    val screenTitle = when (listMode) {
        JobListActivity.MODE_OPERATOR_ACTIVE -> "Active Print Jobs"
        JobListActivity.MODE_OPERATOR_CANCELLED, "status_cancelled" -> "Cancelled Jobs"
        "status_pending" -> "Pending Jobs"
        "status_in_progress" -> "In Progress Jobs"
        "status_ready" -> "Ready Jobs"
        else -> "My Print Jobs"
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(screenTitle) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary
                ),
                navigationIcon = {
                    TextButton(onClick = onBack) {
                        Text("←", color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.titleLarge)
                    }
                },
                actions = {
                    TextButton(onClick = { loadJobs() }) {
                        Text("↻", color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.titleLarge)
                    }
                }
            )
        },
        floatingActionButton = {
            if (!isCancelledHistory) {
                FloatingActionButton(
                    onClick = {
                        val intent = Intent(context, SubmitEditJobActivity::class.java).apply {
                            putExtra(
                                SubmitEditJobActivity.EXTRA_MODE,
                                if (isOperatorActive) SubmitEditJobActivity.MODE_OPERATOR_REGISTER
                                else SubmitEditJobActivity.MODE_SUBMIT
                            )
                        }
                        formLauncher.launch(intent)
                    }
                ) {
                    Text(
                        text = "+ New",
                        modifier = Modifier.padding(horizontal = 12.dp),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (isLoading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (errorMsg != null) {
                    item {
                        ErrorBanner(
                            message = errorMsg!!,
                            isConnectionError = isConnectionError,
                            onRetry = { loadJobs() }
                        )
                    }
                }

                if (!isLoading && errorMsg == null && jobs.isEmpty()) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = if (isCancelledHistory) "No cancelled jobs in history." else "No active print jobs found.",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = if (isCancelledHistory) {
                                        "Jobs cancelled by staff requesters will appear here with their retained PDF."
                                    } else {
                                        "Tap + New or Refresh to check for submitted print jobs."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                items(jobs, key = { it.requestId }) { req ->
                    JobCard(
                        request = req,
                        showRequesterName = isOperatorActive || isCancelledHistory,
                        isStaffView = isStaffView,
                        isOperatorActive = isOperatorActive,
                        isBusy = actionInProgressId == req.requestId,
                        onOpenPdf = { onOpenPdf(req) },
                        onEdit = {
                            val intent = Intent(context, SubmitEditJobActivity::class.java).apply {
                                putExtra(SubmitEditJobActivity.EXTRA_MODE, SubmitEditJobActivity.MODE_EDIT)
                                putExtra(SubmitEditJobActivity.EXTRA_REQUEST, req)
                            }
                            formLauncher.launch(intent)
                        },
                        onRequestCancel = { pendingCancelTarget = req },
                        onAdvanceStatus = { nextStatus -> advanceStatus(req, nextStatus) }
                    )
                }

                item { Spacer(modifier = Modifier.height(72.dp)) }
            }
        }
    }
}

@Composable
private fun JobCard(
    request: PrintRequest,
    showRequesterName: Boolean,
    isStaffView: Boolean,
    isOperatorActive: Boolean,
    isBusy: Boolean,
    onOpenPdf: () -> Unit,
    onEdit: () -> Unit,
    onRequestCancel: () -> Unit,
    onAdvanceStatus: (String) -> Unit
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = request.documentTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                )
                StatusChip(request)
            }

            if (showRequesterName) {
                Text(
                    text = "Requester: ${request.requesterName} (@${request.requesterUsername})",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Text(
                text = "Job #${request.requestId} • ${request.pageCount} pages • ${request.copies} copies • ${request.printModeLabel}",
                style = MaterialTheme.typography.bodyMedium
            )

            Text(
                text = "PDF: ${request.filePath}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text(
                text = "Submitted: ${request.createdAt}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (request.isCancelled && !request.deletedAt.isNullOrBlank()) {
                Text(
                    text = "Cancelled at: ${request.deletedAt}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = CancelledFg
                )
            }

            // Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenPdf,
                    enabled = !isBusy
                ) {
                    Text("Open PDF")
                }

                if (isStaffView && request.isPending) {
                    OutlinedButton(
                        onClick = onEdit,
                        enabled = !isBusy
                    ) {
                        Text("Edit")
                    }
                    OutlinedButton(
                        onClick = onRequestCancel,
                        enabled = !isBusy,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = CancelledFg)
                    ) {
                        Text("Cancel")
                    }
                }

                if (isOperatorActive && !request.isCancelled) {
                    when {
                        request.isPending -> {
                            Button(
                                onClick = { onAdvanceStatus("in_progress") },
                                enabled = !isBusy,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Start (In Progress)")
                            }
                        }
                        request.isInProgress -> {
                            Button(
                                onClick = { onAdvanceStatus("ready") },
                                enabled = !isBusy,
                                colors = ButtonDefaults.buttonColors(containerColor = ReadyFg),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Mark Ready")
                            }
                        }
                    }
                }
            }
        }
    }
}
