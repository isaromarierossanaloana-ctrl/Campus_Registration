package com.example.campusregistration

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.campusregistration.data.ApiClient
import com.example.campusregistration.data.ApiResult
import com.example.campusregistration.data.PrintRequest
import com.example.campusregistration.data.SessionManager
import com.example.campusregistration.data.StaffUser
import com.example.campusregistration.data.UserSession
import com.example.campusregistration.ui.ErrorBanner
import com.example.campusregistration.ui.theme.CAMPUSREGISTRATIONTheme
import kotlinx.coroutines.launch

class SubmitEditJobActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val user = SessionManager(this).getUser()
        if (user == null) {
            finish()
            return
        }

        val mode = intent.getStringExtra(EXTRA_MODE) ?: MODE_SUBMIT
        @Suppress("DEPRECATION")
        val existingRequest = intent.getSerializableExtra(EXTRA_REQUEST) as? PrintRequest

        setContent {
            CAMPUSREGISTRATIONTheme {
                SubmitEditJobScreen(
                    user = user,
                    mode = mode,
                    existingRequest = existingRequest,
                    onBack = { finish() },
                    onSaved = { message ->
                        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
                        setResult(RESULT_OK, Intent())
                        finish()
                    }
                )
            }
        }
    }

    companion object {
        const val EXTRA_MODE = "extra_mode"
        const val EXTRA_REQUEST = "extra_request"
        const val MODE_SUBMIT = "submit"
        const val MODE_EDIT = "edit"
        const val MODE_OPERATOR_REGISTER = "operator_register"
    }
}

