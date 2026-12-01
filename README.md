# Mực Giấy — Đọc Truyện Giấy Ấm

Ứng dụng đọc truyện Android hỗ trợ **MOBI, AZW3, EPUB, PDF, Word, TXT, HTML** và đọc trực tiếp bên trong tệp nén **ZIP, CBZ, 7Z, RAR** (không giải nén ra máy), đọc trực tuyến từ **Google Drive** hoặc tải Offline theo nhu cầu.

---

## 1. Đẩy mã nguồn lên GitHub (chỉ gửi tệp mới / thay đổi)

Tệp `.gitignore` đã loại trừ sẵn toàn bộ thư mục build, cache, APK và khóa bí mật, nên khi đẩy Git sẽ **chỉ ghi nhận các tệp mã nguồn mới hoặc có thay đổi**:

```bash
git init
git add .
git commit -m "Initial commit: Muc Giay reader"
git branch -M main
git remote add origin https://github.com/<ten-cua-ban>/<ten-repo>.git
git push -u origin main
```

Những lần sau khi sửa code, chỉ cần:

```bash
git add .
git commit -m "Mô tả thay đổi"
git push
```

---

## 2. Cấu hình khóa ký cố định 1 lần (bắt buộc để cập nhật đè không cần xóa app)

Android chỉ cho phép cài đè bản mới lên bản cũ **giữ nguyên toàn bộ truyện, cài đặt và đăng nhập** khi tất cả bản APK dùng **cùng một khóa ký** (`alias: upload`) và `versionCode` tăng dần.

### Bước 1: Tạo tệp khóa ký `upload-key.jks` (chỉ làm 1 lần và giữ bản sao an toàn)

```bash
keytool -genkeypair -v -keystore upload-key.jks -alias upload \
  -keyalg RSA -keysize 2048 -validity 10000
```

Chuyển sang chuỗi Base64 để đưa vào GitHub Secrets:

```bash
base64 -w 0 upload-key.jks
```

### Bước 2: Thêm 3 Secrets vào GitHub Repo (`Settings → Secrets and variables → Actions`)

1. `SIGNING_KEYSTORE_BASE64`: Chuỗi Base64 vừa xuất ở trên
2. `STORE_PASSWORD`: Mật khẩu keystore bạn vừa đặt
3. `KEY_PASSWORD`: Mật khẩu key alias `upload` (thường giống `STORE_PASSWORD`)

> **Lưu ý**: Không commit tệp `upload-key.jks` lên Git.

---

## 3. Tự động build & phát hành tệp APK lên GitHub Releases

Mỗi khi muốn phát hành phiên bản mới cho người dùng Android:

- **Cách 1 (Gắn tag phiên bản)**:
  ```bash
  git tag v1.0.1
  git push origin v1.0.1
  ```
- **Cách 2 (Chạy trực tiếp trên web GitHub)**: Vào tab **Actions → Build & Release APK → Run workflow**.

GitHub Actions sẽ tự động build bản Release APK đã tối ưu R8, ký bằng khóa cố định, tạo `version.json` và đăng lên mục **Releases**.

---

## 4. Cách người dùng Android tải và tự cập nhật

1. Người dùng mới tải tệp `MucGiay-vX.Y.Z.apk` từ trang **Releases** trên GitHub về điện thoại và cài đặt.
2. Khi có phiên bản mới trên GitHub Releases:
   - Mở **Mực Giấy → Tài khoản & Dung lượng → Phiên bản & Cập nhật GitHub** (hoặc thông báo cập nhật tự động khi mở app).
   - Ứng dụng kiểm tra `version.json`, **chỉ tải về nếu phiên bản mới chưa có sẵn trong máy**, sau đó gọi trình cài đặt Android để **cập nhật đè trực tiếp mà không cần xóa ứng dụng cũ**.
