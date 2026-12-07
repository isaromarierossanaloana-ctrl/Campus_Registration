<?php
declare(strict_types=1);

require_once __DIR__ . '/helpers.php';
apply_cors_headers();

if (($_SERVER['REQUEST_METHOD'] ?? '') !== 'POST') {
    send_json(405, ['success' => false, 'message' => 'Method not allowed. Use POST.']);
}

$input = get_request_input();
$operatorId = (int)($input['operator_id'] ?? 0);
$action = trim((string)($input['action'] ?? ''));
$fullName = trim((string)($input['full_name'] ?? ''));
$username = trim((string)($input['username'] ?? ''));
$password = (string)($input['password'] ?? '');
$role = trim((string)($input['role'] ?? ''));

try {
    $pdo = get_pdo();
    $operator = require_user($pdo, $operatorId);
    if ($operator['role'] !== 'print_operator') {
        send_json(403, ['success' => false, 'message' => 'Only print operators can manage accounts.']);
    }

    if ($action === 'create') {
        if ($fullName === '' || strlen($fullName) > 100 || !preg_match('/^[a-zA-Z0-9_.-]{3,50}$/', $username) || strlen($password) < 8 || !in_array($role, ['staff_requester', 'print_operator'], true)) {
            send_json(400, ['success' => false, 'message' => 'Enter a name, a 3–50 character username, a password of at least 8 characters, and a valid role.']);
        }
        $stmt = $pdo->prepare('INSERT INTO users (full_name, username, password_hash, role) VALUES (?, ?, ?, ?)');
        try {
            $stmt->execute([$fullName, $username, password_hash($password, PASSWORD_DEFAULT), $role]);
        } catch (PDOException $e) {
            if ($e->getCode() === '23000') send_json(409, ['success' => false, 'message' => 'That username is already in use.']);
            throw $e;
        }
        send_json(201, ['success' => true, 'message' => 'Account created successfully.']);
    }

    if ($action === 'reset_password') {
        if (!preg_match('/^[a-zA-Z0-9_.-]{3,50}$/', $username) || strlen($password) < 8) {
            send_json(400, ['success' => false, 'message' => 'Enter a valid username and a new password of at least 8 characters.']);
        }
        $stmt = $pdo->prepare('UPDATE users SET password_hash = ? WHERE username = ?');
        $stmt->execute([password_hash($password, PASSWORD_DEFAULT), $username]);
        if ($stmt->rowCount() === 0) {
            $check = $pdo->prepare('SELECT 1 FROM users WHERE username = ?');
            $check->execute([$username]);
            if (!$check->fetchColumn()) send_json(404, ['success' => false, 'message' => 'No account was found with that username.']);
        }
        send_json(200, ['success' => true, 'message' => 'Password updated successfully.']);
    }

    send_json(400, ['success' => false, 'message' => 'Unknown account action.']);
} catch (Throwable $e) {
    send_json(500, ['success' => false, 'message' => 'Account management failed.']);
}
