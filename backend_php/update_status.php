<?php
declare(strict_types=1);

require_once __DIR__ . '/helpers.php';
apply_cors_headers();

if (($_SERVER['REQUEST_METHOD'] ?? '') !== 'POST') {
    send_json(405, ['success' => false, 'message' => 'Method not allowed. Use POST.']);
}

$input = get_request_input();
$operatorId = (int)($input['operator_id'] ?? $input['user_id'] ?? 0);
$requestId = (int)($input['request_id'] ?? 0);
$nextStatus = trim((string)($input['next_status'] ?? ''));

if ($requestId <= 0) {
    send_json(400, ['success' => false, 'message' => 'Valid request_id is required.']);
}
if (!in_array($nextStatus, ['in_progress', 'ready'], true)) {
    send_json(400, ['success' => false, 'message' => 'next_status must be in_progress or ready.']);
}

try {
    $pdo = get_pdo();
    $operator = require_user($pdo, $operatorId);
    if ($operator['role'] !== 'print_operator') {
        send_json(403, ['success' => false, 'message' => 'Only print operators can update job status.']);
    }

    $stmt = $pdo->prepare('SELECT * FROM print_requests WHERE request_id = ? LIMIT 1');
    $stmt->execute([$requestId]);
    $existing = $stmt->fetch();

    if (!$existing) {
        send_json(404, ['success' => false, 'message' => 'Print request not found.']);
    }
    if ($existing['deleted_at'] !== null) {
        send_json(400, ['success' => false, 'message' => 'Cancelled jobs cannot change status.']);
    }

    $allowedTransitions = [
        'pending' => 'in_progress',
        'in_progress' => 'ready',
    ];
    $currentStatus = $existing['status'];
    if (!isset($allowedTransitions[$currentStatus]) || $allowedTransitions[$currentStatus] !== $nextStatus) {
        send_json(400, [
            'success' => false,
            'message' => sprintf('Invalid status transition from %s to %s. Jobs must move pending -> in_progress -> ready.', $currentStatus, $nextStatus),
        ]);
    }

    $update = $pdo->prepare('UPDATE print_requests SET status = ? WHERE request_id = ? AND deleted_at IS NULL');
    $update->execute([$nextStatus, $requestId]);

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
        'message' => 'Job status updated to ' . $nextStatus . '.',
        'request' => format_request_row($row),
    ]);
} catch (Throwable $e) {
    send_json(500, ['success' => false, 'message' => 'Failed to update job status.']);
}
