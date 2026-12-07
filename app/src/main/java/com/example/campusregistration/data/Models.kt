package com.example.campusregistration.data

import java.io.Serializable

data class UserSession(
    val userId: Int,
    val fullName: String,
    val username: String,
    val role: String
) : Serializable {
    val isStaffRequester: Boolean get() = role == "staff_requester"
    val isPrintOperator: Boolean get() = role == "print_operator"
    val roleDisplayName: String
        get() = if (isPrintOperator) "Print Operator" else "Staff Requester"
}

data class StaffUser(
    val userId: Int,
    val fullName: String,
    val username: String
)

data class PrintRequest(
    val requestId: Int,
    val userId: Int,
    val requesterName: String,
    val requesterUsername: String,
    val documentTitle: String,
    val pageCount: Int,
    val copies: Int,
    val printMode: String,
    val filePath: String,
    val status: String,
    val createdAt: String,
    val deletedAt: String?
) : Serializable {
    val isCancelled: Boolean get() = !deletedAt.isNullOrBlank()
    val isPending: Boolean get() = !isCancelled && status == "pending"
    val isInProgress: Boolean get() = !isCancelled && status == "in_progress"
    val isReady: Boolean get() = !isCancelled && status == "ready"
    val printModeLabel: String
        get() = if (printMode == "color") "Color" else "Black & White"
}

data class JobSummary(
    val pending: Int = 0,
    val inProgress: Int = 0,
    val ready: Int = 0,
    val cancelled: Int = 0
)

data class RequestsResponse(
    val summary: JobSummary,
    val requests: List<PrintRequest>
)

sealed class ApiResult<out T> {
    data class Success<T>(val data: T) : ApiResult<T>()
    data class Error(
        val message: String,
        val isConnectionError: Boolean = false
    ) : ApiResult<Nothing>()
}