private data class SelectedPdf(
    val fileName: String,
    val bytes: ByteArray
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SubmitEditJobScreen(
    user: UserSession,
    mode: String,
    existingRequest: PrintRequest?,
    onBack: () -> Unit,
    onSaved: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isEdit = mode == SubmitEditJobActivity.MODE_EDIT && existingRequest != null
    val isOperatorRegister = mode == SubmitEditJobActivity.MODE_OPERATOR_REGISTER

    var documentTitle by remember { mutableStateOf(existingRequest?.documentTitle ?: "") }
    var pageCountText by remember { mutableStateOf(existingRequest?.pageCount?.toString() ?: "") }
    var copiesText by remember { mutableStateOf(existingRequest?.copies?.toString() ?: "1") }
    var printMode by remember { mutableStateOf(existingRequest?.printMode ?: "black_and_white") }
    var selectedPdf by remember { mutableStateOf<SelectedPdf?>(null) }

    var staffUsers by remember { mutableStateOf<List<StaffUser>>(emptyList()) }
    var selectedStaff by remember { mutableStateOf<StaffUser?>(null) }
    var staffDropdownExpanded by remember { mutableStateOf(false) }
    var loadingStaff by remember { mutableStateOf(isOperatorRegister) }

    var titleError by remember { mutableStateOf<String?>(null) }
    var pagesError by remember { mutableStateOf<String?>(null) }
    var copiesError by remember { mutableStateOf<String?>(null) }
    var staffError by remember { mutableStateOf<String?>(null) }
    var pdfError by remember { mutableStateOf<String?>(null) }

    var apiError by remember { mutableStateOf<String?>(null) }
    var isConnectionError by remember { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }
    var uploadProgress by remember { mutableStateOf<Int?>(null) }

    fun loadStaffUsers() {
        loadingStaff = true
        apiError = null
        isConnectionError = false
        scope.launch {
            when (val res = ApiClient.getStaffUsers(user.userId)) {
                is ApiResult.Success -> {
                    staffUsers = res.data
                    if (selectedStaff == null && res.data.isNotEmpty()) {
                        selectedStaff = res.data.first()
                    }
                    loadingStaff = false
                }
                is ApiResult.Error -> {
                    loadingStaff = false
                    apiError = res.message
                    isConnectionError = res.isConnectionError
                }
            }
        }
    }

    LaunchedEffect(isOperatorRegister) {
        if (isOperatorRegister) {
            loadStaffUsers()
        }
    }

    val pdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            var displayName = "document.pdf"
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (cursor.moveToFirst() && nameIndex >= 0) {
                    displayName = cursor.getString(nameIndex) ?: "document.pdf"
                }
            }

            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            if (bytes == null || bytes.isEmpty()) {
                pdfError = "Selected PDF file is empty or unreadable."
                selectedPdf = null
                return@rememberLauncherForActivityResult
            }
            if (bytes.size > 20 * 1024 * 1024) {
                pdfError = "Selected PDF exceeds the 20 MB maximum size."
                selectedPdf = null
                return@rememberLauncherForActivityResult
            }
            val header = String(bytes.take(5).toByteArray(), Charsets.US_ASCII)
            if (header != "%PDF-") {
                pdfError = "Selected file is not a valid PDF document."
                selectedPdf = null
                return@rememberLauncherForActivityResult
            }

            if (!displayName.lowercase().endsWith(".pdf")) {
                displayName = "$displayName.pdf"
            }
            selectedPdf = SelectedPdf(displayName, bytes)
            pdfError = null
        } catch (e: Exception) {
            pdfError = "Could not read selected file: ${e.localizedMessage ?: "unknown error"}"
            selectedPdf = null
        }
    }

    fun submitForm() {
        val cleanTitle = documentTitle.trim()
        val parsedPages = pageCountText.trim().toIntOrNull()
        val parsedCopies = copiesText.trim().toIntOrNull()

        titleError = if (cleanTitle.isEmpty()) "Document title is required" else null
        pagesError = if (parsedPages == null || parsedPages <= 0) "Enter a valid page count (1 or more)" else null
        copiesError = if (parsedCopies == null || parsedCopies <= 0) "Enter a valid copy count (1 or more)" else null
        staffError = if (isOperatorRegister && selectedStaff == null) "Select a staff requester to assign" else null
        pdfError = if (!isEdit && selectedPdf == null) "Please pick a PDF file to upload" else null

        if (titleError != null || pagesError != null || copiesError != null || staffError != null || pdfError != null) {
            return
        }

        apiError = null
        isConnectionError = false
        isSubmitting = true
        uploadProgress = null

        scope.launch {
            val result = if (isEdit) {
                ApiClient.editRequest(
                    userId = user.userId,
                    requestId = existingRequest!!.requestId,
                    documentTitle = cleanTitle,
                    pageCount = parsedPages!!,
                    copies = parsedCopies!!,
                    printMode = printMode,
                    pdfFileName = selectedPdf?.fileName,
                    pdfBytes = selectedPdf?.bytes,
                    onProgress = { pct -> uploadProgress = pct }
                )
            } else {
                val targetRequesterId = if (isOperatorRegister) selectedStaff!!.userId else user.userId
                ApiClient.submitRequest(
                    actorUserId = user.userId,
                    requesterUserId = targetRequesterId,
                    documentTitle = cleanTitle,
                    pageCount = parsedPages!!,
                    copies = parsedCopies!!,
                    printMode = printMode,
                    pdfFileName = selectedPdf!!.fileName,
                    pdfBytes = selectedPdf!!.bytes,
                    onProgress = { pct -> uploadProgress = pct }
                )
            }

            isSubmitting = false
            uploadProgress = null
            when (result) {
                is ApiResult.Success -> {
                    val msg = when {
                        isEdit -> "Pending print job updated."
                        isOperatorRegister -> "Staff print request registered and assigned."
                        else -> "Print job submitted (status: Pending)."
                    }
                    onSaved(msg)
                }
                is ApiResult.Error -> {
                    apiError = result.message
                    isConnectionError = result.isConnectionError
                }
            }
        }
    }

    val screenTitle = when {
        isEdit -> "Edit Pending Job"
        isOperatorRegister -> "Register Staff Request"
        else -> "Submit Print Job"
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
                        Text("Back", color = MaterialTheme.colorScheme.onPrimary)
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (apiError != null) {
                ErrorBanner(
                    message = apiError!!,
                    isConnectionError = isConnectionError,
                    onRetry = if (isConnectionError) {
                        { if (isOperatorRegister && staffUsers.isEmpty()) loadStaffUsers() else submitForm() }
                    } else null
                )
            }

            if (isOperatorRegister) {
                ExposedDropdownMenuBox(
                    expanded = staffDropdownExpanded,
                    onExpandedChange = { if (!loadingStaff) staffDropdownExpanded = !staffDropdownExpanded }
                ) {
                    OutlinedTextField(
                        value = when {
                            loadingStaff -> "Loading staff requesters..."
                            selectedStaff != null -> "${selectedStaff!!.fullName} (@${selectedStaff!!.username})"
                            else -> "Select Staff Requester"
                        },
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Assign to Staff Requester") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = staffDropdownExpanded) },
                        isError = staffError != null,
                        supportingText = staffError?.let { msg -> { Text(msg) } },
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = !loadingStaff)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = staffDropdownExpanded,
                        onDismissRequest = { staffDropdownExpanded = false }
                    ) {
                        staffUsers.forEach { staff ->
                            DropdownMenuItem(
                                text = { Text("${staff.fullName} (@${staff.username})") },
                                onClick = {
                                    selectedStaff = staff
                                    staffError = null
                                    staffDropdownExpanded = false
                                }
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = documentTitle,
                onValueChange = {
                    documentTitle = it
                    if (titleError != null) titleError = null
                },
                label = { Text("Document Title") },
                placeholder = { Text("e.g. Semester Exam Paper") },
                singleLine = true,
                isError = titleError != null,
                supportingText = titleError?.let { msg -> { Text(msg) } },
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = pageCountText,
                    onValueChange = {
                        pageCountText = it.filter { ch -> ch.isDigit() }
                        if (pagesError != null) pagesError = null
                    },
                    label = { Text("Page Count") },
                    placeholder = { Text("e.g. 5") },
                    singleLine = true,
                    isError = pagesError != null,
                    supportingText = pagesError?.let { msg -> { Text(msg) } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )

                OutlinedTextField(
                    value = copiesText,
                    onValueChange = {
                        copiesText = it.filter { ch -> ch.isDigit() }
                        if (copiesError != null) copiesError = null
                    },
                    label = { Text("Copies") },
                    placeholder = { Text("e.g. 2") },
                    singleLine = true,
                    isError = copiesError != null,
                    supportingText = copiesError?.let { msg -> { Text(msg) } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Print Mode",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    FilterChip(
                        selected = printMode == "black_and_white",
                        onClick = { printMode = "black_and_white" },
                        label = { Text("Black & White") }
                    )
                    FilterChip(
                        selected = printMode == "color",
                        onClick = { printMode = "color" },
                        label = { Text("Color") }
                    )
                }
            }

            // PDF Picker Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(
                    1.dp,
                    if (pdfError != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                )
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (isEdit) "PDF Document (Optional Replacement)" else "PDF Document (Required)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )

                    val pdfSummary = when {
                        selectedPdf != null -> {
                            val kb = (selectedPdf!!.bytes.size / 1024.0)
                            "Selected: ${selectedPdf!!.fileName} (%.1f KB)".format(kb)
                        }
                        isEdit -> {
                            "Current saved file: ${existingRequest!!.filePath}"
                        }
                        else -> "No PDF file selected yet."
                    }

                    Text(
                        text = pdfSummary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (selectedPdf != null) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (pdfError != null) {
                        Text(
                            text = pdfError!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    OutlinedButton(
                        onClick = { pdfPickerLauncher.launch(arrayOf("application/pdf")) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (selectedPdf != null || isEdit) "Choose Different PDF" else "Pick PDF File")
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Button(
                onClick = { submitForm() },
                enabled = !isSubmitting,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(10.dp)
            ) {
                if (isSubmitting) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                        Text(
                            text = if (uploadProgress != null) "Uploading PDF... ${uploadProgress}%" else "Submitting...",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                } else {
                    Text(
                        text = when {
                            isEdit -> "Save Changes"
                            isOperatorRegister -> "Register & Assign Request"
                            else -> "Submit Print Job"
                        },
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }
        }
    }
}
