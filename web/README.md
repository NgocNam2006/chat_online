# Chat Online Web — DirectAdmin (`hongocnam.id.vn`)

Phiên bản Web của **Chat Online**, sử dụng **cùng cơ sở dữ liệu Firebase Firestore (`calendar-b3db0`)** với ứng dụng Android (đồng bộ tài khoản, mật khẩu SHA-256, bài viết, Tin 24h, Chat Chung/Riêng, Trang, Ví/Voucher, Thông báo và phân quyền Guest/Admin theo thời gian thực).

## Cấu trúc thư mục
- `index.html` — Trang chính SPA (responsive desktop 3 cột + mobile).
- `config.js` — Cấu hình Firebase (`projectId: "calendar-b3db0"`).
- `.htaccess` — Tự động chuyển hướng HTTPS, bật nén GZIP, cache tĩnh và SPA fallback cho DirectAdmin (Apache).
- `manifest.json` — Cấu hình PWA cho `hongocnam.id.vn`.
- `css/style.css` — Giao diện phong cách Facebook hỗ trợ Sáng/Tối.
- `js/firebase-service.js` — Lớp kết nối Firebase Firestore v10 (ESM CDN, không cần Node.js/build server).
- `js/app.js` — Logic ứng dụng web đầy đủ.

## Hướng dẫn đưa lên DirectAdmin (`hongocnam.id.vn`)

1. **Lấy Firebase Web API Key:**
   - Vào [Firebase Console](https://console.firebase.google.com/) → chọn project **`calendar-b3db0`** → **Project Settings** → mục **General** → copy **Web API Key** (`AIzaSy...`).
   - Mở `config.js` và thay `PASTE_YOUR_FIREBASE_WEB_API_KEY_HERE` bằng Web API Key của bạn.
   - (Tùy chọn) Trong Firebase Console → **Authentication → Settings → Authorized domains**, thêm `hongocnam.id.vn` và `www.hongocnam.id.vn`.

2. **Upload lên DirectAdmin:**
   - Đăng nhập DirectAdmin → **File Manager** → vào thư mục `domains/hongocnam.id.vn/public_html/`.
   - Upload toàn bộ file trong thư mục `web/` (hoặc upload file nén `chat_online_web_hongocnam.id.vn.zip` rồi bấm **Extract** ngay trong `public_html/`).
   - Đảm bảo file `index.html`, `config.js`, `.htaccess` nằm trực tiếp trong `public_html/`.

3. **Bật SSL (HTTPS) trên DirectAdmin:**
   - Vào **SSL Certificates** → chọn **Free & automatic certificate from Let's Encrypt** cho `hongocnam.id.vn` và `www.hongocnam.id.vn`.
   - Truy cập `https://hongocnam.id.vn` để sử dụng ngay!
