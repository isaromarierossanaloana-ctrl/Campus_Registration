package com.example.campusregistration.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

object ApiClient {

    private const val CONNECT_TIMEOUT_MS = 20_000
    private const val READ_TIMEOUT_MS = 60_000
    private const val CHUNK_THRESHOLD_BYTES = 48 * 1024
    private const val CHUNK_SIZE_BYTES = 48 * 1024

    suspend fun login(username: String, password: String): ApiResult<UserSession> =
        withContext(Dispatchers.IO) {
            val payload = JSONObject().apply {
                put("username", username)
                put("password", password)
            }
            when (val res = postJson("login.php", payload)) {
                is ApiResult.Error -> res
                is ApiResult.Success -> {
                    val userObj = res.data.optJSONObject("user")
                        ?: return@withContext ApiResult.Error("Invalid server response: missing user object.")
                    ApiResult.Success(
                        UserSession(
                            userId = userObj.getInt("user_id"),
                            fullName = userObj.getString("full_name"),
                            username = userObj.getString("username"),
                            role = userObj.getString("role")
                        )
                    )
                }
            }
        }

    suspend fun manageAccount(
        operatorId: Int,
        action: String,
        fullName: String,
        username: String,
        password: String,
        role: String = ""
    ): ApiResult<String> = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("operator_id", operatorId)
            put("action", action)
            put("full_name", fullName)
            put("username", username)
            put("password", password)
            put("role", role)
        }
        when (val res = postJson("manage_account.php", payload)) {
            is ApiResult.Error -> res
            is ApiResult.Success -> ApiResult.Success(res.data.optString("message", "Account updated."))
        }
    }

    suspend fun getStaffUsers(operatorId: Int): ApiResult<List<StaffUser>> =
        withContext(Dispatchers.IO) {
            when (val res = getJson("staff_users.php?user_id=$operatorId")) {
                is ApiResult.Error -> res
                is ApiResult.Success -> {
                    val arr = res.data.optJSONArray("staff_users") ?: JSONArray()
                    val list = buildList {
                        for (i in 0 until arr.length()) {
                            val o = arr.getJSONObject(i)
                            add(
                                StaffUser(
                                    userId = o.getInt("user_id"),
                                    fullName = o.getString("full_name"),
                                    username = o.getString("username")
                                )
                            )
                        }
                    }
                    ApiResult.Success(list)
                }
            }
        }

    suspend fun getRequests(userId: Int, view: String = "active"): ApiResult<RequestsResponse> =
        withContext(Dispatchers.IO) {
            when (val res = getJson("get_requests.php?user_id=$userId&view=$view")) {
                is ApiResult.Error -> res
                is ApiResult.Success -> {
                    val sumObj = res.data.optJSONObject("summary")
                    val summary = JobSummary(
                        pending = sumObj?.optInt("pending", 0) ?: 0,
                        inProgress = sumObj?.optInt("in_progress", 0) ?: 0,
                        ready = sumObj?.optInt("ready", 0) ?: 0,
                        cancelled = sumObj?.optInt("cancelled", 0) ?: 0
                    )
                    val arr = res.data.optJSONArray("requests") ?: JSONArray()
                    val items = buildList {
                        for (i in 0 until arr.length()) {
                            add(parseRequest(arr.getJSONObject(i)))
                        }
                    }
                    ApiResult.Success(RequestsResponse(summary, items))
                }
            }
        }

    suspend fun submitRequest(
        actorUserId: Int,
        requesterUserId: Int,
        documentTitle: String,
        pageCount: Int,
        copies: Int,
        printMode: String,
        pdfFileName: String,
        pdfBytes: ByteArray,
        onProgress: (Int) -> Unit = {}
    ): ApiResult<PrintRequest> = withContext(Dispatchers.IO) {
        val res = if (pdfBytes.size > CHUNK_THRESHOLD_BYTES) {
            when (val chunkRes = uploadPdfInChunks(pdfBytes, onProgress)) {
                is ApiResult.Error -> chunkRes
                is ApiResult.Success -> {
                    val (uploadId, totalChunks) = chunkRes.data
                    val payload = JSONObject().apply {
                        put("actor_user_id", actorUserId)
                        put("requester_user_id", requesterUserId)
                        put("document_title", documentTitle)
                        put("page_count", pageCount)
                        put("copies", copies)
                        put("print_mode", printMode)
                        put("upload_id", uploadId)
                        put("total_chunks", totalChunks)
                        put("original_filename", pdfFileName)
                    }
                    postJson("submit_request.php", payload)
                }
            }
        } else {
            val fields = mapOf(
                "actor_user_id" to actorUserId.toString(),
                "requester_user_id" to requesterUserId.toString(),
                "document_title" to documentTitle,
                "page_count" to pageCount.toString(),
                "copies" to copies.toString(),
                "print_mode" to printMode
            )
            postMultipart("submit_request.php", fields, "pdf_file", pdfFileName, pdfBytes)
        }
        when (res) {
            is ApiResult.Error -> res
            is ApiResult.Success -> {
                val obj = res.data.optJSONObject("request")
                    ?: return@withContext ApiResult.Error("Missing request data in response.")
                ApiResult.Success(parseRequest(obj))
            }
        }
    }

    suspend fun editRequest(
        userId: Int,
        requestId: Int,
        documentTitle: String,
        pageCount: Int,
        copies: Int,
        printMode: String,
        pdfFileName: String? = null,
        pdfBytes: ByteArray? = null,
        onProgress: (Int) -> Unit = {}
    ): ApiResult<PrintRequest> = withContext(Dispatchers.IO) {
        val res = if (pdfBytes != null && !pdfFileName.isNullOrBlank()) {
            if (pdfBytes.size > CHUNK_THRESHOLD_BYTES) {
                when (val chunkRes = uploadPdfInChunks(pdfBytes, onProgress)) {
                    is ApiResult.Error -> chunkRes
                    is ApiResult.Success -> {
                        val (uploadId, totalChunks) = chunkRes.data
                        val payload = JSONObject().apply {
                            put("user_id", userId)
                            put("request_id", requestId)
                            put("document_title", documentTitle)
                            put("page_count", pageCount)
                            put("copies", copies)
                            put("print_mode", printMode)
                            put("upload_id", uploadId)
                            put("total_chunks", totalChunks)
                            put("original_filename", pdfFileName)
                        }
                        postJson("edit_request.php", payload)
                    }
                }
            } else {
                val fields = mapOf(
                    "user_id" to userId.toString(),
                    "request_id" to requestId.toString(),
                    "document_title" to documentTitle,
                    "page_count" to pageCount.toString(),
                    "copies" to copies.toString(),
                    "print_mode" to printMode
                )
                postMultipart("edit_request.php", fields, "pdf_file", pdfFileName, pdfBytes)
            }
        } else {
            val payload = JSONObject().apply {
                put("user_id", userId)
                put("request_id", requestId)
                put("document_title", documentTitle)
                put("page_count", pageCount)
                put("copies", copies)
                put("print_mode", printMode)
            }
            postJson("edit_request.php", payload)
        }

        when (res) {
            is ApiResult.Error -> res
            is ApiResult.Success -> {
                val obj = res.data.optJSONObject("request")
                    ?: return@withContext ApiResult.Error("Missing request data in response.")
                ApiResult.Success(parseRequest(obj))
            }
        }
    }

    private suspend fun uploadPdfInChunks(
        pdfBytes: ByteArray,
        onProgress: (Int) -> Unit = {}
    ): ApiResult<Pair<String, Int>> {
        val uploadId = "up_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val totalChunks = ((pdfBytes.size + CHUNK_SIZE_BYTES - 1) / CHUNK_SIZE_BYTES).coerceAtLeast(1)

        for (index in 0 until totalChunks) {
            val start = index * CHUNK_SIZE_BYTES
            val end = minOf(start + CHUNK_SIZE_BYTES, pdfBytes.size)
            val chunk = pdfBytes.copyOfRange(start, end)
            val fields = mapOf(
                "upload_id" to uploadId,
                "chunk_index" to index.toString(),
                "total_chunks" to totalChunks.toString()
            )
            var chunkOk = false
            var lastErr: ApiResult.Error? = null
            for (attempt in 0..2) {
                when (val res = postMultipart("upload_chunk.php", fields, "chunk_file", "part_$index.bin", chunk)) {
                    is ApiResult.Success -> {
                        chunkOk = true
                        break
                    }
                    is ApiResult.Error -> {
                        lastErr = res
                        if (attempt < 2 && res.isConnectionError) {
                            Thread.sleep(2_000)
                            continue
                        }
                        return res
                    }
                }
            }
            if (!chunkOk) {
                return lastErr ?: ApiResult.Error("Failed to upload PDF chunk #$index.", isConnectionError = true)
            }
            val pct = (((index + 1) * 100) / totalChunks).coerceIn(1, 99)
            withContext(Dispatchers.Main) { onProgress(pct) }
        }
        return ApiResult.Success(uploadId to totalChunks)
    }

    suspend fun cancelRequest(userId: Int, requestId: Int): ApiResult<PrintRequest> =
        withContext(Dispatchers.IO) {
            val payload = JSONObject().apply {
                put("user_id", userId)
                put("request_id", requestId)
            }
            when (val res = postJson("cancel_request.php", payload)) {
                is ApiResult.Error -> res
                is ApiResult.Success -> {
                    val obj = res.data.optJSONObject("request")
                        ?: return@withContext ApiResult.Error("Missing request data in response.")
                    ApiResult.Success(parseRequest(obj))
                }
            }
        }

    suspend fun updateStatus(
        operatorId: Int,
        requestId: Int,
        nextStatus: String
    ): ApiResult<PrintRequest> = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("operator_id", operatorId)
            put("request_id", requestId)
            put("next_status", nextStatus)
        }
        when (val res = postJson("update_status.php", payload)) {
            is ApiResult.Error -> res
            is ApiResult.Success -> {
                val obj = res.data.optJSONObject("request")
                    ?: return@withContext ApiResult.Error("Missing request data in response.")
                ApiResult.Success(parseRequest(obj))
            }
        }
    }

    suspend fun downloadPdf(requestId: Int, userId: Int, destFile: File): ApiResult<File> =
        withContext(Dispatchers.IO) {
            for (attempt in 0..1) {
                var conn: HttpURLConnection? = null
                try {
                    val url = URL(ApiConfig.endpoint("get_pdf.php?request_id=$requestId&user_id=$userId"))
                    conn = (url.openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = CONNECT_TIMEOUT_MS
                        readTimeout = READ_TIMEOUT_MS
                        setRequestProperty("ngrok-skip-browser-warning", "true")
                    }

                    val code = conn.responseCode
                    if (code !in 200..299) {
                        val errText = conn.errorStream?.bufferedReader()?.readText().orEmpty()
                        val msg = runCatching { JSONObject(errText).optString("message") }
                            .getOrNull()
                            ?.takeIf { it.isNotBlank() }
                            ?: "Failed to download PDF (HTTP $code)."
                        return@withContext ApiResult.Error(msg)
                    }

                    BufferedInputStream(conn.inputStream).use { input ->
                        FileOutputStream(destFile).use { output ->
                            input.copyTo(output)
                        }
                    }

                    if (!destFile.exists() || destFile.length() < 5) {
                        return@withContext ApiResult.Error("Downloaded PDF is empty or corrupted.")
                    }

                    val magic = ByteArray(5)
                    destFile.inputStream().use { it.read(magic) }
                    if (String(magic, Charsets.US_ASCII) != "%PDF-") {
                        return@withContext ApiResult.Error("Server did not return a valid PDF document.")
                    }

                    return@withContext ApiResult.Success(destFile)
                } catch (e: IOException) {
                    val msg = e.localizedMessage.orEmpty()
                    val isTransient = msg.contains("unexpected end of stream", ignoreCase = true) ||
                        msg.contains("reset", ignoreCase = true)
                    if (attempt == 0 && isTransient) {
                        continue
                    }
                    return@withContext ApiResult.Error(
                        "Connection failed while downloading PDF. Check your network and try again.",
                        isConnectionError = true
                    )
                } catch (e: Exception) {
                    return@withContext ApiResult.Error(e.message ?: "Unexpected error downloading PDF.")
                } finally {
                    conn?.disconnect()
                }
            }
            ApiResult.Error("Connection failed while downloading PDF.", isConnectionError = true)
        }

    private fun getJson(path: String): ApiResult<JSONObject> =
        executeWithStreamRetry {
            var conn: HttpURLConnection? = null
            try {
                val url = URL(ApiConfig.endpoint(path))
                conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("ngrok-skip-browser-warning", "true")
                }
                readJsonResponse(conn)
            } finally {
                conn?.disconnect()
            }
        }

    private fun postJson(path: String, payload: JSONObject): ApiResult<JSONObject> =
        executeWithStreamRetry {
            var conn: HttpURLConnection? = null
            try {
                val url = URL(ApiConfig.endpoint(path))
                val bytes = payload.toString().toByteArray(Charsets.UTF_8)
                conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("ngrok-skip-browser-warning", "true")
                    setFixedLengthStreamingMode(bytes.size)
                }
                conn.outputStream.use { it.write(bytes) }
                readJsonResponse(conn)
            } finally {
                conn?.disconnect()
            }
        }

    private fun postMultipart(
        path: String,
        fields: Map<String, String>,
        fileFieldName: String,
        pdfFileName: String,
        pdfBytes: ByteArray
    ): ApiResult<JSONObject> = executeWithStreamRetry {
        var conn: HttpURLConnection? = null
        try {
            val boundary = "----CampusPrintBoundary${UUID.randomUUID().toString().replace("-", "")}"
            val baos = ByteArrayOutputStream()
            val out = DataOutputStream(baos)

            for ((key, value) in fields) {
                out.writeBytes("--$boundary\r\n")
                out.writeBytes("Content-Disposition: form-data; name=\"$key\"\r\n\r\n")
                out.write(value.toByteArray(Charsets.UTF_8))
                out.writeBytes("\r\n")
            }

            val safeName = pdfFileName.replace("\"", "_")
            out.writeBytes("--$boundary\r\n")
            out.writeBytes("Content-Disposition: form-data; name=\"$fileFieldName\"; filename=\"$safeName\"\r\n")
            out.writeBytes("Content-Type: application/pdf\r\n\r\n")
            out.write(pdfBytes)
            out.writeBytes("\r\n")
            out.writeBytes("--$boundary--\r\n")
            out.flush()

            val bodyBytes = baos.toByteArray()
            val url = URL(ApiConfig.endpoint(path))
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
                setRequestProperty("Accept", "application/json")
                setRequestProperty("ngrok-skip-browser-warning", "true")
                setFixedLengthStreamingMode(bodyBytes.size)
            }
            conn.outputStream.use { it.write(bodyBytes) }
            readJsonResponse(conn)
        } finally {
            conn?.disconnect()
        }
    }

    private inline fun executeWithStreamRetry(block: () -> ApiResult<JSONObject>): ApiResult<JSONObject> {
        for (attempt in 0..2) {
            try {
                return block()
            } catch (e: IOException) {
                val msg = e.localizedMessage.orEmpty()
                val isTransientStreamDrop = e is java.io.EOFException ||
                    msg.contains("unexpected end of stream", ignoreCase = true) ||
                    msg.contains("reset", ignoreCase = true)
                if (attempt < 2 && isTransientStreamDrop) {
                    Thread.sleep(500)
                    continue
                }
                return ApiResult.Error(
                    "Connection failed: unable to reach server (${msg.ifBlank { "network error" }}).",
                    isConnectionError = true
                )
            } catch (e: Exception) {
                return ApiResult.Error(e.message ?: "Unexpected error communicating with server.")
            }
        }
        return ApiResult.Error("Connection failed: unable to reach server.", isConnectionError = true)
    }

    private fun readJsonResponse(conn: HttpURLConnection): ApiResult<JSONObject> {
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader()?.readText().orEmpty()
        if (text.isBlank()) {
            return if (code >= 500) {
                ApiResult.Error(
                    "Server temporarily unavailable (HTTP $code). Please try again.",
                    isConnectionError = true
                )
            } else {
                ApiResult.Error("Empty response from server (HTTP $code).")
            }
        }
        val json = try {
            JSONObject(text)
        } catch (e: Exception) {
            return if (code == 502 || code == 503 || code == 504 || code >= 500) {
                ApiResult.Error(
                    "Server temporarily unavailable (HTTP $code). Please check your network/tunnel and tap Retry.",
                    isConnectionError = true
                )
            } else {
                ApiResult.Error("Unexpected server response (HTTP $code).")
            }
        }
        val success = json.optBoolean("success", code in 200..299)
        if (!success || code !in 200..299) {
            val msg = json.optString("message").takeIf { it.isNotBlank() }
                ?: "Request failed (HTTP $code)."
            return ApiResult.Error(msg, isConnectionError = code >= 500)
        }
        return ApiResult.Success(json)
    }

    private fun parseRequest(obj: JSONObject): PrintRequest {
        val deletedAtRaw = if (obj.isNull("deleted_at")) null else obj.optString("deleted_at")
        return PrintRequest(
            requestId = obj.getInt("request_id"),
            userId = obj.getInt("user_id"),
            requesterName = obj.optString("requester_name").takeIf { it.isNotBlank() } ?: "Staff",
            requesterUsername = obj.optString("requester_username").takeIf { it.isNotBlank() } ?: "",
            documentTitle = obj.getString("document_title"),
            pageCount = obj.getInt("page_count"),
            copies = obj.getInt("copies"),
            printMode = obj.getString("print_mode"),
            filePath = obj.getString("file_path"),
            status = obj.getString("status"),
            createdAt = obj.getString("created_at"),
            deletedAt = deletedAtRaw?.takeIf { it.isNotBlank() && it != "null" }
        )
    }
}
