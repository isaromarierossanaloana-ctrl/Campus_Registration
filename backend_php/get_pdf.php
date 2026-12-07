<?php
declare(strict_types=1);

require_once __DIR__ . '/helpers.php';
apply_cors_headers();

if (($_SERVER['REQUEST_METHOD'] ?? '') !== 'GET') {
    send_json(405, ['success' => false, 'message' => 'Method not allowed. Use GET.']);
}

$requestId = (int)($_GET['request_id'] ?? 0);
$userId = (int)($_GET['user_id'] ?? 0);

if ($requestId <= 0) {
    send_json(400, ['success' => false, 'message' => 'Valid request_id is required.']);
}

try {
    $pdo = get_pdo();
    $user = require_user($pdo, $userId);

    $stmt = $pdo->prepare('SELECT request_id, user_id, document_title, file_path FROM print_requests WHERE request_id = ? LIMIT 1');
    $stmt->execute([$requestId]);
    $request = $stmt->fetch();

    if (!$request) {
        send_json(404, ['success' => false, 'message' => 'Print request not found.']);
    }

    if ($user['role'] !== 'print_operator' && (int)$request['user_id'] !== $user['user_id']) {
        send_json(403, ['success' => false, 'message' => 'You are not allowed to access this PDF.']);
    }

    $relativePath = str_replace(['\\', '..'], ['/', ''], (string)$request['file_path']);
    $filename = basename($relativePath);
    $fullPath = UPLOAD_DIR . DIRECTORY_SEPARATOR . $filename;

    if ($filename === '' || !is_file($fullPath)) {
        send_json(404, ['success' => false, 'message' => 'Uploaded PDF file not found on server.']);
    }

    $downloadName = preg_replace('/[^A-Za-z0-9_\-]/', '_', (string)$request['document_title']) . '.pdf';
    header('Content-Type: application/pdf');
    header('Content-Disposition: inline; filename="' . $downloadName . '"');
    header('Content-Length: ' . filesize($fullPath));
    header('Cache-Control: private, max-age=0, must-revalidate');
    readfile($fullPath);
    exit;
} catch (Throwable $e) {
    send_json(500, ['success' => false, 'message' => 'Failed to retrieve PDF file.']);
}
