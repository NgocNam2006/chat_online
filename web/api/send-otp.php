<?php
/**
 * Chat Online Web (hongocnam.id.vn) — Email OTP Sender Endpoint
 * Supports DirectAdmin native PHP mail() and optional Gmail SMTP via smtp_config.php
 */
header('Content-Type: application/json; charset=utf-8');
header('Cache-Control: no-store, no-cache, must-revalidate');

if ($_SERVER['REQUEST_METHOD'] !== 'POST') {
    http_response_code(405);
    echo json_encode(['ok' => false, 'error' => 'Method not allowed']);
    exit;
}

$raw = file_get_contents('php://input');
$data = json_decode($raw, true);
if (!is_array($data)) {
    http_response_code(400);
    echo json_encode(['ok' => false, 'error' => 'Dữ liệu không hợp lệ']);
    exit;
}

$toEmail = trim((string)($data['email'] ?? ''));
$otp = preg_replace('/[^0-9]/', '', (string)($data['otp'] ?? ''));
$purpose = trim((string)($data['purpose'] ?? 'REGISTER'));
$recipientName = trim((string)($data['recipientName'] ?? 'Bạn'));

if (!filter_var($toEmail, FILTER_VALIDATE_EMAIL)) {
    http_response_code(400);
    echo json_encode(['ok' => false, 'error' => 'Địa chỉ Email không hợp lệ']);
    exit;
}
if (strlen($otp) !== 6) {
    http_response_code(400);
    echo json_encode(['ok' => false, 'error' => 'Mã OTP phải gồm 6 chữ số']);
    exit;
}

$isReset = ($purpose === 'RESET_PASSWORD');
$subjectText = $isReset
    ? "[Chat Online] Mã khôi phục mật khẩu: $otp"
    : "[Chat Online] Mã xác nhận đăng ký tài khoản: $otp";
$actionTitle = $isReset ? 'Khôi phục mật khẩu' : 'Xác minh đăng ký tài khoản';
$safeName = htmlspecialchars($recipientName !== '' ? $recipientName : 'Bạn', ENT_QUOTES, 'UTF-8');

$htmlBody = "<!DOCTYPE html><html lang=\"vi\"><head><meta charset=\"UTF-8\"></head>"
    . "<body style=\"margin:0;padding:20px;background:#f0f2f5;font-family:Arial,sans-serif;color:#0f172a;\">"
    . "<div style=\"max-width:480px;margin:0 auto;background:#ffffff;border-radius:16px;padding:24px;border:1px solid #e2e8f0;\">"
    . "<h2 style=\"margin:0 0 8px;color:#1877f2;\">Chat Online • hongocnam.id.vn</h2>"
    . "<p style=\"margin:0 0 14px;color:#475569;font-size:14px;\">Xin chào <strong>{$safeName}</strong>,</p>"
    . "<p style=\"margin:0 0 16px;font-size:14px;\">Đây là mã xác nhận <strong>{$actionTitle}</strong> của bạn (có hiệu lực trong 5 phút):</p>"
    . "<div style=\"text-align:center;margin:18px 0;\">"
    . "<span style=\"display:inline-block;font-size:32px;font-weight:800;letter-spacing:8px;color:#1877f2;background:#eff6ff;padding:12px 24px;border-radius:12px;border:1px solid #bfdbfe;\">{$otp}</span>"
    . "</div>"
    . "<p style=\"margin:14px 0 0;font-size:12px;color:#64748b;\">Tuyệt đối không chia sẻ mã này cho bất kỳ ai. Nếu bạn không yêu cầu, hãy bỏ qua email này.</p>"
    . "</div></body></html>";

$encodedSubject = '=?UTF-8?B?' . base64_encode($subjectText) . '?=';
$fromEmail = 'no-reply@hongocnam.id.vn';

// Optional Gmail SMTP if smtp_config.php exists
$smtpCfgFile = __DIR__ . '/smtp_config.php';
if (file_exists($smtpCfgFile)) {
    $cfg = include $smtpCfgFile;
    if (!empty($cfg['email']) && !empty($cfg['password'])) {
        $sentSmtp = sendViaGmailSmtp($cfg['email'], $cfg['password'], $toEmail, $encodedSubject, $htmlBody);
        if ($sentSmtp) {
            echo json_encode(['ok' => true, 'via' => 'smtp']);
            exit;
        }
    }
}

// Primary DirectAdmin PHP mail()
$headers = [
    'MIME-Version: 1.0',
    'Content-Type: text/html; charset=UTF-8',
    "From: Chat Online <{$fromEmail}>",
    "Reply-To: {$fromEmail}",
    'X-Mailer: PHP/' . phpversion()
];

$sent = @mail($toEmail, $encodedSubject, $htmlBody, implode("\r\n", $headers));
if ($sent) {
    echo json_encode(['ok' => true, 'via' => 'mail']);
} else {
    http_response_code(500);
    echo json_encode(['ok' => false, 'error' => 'Máy chủ chưa gửi được email lúc này. Vui lòng thử lại sau!']);
}

function sendViaGmailSmtp($user, $pass, $to, $encodedSubject, $htmlBody) {
    $fp = @fsockopen('ssl://smtp.gmail.com', 465, $errno, $errstr, 12);
    if (!$fp) return false;
    $read = function () use ($fp) {
        $out = '';
        while ($line = fgets($fp, 515)) {
            $out .= $line;
            if (substr($line, 3, 1) === ' ') break;
        }
        return $out;
    };
    $cmd = function ($c) use ($fp, $read) {
        fwrite($fp, $c . "\r\n");
        return $read();
    };
    $read();
    $cmd('EHLO hongocnam.id.vn');
    $cmd('AUTH LOGIN');
    $cmd(base64_encode($user));
    $authRes = $cmd(base64_encode($pass));
    if (strpos($authRes, '235') !== 0) { fclose($fp); return false; }
    $cmd("MAIL FROM:<{$user}>");
    $cmd("RCPT TO:<{$to}>");
    $cmd('DATA');
    $msg = "From: Chat Online <{$user}>\r\n"
         . "To: <{$to}>\r\n"
         . "Subject: {$encodedSubject}\r\n"
         . "MIME-Version: 1.0\r\n"
         . "Content-Type: text/html; charset=UTF-8\r\n\r\n"
         . $htmlBody . "\r\n.";
    $dataRes = $cmd($msg);
    $cmd('QUIT');
    fclose($fp);
    return strpos($dataRes, '250') === 0;
}
