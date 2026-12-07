<?php
declare(strict_types=1);

require_once __DIR__ . '/db.php';

function apply_cors_headers(): void
{
    header('Access-Control-Allow-Origin: *');
    header('Access-Control-Allow-Methods: GET, POST, OPTIONS');
    header('Access-Control-Allow-Headers: Content-Type, Accept, ngrok-skip-browser-warning');

    if (($_SERVER['REQUEST_METHOD'] ?? '') === 'OPTIONS') {
        http_response_code(204);
        exit;
    }
}

function send_json(int $statusCode, array $payload): void
{
    apply_cors_headers();
    header('Content-Type: application/json; charset=utf-8');
    http_response_code($statusCode);
    echo json_encode($payload, JSON_UNESCAPED_SLASHES | JSON_UNESCAPED_UNICODE);
    exit;
}

function get_request_input(): array
{
    $contentType = $_SERVER['CONTENT_TYPE'] ?? '';
    if (stripos($contentType, 'application/json') !== false) {
        $raw = file_get_contents('php://input');
        if ($raw !== false && trim($raw) !== '') {
            $decoded = json_decode($raw, true);
            if (is_array($decoded)) {
                return $decoded;
            }
        }
    }
    return $_POST;
}

function require_user(PDO $pdo, int $userId): array
{
    if ($userId <= 0) {
        send_json(400, ['success' => false, 'message' => 'Valid user_id is required.']);
    }

    $stmt = $pdo->prepare('SELECT user_id, full_name, username, role FROM users WHERE user_id = ? LIMIT 1');
    $stmt->execute([$userId]);
    $user = $stmt->fetch();

    if (!$user) {
        send_json(404, ['success' => false, 'message' => 'User not found.']);
    }

    $user['user_id'] = (int)$user['user_id'];
    return $user;
}

function validate_and_save_pdf(array $file, string $uploadDir): string
{
    if (!isset($file['error']) || is_array($file['error'])) {
        send_json(400, ['success' => false, 'message' => 'Invalid file upload payload.']);
    }

    if ($file['error'] !== UPLOAD_ERR_OK) {
        $msg = match ($file['error']) {
            UPLOAD_ERR_INI_SIZE, UPLOAD_ERR_FORM_SIZE => 'Uploaded PDF exceeds maximum allowed size.',
            UPLOAD_ERR_NO_FILE => 'A PDF file is required.',
            default => 'Failed to upload PDF file (error code ' . $file['error'] . ').',
        };
        send_json(400, ['success' => false, 'message' => $msg]);
    }

    if (($file['size'] ?? 0) <= 0 || $file['size'] > MAX_PDF_BYTES) {
        send_json(400, ['success' => false, 'message' => 'PDF size must be between 1 byte and 20 MB.']);
    }

    $tmpName = $file['tmp_name'] ?? '';
    if (!is_uploaded_file($tmpName)) {
        send_json(400, ['success' => false, 'message' => 'Invalid uploaded file reference.']);
    }

    $origName = (string)($file['name'] ?? '');
    $ext = strtolower(pathinfo($origName, PATHINFO_EXTENSION));
    if ($ext !== 'pdf') {
        send_json(400, ['success' => false, 'message' => 'Only PDF (.pdf) files are allowed.']);
    }

    $fh = fopen($tmpName, 'rb');
    $header = $fh ? fread($fh, 5) : '';
    if ($fh) {
        fclose($fh);
    }
    if ($header !== '%PDF-') {
        send_json(400, ['success' => false, 'message' => 'Uploaded file is not a valid PDF document.']);
    }

    if (!is_dir($uploadDir) && !mkdir($uploadDir, 0775, true)) {
        send_json(500, ['success' => false, 'message' => 'Server failed to create uploads directory.']);
    }

    $safeFilename = sprintf('req_%s_%s.pdf', date('Ymd_His'), bin2hex(random_bytes(5)));
    $destination = $uploadDir . DIRECTORY_SEPARATOR . $safeFilename;

    if (!move_uploaded_file($tmpName, $destination)) {
        send_json(500, ['success' => false, 'message' => 'Failed to store uploaded PDF on server.']);
    }

    return 'uploads/' . $safeFilename;
}

