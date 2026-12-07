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

if ($requestId <= 0) {
    send_json(400, ['success' => false, 'message' => 'Valid request_id is required.']);
}

try {
    $pdo = get_pdo();
    $user = require_user($pdo, $userId);
    if ($user['role'] !== 'staff_requester') {
        send_json(403, ['success' => false, 'message' => 'Only staff requesters can cancel their own pending jobs.']);
    }

    $stmt = $pdo->prepare('SELECT * FROM print_requests WHERE request_id = ? LIMIT 1');
    $stmt->execute([$requestId]);
    $existing = $stmt->fetch();

    if (!$existing) {
        send_json(404, ['success' => false, 'message' => 'Print request not found.']);
    }
    if ((int)$existing['user_id'] !== $user['user_id']) {
        send_json(403, ['success' => false, 'message' => 'You can only cancel your own print requests.']);
    }
    if ($existing['deleted_at'] !== null) {
        send_json(400, ['success' => false, 'message' => 'This print request is already cancelled.']);
    }
    if ($existing['status'] !== 'pending') {
        send_json(400, ['success' => false, 'message' => 'Only pending print requests can be cancelled.']);
    }

    // Soft-delete ONLY: sets deleted_at while retaining row, uploaded PDF file, and user_id FK
    $cancel = $pdo->prepare(
        'UPDATE print_requests
         SET deleted_at = NOW()
         WHERE request_id = ? AND user_id = ? AND status = "pending" AND deleted_at IS NULL'
    );
    $cancel->execute([$requestId, $user['user_id']]);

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
        'message' => 'Print request cancelled successfully (soft-deleted).',
        'request' => format_request_row($row),
    ]);
} catch (Throwable $e) {
    send_json(500, ['success' => false, 'message' => 'Failed to cancel print request.']);
}
