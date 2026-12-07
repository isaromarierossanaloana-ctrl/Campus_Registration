<?php
declare(strict_types=1);

require_once __DIR__ . '/helpers.php';
apply_cors_headers();

if (($_SERVER['REQUEST_METHOD'] ?? '') !== 'POST') {
    send_json(405, ['success' => false, 'message' => 'Method not allowed. Use POST.']);
}

$input = get_request_input();
$username = trim((string)($input['username'] ?? ''));
$password = (string)($input['password'] ?? '');

if ($username === '' || $password === '') {
    send_json(400, ['success' => false, 'message' => 'Username and password are required.']);
}

try {
    $pdo = get_pdo();
    $stmt = $pdo->prepare('SELECT user_id, full_name, username, password_hash, role FROM users WHERE username = ? LIMIT 1');
    $stmt->execute([$username]);
    $user = $stmt->fetch();

    if (!$user || !password_verify($password, $user['password_hash'])) {
        send_json(401, ['success' => false, 'message' => 'Invalid username or password.']);
    }

    send_json(200, [
        'success' => true,
        'message' => 'Login successful.',
        'user' => [
            'user_id' => (int)$user['user_id'],
            'full_name' => $user['full_name'],
            'username' => $user['username'],
            'role' => $user['role'],
        ],
    ]);
} catch (Throwable $e) {
    send_json(500, ['success' => false, 'message' => 'Server error during login.']);
}