function validate_and_finalize_chunked_pdf(string $uploadIdRaw, string $origName, int $totalChunks, string $uploadDir): string
{
    $uploadId = preg_replace('/[^a-zA-Z0-9_\-]/', '', $uploadIdRaw);
    if ($uploadId === '' || $totalChunks <= 0 || $totalChunks > 1000) {
        send_json(400, ['success' => false, 'message' => 'Invalid chunked upload metadata.']);
    }

    $ext = strtolower(pathinfo($origName, PATHINFO_EXTENSION));
    if ($ext !== 'pdf') {
        send_json(400, ['success' => false, 'message' => 'Only PDF (.pdf) files are allowed.']);
    }

    $chunkDir = $uploadDir . DIRECTORY_SEPARATOR . 'chunks' . DIRECTORY_SEPARATOR . $uploadId;
    if (!is_dir($chunkDir)) {
        send_json(400, ['success' => false, 'message' => 'Uploaded PDF chunks were not found on server.']);
    }

    if (!is_dir($uploadDir) && !mkdir($uploadDir, 0775, true)) {
        send_json(500, ['success' => false, 'message' => 'Server failed to create uploads directory.']);
    }

    $safeFilename = sprintf('req_%s_%s.pdf', date('Ymd_His'), bin2hex(random_bytes(5)));
    $destination = $uploadDir . DIRECTORY_SEPARATOR . $safeFilename;

    $outHandle = fopen($destination, 'wb');
    if (!$outHandle) {
        send_json(500, ['success' => false, 'message' => 'Failed to create destination PDF file.']);
    }

    $totalBytes = 0;
    for ($i = 0; $i < $totalChunks; $i++) {
        $partPath = $chunkDir . DIRECTORY_SEPARATOR . sprintf('part_%05d', $i);
        if (!is_file($partPath)) {
            fclose($outHandle);
            @unlink($destination);
            send_json(400, ['success' => false, 'message' => "Missing PDF chunk #$i."]);
        }
        $data = file_get_contents($partPath);
        if ($data === false) {
            fclose($outHandle);
            @unlink($destination);
            send_json(500, ['success' => false, 'message' => "Failed reading PDF chunk #$i."]);
        }
        $totalBytes += strlen($data);
        if ($totalBytes > MAX_PDF_BYTES) {
            fclose($outHandle);
            @unlink($destination);
            send_json(400, ['success' => false, 'message' => 'Uploaded PDF exceeds maximum 20 MB size.']);
        }
        fwrite($outHandle, $data);
    }
    fclose($outHandle);

    // Clean up temporary chunk files
    for ($i = 0; $i < $totalChunks; $i++) {
        @unlink($chunkDir . DIRECTORY_SEPARATOR . sprintf('part_%05d', $i));
    }
    @rmdir($chunkDir);

    if ($totalBytes < 5) {
        @unlink($destination);
        send_json(400, ['success' => false, 'message' => 'Uploaded PDF file is empty.']);
    }

    $fh = fopen($destination, 'rb');
    $header = $fh ? fread($fh, 5) : '';
    if ($fh) {
        fclose($fh);
    }
    if ($header !== '%PDF-') {
        @unlink($destination);
        send_json(400, ['success' => false, 'message' => 'Uploaded file is not a valid PDF document.']);
    }

    return 'uploads/' . $safeFilename;
}

function format_request_row(array $row): array
{
    return [
        'request_id' => (int)$row['request_id'],
        'user_id' => (int)$row['user_id'],
        'requester_name' => $row['requester_name'] ?? null,
        'requester_username' => $row['requester_username'] ?? null,
        'document_title' => $row['document_title'],
        'page_count' => (int)$row['page_count'],
        'copies' => (int)$row['copies'],
        'print_mode' => $row['print_mode'],
        'file_path' => $row['file_path'],
        'status' => $row['status'],
        'created_at' => $row['created_at'],
        'deleted_at' => $row['deleted_at'],
    ];
}
