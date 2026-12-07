<?php
declare(strict_types=1);

require_once __DIR__ . '/helpers.php';
apply_cors_headers();

if (($_SERVER['REQUEST_METHOD'] ?? '') !== 'GET') {
    send_json(405, ['success' => false, 'message' => 'Method not allowed. Use GET.']);
}

$userId = (int)($_GET['user_id'] ?? 0);

try {
    $pdo = get_pdo();
    $actor = require_user($pdo, $userId);
    if ($actor['role'] !== 'print_operator') {
        send_json(403, ['success' => false, 'message' => 'Only print operators can list staff requesters.']);
    }

    $stmt = $pdo->query("SELECT user_id, full_name, username, role FROM users WHERE role = 'staff_requester' ORDER BY full_name ASC");
    $rows = $stmt->fetchAll();
    $staff = array_map(static fn(array $r): array => [
        'user_id' => (int)$r['user_id'],
        'full_name' => $r['full_name'],
        'username' => $r['username'],
        'role' => $r['role'],
    ], $rows);

    send_json(200, [
        'success' => true,
        'staff_users' => $staff,
    ]);
} catch (Throwable $e) {
    send_json(500, ['success' => false, 'message' => 'Failed to load staff requesters.']);
}
