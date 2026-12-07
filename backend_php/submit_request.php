<?php
declare(strict_types=1);

require_once __DIR__ . '/helpers.php';
apply_cors_headers();

if (($_SERVER['REQUEST_METHOD'] ?? '') !== 'POST') {
    send_json(405, ['success' => false, 'message' => 'Method not allowed. Use POST.']);
}

$input = get_request_input();
$actorUserId = (int)($input['actor_user_id'] ?? $input['user_id'] ?? 0);
$requestedTargetUserId = (int)($input['requester_user_id'] ?? $actorUserId);
$documentTitle = trim((string)($input['document_title'] ?? ''));
$pageCount = (int)($input['page_count'] ?? 0);
$copies = (int)($input['copies'] ?? 0);
$printMode = trim((string)($input['print_mode'] ?? ''));
$uploadId = trim((string)($input['upload_id'] ?? ''));
$totalChunks = (int)($input['total_chunks'] ?? 0);
$originalFilename = trim((string)($input['original_filename'] ?? 'document.pdf'));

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
if (!isset($_FILES['pdf_file']) && $uploadId === '') {
    send_json(400, ['success' => false, 'message' => 'Please select and upload a PDF file.']);
}

try {
    $pdo = get_pdo();
    $actor = require_user($pdo, $actorUserId);

    if ($actor['role'] === 'staff_requester') {
        if ($requestedTargetUserId !== $actor['user_id']) {
            send_json(403, ['success' => false, 'message' => 'Staff requesters can only submit jobs for their own account.']);
        }
        $targetUser = $actor;
    } elseif ($actor['role'] === 'print_operator') {
        $targetUser = require_user($pdo, $requestedTargetUserId);
        if ($targetUser['role'] !== 'staff_requester') {
            send_json(400, ['success' => false, 'message' => 'Registered request must be assigned to a staff_requester account.']);
        }
    } else {
        send_json(403, ['success' => false, 'message' => 'Unauthorized role.']);
    }

    if ($uploadId !== '') {
        $filePath = validate_and_finalize_chunked_pdf($uploadId, $originalFilename, $totalChunks, UPLOAD_DIR);
    } else {
        $filePath = validate_and_save_pdf($_FILES['pdf_file'], UPLOAD_DIR);
    }

    $stmt = $pdo->prepare(
        'INSERT INTO print_requests (user_id, document_title, page_count, copies, print_mode, file_path, status, created_at, deleted_at)
         VALUES (?, ?, ?, ?, ?, ?, ?, NOW(), NULL)'
    );
    $stmt->execute([
        $targetUser['user_id'],
        $documentTitle,
        $pageCount,
        $copies,
        $printMode,
        $filePath,
        'pending',
    ]);

    $requestId = (int)$pdo->lastInsertId();
    $fetch = $pdo->prepare(
        'SELECT pr.*, u.full_name AS requester_name, u.username AS requester_username
         FROM print_requests pr
         INNER JOIN users u ON u.user_id = pr.user_id
         WHERE pr.request_id = ? LIMIT 1'
    );
    $fetch->execute([$requestId]);
    $row = $fetch->fetch();

    send_json(201, [
        'success' => true,
        'message' => 'Print request submitted successfully.',
        'request' => format_request_row($row),
    ]);
} catch (Throwable $e) {
    send_json(500, ['success' => false, 'message' => 'Failed to submit print request.']);
}
