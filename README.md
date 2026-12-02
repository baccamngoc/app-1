# Thư Viện — Đọc Truyện Giấy Ấm

Ứng dụng đọc truyện Android hỗ trợ **MOBI, AZW3, EPUB, PDF, Word, TXT, HTML** và đọc trực tiếp bên trong tệp nén **ZIP, CBZ, 7Z, RAR** (không giải nén ra máy), đọc trực tuyến từ **Google Drive** hoặc tải Offline theo nhu cầu.

---

## 1. Đẩy lên GitHub là có APK tải ngay (không cần cấu hình phức tạp)

Tệp `.gitignore` đã loại trừ sẵn thư mục build, cache, APK và khóa bí mật, nên mỗi lần đẩy Git sẽ **chỉ gửi các tệp mã nguồn mới hoặc có thay đổi**.

Ngay khi bạn đẩy lên nhánh `main` (hoặc `master`), GitHub Actions sẽ **tự động**:
1. Build tệp `ThuVien-v1.0.x.apk` (dùng khóa mặc định nhất quán nếu bạn chưa cài Secrets riêng, hoặc bản Release tối ưu R8 nếu đã cài Secrets).
2. Tự gắn sẵn tên repo `owner/repo` của bạn vào trong app để tính năng tự kiểm tra cập nhật hoạt động ngay.
3. Tạo một bản **GitHub Release** công khai kèm tệp `.apk` và `version.json` để người dùng Android bấm tải về cài ngay.

```bash
git init
git add .
git commit -m "Initial commit: Thu Vien reader"
git branch -M main
git remote add origin https://github.com/<ten-cua-ban>/<ten-repo>.git
git push -u origin main
```

Sau khi push xong, vào tab **Releases** trên GitHub repo của bạn để tải hoặc gửi link `ThuVien-v1.0.1.apk` cho người dùng Android cài đặt.

---

## 2. Gửi trực tiếp tệp APK từ ngay bên trong ứng dụng

Nếu bạn đã cài ứng dụng trên một máy Android (từ AI Studio hoặc từ GitHub Releases), mở **Tài khoản & Dung lượng → Gửi file APK (.apk) cho máy khác** để gửi thẳng tệp cài đặt `.apk` qua Zalo, Telegram, Messenger hoặc Chia sẻ lân cận mà không cần mở trình duyệt.

---

## 3. Tự động cập nhật đè không cần xóa app

- Các bản build liên tiếp dùng chung chữ ký (cùng khóa mặc định hoặc cùng khóa phát hành riêng) và `versionCode` tự tăng sẽ **tự động cài đè giữ nguyên toàn bộ truyện Offline, tiến độ đọc và dấu trang**.
- Khi kiểm tra cập nhật trong app, nếu tệp APK đúng phiên bản mới đã được tải sẵn trong máy, ứng dụng bỏ qua tải lại và gọi trình cài đặt ngay.

### Tùy chọn nâng cao: Dùng khóa ký phát hành riêng (cho bản Release R8 nhỏ gọn nhất)

1. Tạo khóa ký 1 lần duy nhất:
   ```bash
   keytool -genkeypair -v -keystore upload-key.jks -alias upload \
     -keyalg RSA -keysize 2048 -validity 10000
   base64 -w 0 upload-key.jks
   ```
2. Thêm 3 Secrets vào **Settings → Secrets and variables → Actions** trên GitHub:
   - `SIGNING_KEYSTORE_BASE64`
   - `STORE_PASSWORD`
   - `KEY_PASSWORD`

> **Lưu ý**: Lần đầu chuyển từ bản dùng khóa mặc định sang bản dùng khóa ký riêng cần gỡ bản cũ một lần; từ các bản dùng chung khóa ký riêng về sau sẽ cài đè giữ nguyên dữ liệu vĩnh viễn.

### Bật đăng nhập Google & đồng bộ Firebase trên bản build GitHub

- Tệp `app/google-services.json` đã có sẵn trong dự án. Nếu đẩy lên kho GitHub riêng tư, bạn chỉ cần đảm bảo tệp `app/google-services.json` có mặt trong nhánh Git.
- Nếu kho GitHub công khai hoặc công cụ đẩy mã bỏ qua `app/google-services.json`, hãy thêm Secret `GOOGLE_SERVICES_JSON` (dán toàn bộ nội dung tệp `app/google-services.json`) hoặc `GOOGLE_SERVICES_JSON_B64` (chuỗi base64) trong **Settings → Secrets and variables → Actions** — workflow sẽ tự nạp lại trước khi build APK.
