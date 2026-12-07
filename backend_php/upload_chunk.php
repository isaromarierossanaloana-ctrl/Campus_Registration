<?php
declare(strict_types=1);

require_once __DIR__ . '/helpers.php';
apply_cors_headers();

if (($_SERVER['REQUEST_METHOD'] ?? '') !== 'POST') {
    send_json(405, ['success' => false, 'message' => 'Method not allowed. Use POST.']);
}

$uploadId = preg_replace('/[^a-zA-Z0-9_\-]/', '', (string)($_POST['upload_id'] ?? ''));
$chunkIndex = isset($_POST['chunk_index']) ? (int)$_POST['chunk_index'] : -1;
$totalChunks = isset($_POST['total_chunks']) ? (int)$_POST['total_chunks'] : 0;

if ($uploadId === '' || strlen($uploadId) < 8) {
    send_json(400, ['success' => false, 'message' => 'Valid upload_id is required.']);
}
if ($chunkIndex < 0 || $totalChunks <= 0 || $chunkIndex >= $totalChunks || $totalChunks > 1000) {
    send_json(400, ['success' => false, 'message' => 'Invalid chunk_index or total_chunks.']);
}
if (!isset($_FILES['chunk_file']) || ($_FILES['chunk_file']['error'] ?? UPLOAD_ERR_NO_FILE) !== UPLOAD_ERR_OK) {
    send_json(400, ['success' => false, 'message' => 'Chunk upload failed or missing chunk_file.']);
}

$chunkDir = UPLOAD_DIR . DIRECTORY_SEPARATOR . 'chunks' . DIRECTORY_SEPARATOR . $uploadId;
if (!is_dir($chunkDir) && !mkdir($chunkDir, 0775, true)) {
    send_json(500, ['success' => false, 'message' => 'Failed to create chunk directory.']);
}

$partPath = $chunkDir . DIRECTORY_SEPARATOR . sprintf('part_%05d', $chunkIndex);
$tmpName = $_FILES['chunk_file']['tmp_name'] ?? '';
if (!is_uploaded_file($tmpName) || !move_uploaded_file($tmpName, $partPath)) {
    send_json(500, ['success' => false, 'message' => 'Failed to store uploaded chunk.']);
}

send_json(200, [
    'success' => true,
    'upload_id' => $uploadId,
    'chunk_index' => $chunkIndex,
    'total_chunks' => $totalChunks,
]);
