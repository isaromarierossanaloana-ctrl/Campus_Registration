<?php
declare(strict_types=1);

require_once __DIR__ . '/helpers.php';

try {
    $pdo = get_pdo();
    $pdo->query('SELECT 1');
    send_json(200, [
        'success' => true,
        'message' => 'Campus Print Centre API is running.',
        'database' => 'connected',
    ]);
} catch (Throwable $e) {
    send_json(500, [
        'success' => false,
        'message' => 'Database connection failed: ' . $e->getMessage(),
    ]);
}
