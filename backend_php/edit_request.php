<?php
declare(strict_types=1);

require_once __DIR__ . '/helpers.php';
apply_cors_headers();

if (($_SERVER['REQUEST_METHOD'] ?? '') !== 'POST') {
    send_json(405, ['success' => false, 'message' => 'Method not allowed. Use POST.']);
}

$input = get_request_input();
$userId = (int)($input['user_id'] ?? 0);
$requestId = (int)($input['request_id'] ?? 0);
$documentTitle = trim((string)($input['document_title'] ?? ''));
$pageCount = (int)($input['page_count'] ?? 0);
$copies = (int)($input['copies'] ?? 0);
$printMode = trim((string)($input['print_mode'] ?? ''));

if ($requestId <= 0) {
    send_json(400, ['success' => false, 'message' => 'Valid request_id is required.']);
}
if ($documentTitle === '') {
    send_json(400, ['success' => false, 'message' => 'Document title is required.']);
}
if ($pageCount <= 0) {
    send_json(400, ['success' => false, 'message' => 'Page count must be at least 1.']);
}
if ($copies <= 0) {
    send_json(400, ['success' => false, 'message' => 'Number of copies must be at least 1.']);
}
if (!in_array($printMode, ['black_and_white', 'color'], true)) {
    send_json(400, ['success' => false, 'message' => 'Print mode must be black_and_white or color.']);
}

try {
    $pdo = get_pdo();
    $user = require_user($pdo, $userId);
    if ($user['role'] !== 'staff_requester') {
        send_json(403, ['success' => false, 'message' => 'Only staff requesters can edit pending jobs.']);
    }

    $stmt = $pdo->prepare('SELECT * FROM print_requests WHERE request_id = ? LIMIT 1');
    $stmt->execute([$requestId]);
    $existing = $stmt->fetch();

    if (!$existing) {
        send_json(404, ['success' => false, 'message' => 'Print request not found.']);
    }
    if ((int)$existing['user_id'] !== $user['user_id']) {
        send_json(403, ['success' => false, 'message' => 'You can only edit your own print requests.']);
    }
    if ($existing['deleted_at'] !== null) {
        send_json(400, ['success' => false, 'message' => 'Cancelled print requests cannot be edited.']);
    }
    if ($existing['status'] !== 'pending') {
        send_json(400, ['success' => false, 'message' => 'Only pending print requests can be edited.']);
    }

    $uploadId = trim((string)($input['upload_id'] ?? ''));
    $totalChunks = (int)($input['total_chunks'] ?? 0);
    $originalFilename = trim((string)($input['original_filename'] ?? 'document.pdf'));

    $filePath = $existing['file_path'];
    if ($uploadId !== '') {
        $filePath = validate_and_finalize_chunked_pdf($uploadId, $originalFilename, $totalChunks, UPLOAD_DIR);
    } elseif (isset($_FILES['pdf_file']) && ($_FILES['pdf_file']['error'] ?? UPLOAD_ERR_NO_FILE) !== UPLOAD_ERR_NO_FILE) {
        $filePath = validate_and_save_pdf($_FILES['pdf_file'], UPLOAD_DIR);
    }

    $update = $pdo->prepare(
        'UPDATE print_requests
         SET document_title = ?, page_count = ?, copies = ?, print_mode = ?, file_path = ?
         WHERE request_id = ? AND user_id = ? AND status = "pending" AND deleted_at IS NULL'
    );
    $update->execute([
        $documentTitle,
        $pageCount,
        $copies,
        $printMode,
        $filePath,
        $requestId,
        $user['user_id'],
    ]);

    $fetch = $pdo->prepare(
        'SELECT pr.*, u.full_name AS requester_name, u.username AS requester_username
         FROM print_requests pr
         INNER JOIN users u ON u.user_id = pr.user_id
         WHERE pr.request_id = ? LIMIT 1'
    );
    $fetch->execute([$requestId]);
    $row = $fetch->fetch();

    send_json(200, [
        'success' => true,
        'message' => 'Print request updated successfully.',
        'request' => format_request_row($row),
    ]);
} catch (Throwable $e) {
    send_json(500, ['success' => false, 'message' => 'Failed to update print request.']);
}
