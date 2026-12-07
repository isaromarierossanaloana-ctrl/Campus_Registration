<?php
declare(strict_types=1);

require_once __DIR__ . '/helpers.php';
apply_cors_headers();

if (($_SERVER['REQUEST_METHOD'] ?? '') !== 'GET') {
    send_json(405, ['success' => false, 'message' => 'Method not allowed. Use GET.']);
}

$userId = (int)($_GET['user_id'] ?? 0);
$view = trim((string)($_GET['view'] ?? 'active'));
$statusViews = ['pending', 'in_progress', 'ready'];

try {
    $pdo = get_pdo();
    $user = require_user($pdo, $userId);

    if ($view === 'cancelled') {
        $sql = 'SELECT pr.*, u.full_name AS requester_name, u.username AS requester_username
                FROM print_requests pr
                INNER JOIN users u ON u.user_id = pr.user_id
                WHERE pr.deleted_at IS NOT NULL';
        $stmt = $pdo->prepare($sql . ($user['role'] === 'staff_requester' ? ' AND pr.user_id = ?' : '') . ' ORDER BY pr.deleted_at DESC, pr.request_id DESC');
        $stmt->execute($user['role'] === 'staff_requester' ? [$user['user_id']] : []);
        $rows = $stmt->fetchAll();
    } elseif (in_array($view, $statusViews, true)) {
        $sql = 'SELECT pr.*, u.full_name AS requester_name, u.username AS requester_username
                FROM print_requests pr
                INNER JOIN users u ON u.user_id = pr.user_id
                WHERE pr.deleted_at IS NULL AND pr.status = ?';
        $stmt = $pdo->prepare($sql . ($user['role'] === 'staff_requester' ? ' AND pr.user_id = ?' : '') . ' ORDER BY pr.created_at DESC, pr.request_id DESC');
        $params = [$view];
        if ($user['role'] === 'staff_requester') $params[] = $user['user_id'];
        $stmt->execute($params);
        $rows = $stmt->fetchAll();
    } elseif ($user['role'] === 'staff_requester') {
        $stmt = $pdo->prepare(
            'SELECT pr.*, u.full_name AS requester_name, u.username AS requester_username
             FROM print_requests pr
             INNER JOIN users u ON u.user_id = pr.user_id
             WHERE pr.user_id = ? AND pr.deleted_at IS NULL
             ORDER BY pr.created_at DESC, pr.request_id DESC'
        );
        $stmt->execute([$user['user_id']]);
        $rows = $stmt->fetchAll();

        $summaryStmt = $pdo->prepare(
            "SELECT
                SUM(CASE WHEN deleted_at IS NULL AND status = 'pending' THEN 1 ELSE 0 END) AS pending_count,
                SUM(CASE WHEN deleted_at IS NULL AND status = 'in_progress' THEN 1 ELSE 0 END) AS in_progress_count,
                SUM(CASE WHEN deleted_at IS NULL AND status = 'ready' THEN 1 ELSE 0 END) AS ready_count,
                SUM(CASE WHEN deleted_at IS NOT NULL THEN 1 ELSE 0 END) AS cancelled_count
             FROM print_requests
             WHERE user_id = ?"
        );
        $summaryStmt->execute([$user['user_id']]);
        $summary = $summaryStmt->fetch() ?: [];
    } elseif ($user['role'] === 'print_operator') {
        if ($view !== 'cancelled') {
            $stmt = $pdo->query(
                'SELECT pr.*, u.full_name AS requester_name, u.username AS requester_username
                 FROM print_requests pr
                 INNER JOIN users u ON u.user_id = pr.user_id
                 WHERE pr.deleted_at IS NULL
                 ORDER BY FIELD(pr.status, "pending", "in_progress", "ready"), pr.created_at DESC, pr.request_id DESC'
            );
        }
        $rows = $stmt->fetchAll();

        $summaryStmt = $pdo->query(
            "SELECT
                SUM(CASE WHEN deleted_at IS NULL AND status = 'pending' THEN 1 ELSE 0 END) AS pending_count,
                SUM(CASE WHEN deleted_at IS NULL AND status = 'in_progress' THEN 1 ELSE 0 END) AS in_progress_count,
                SUM(CASE WHEN deleted_at IS NULL AND status = 'ready' THEN 1 ELSE 0 END) AS ready_count,
                SUM(CASE WHEN deleted_at IS NOT NULL THEN 1 ELSE 0 END) AS cancelled_count
             FROM print_requests"
        );
        $summary = $summaryStmt->fetch() ?: [];
    } else {
        send_json(403, ['success' => false, 'message' => 'Unauthorized role.']);
    }

    if (!isset($summary)) {
        $summarySql = "SELECT
            SUM(CASE WHEN deleted_at IS NULL AND status = 'pending' THEN 1 ELSE 0 END) AS pending_count,
            SUM(CASE WHEN deleted_at IS NULL AND status = 'in_progress' THEN 1 ELSE 0 END) AS in_progress_count,
            SUM(CASE WHEN deleted_at IS NULL AND status = 'ready' THEN 1 ELSE 0 END) AS ready_count,
            SUM(CASE WHEN deleted_at IS NOT NULL THEN 1 ELSE 0 END) AS cancelled_count
            FROM print_requests";
        if ($user['role'] === 'staff_requester') {
            $summaryStmt = $pdo->prepare($summarySql . ' WHERE user_id = ?');
            $summaryStmt->execute([$user['user_id']]);
            $summary = $summaryStmt->fetch() ?: [];
        } else {
            $summary = $pdo->query($summarySql)->fetch() ?: [];
        }
    }

    $requests = array_map('format_request_row', $rows);

    send_json(200, [
        'success' => true,
        'view' => $view,
        'summary' => [
            'pending' => (int)($summary['pending_count'] ?? 0),
            'in_progress' => (int)($summary['in_progress_count'] ?? 0),
            'ready' => (int)($summary['ready_count'] ?? 0),
            'cancelled' => (int)($summary['cancelled_count'] ?? 0),
        ],
        'requests' => $requests,
    ]);
} catch (Throwable $e) {
    send_json(500, ['success' => false, 'message' => 'Failed to load print requests.']);
}
