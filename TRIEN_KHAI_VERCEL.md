# Triển khai lên Vercel

App chạy trong container theo file `Dockerfile.vercel`. Dữ liệu, ảnh và phiên đăng nhập lưu trong PostgreSQL.

## Các bước

1. Trên Vercel, chọn **Add New → Project** và nối repo GitHub `techcamp-giasu-web`.
2. Vào **Storage**, tạo database **Neon (Postgres)** và gắn vào dự án. Vercel tự đặt các biến `PGHOST`, `PGUSER`, `PGPASSWORD`, `PGDATABASE`.
3. Vào **Settings → Environment Variables**, thêm `ADMIN_PASSWORD` (từ 10 ký tự, không dùng lại mật khẩu khác). Chọn cả Production và Preview.
4. Chọn nhánh chạy:
   - Muốn địa chỉ chính chạy `develop`: **Settings → Environments → Production → Branch Tracking** → `develop`.
   - Hoặc để nguyên `main`: mỗi lần đẩy `develop`, Vercel tự tạo một địa chỉ xem trước.
5. Bấm **Deploy**, rồi đăng nhập bằng tài khoản `admin` với mật khẩu vừa đặt.

## Điều cần biết

- Bản trên Vercel **không có dữ liệu mẫu**. Tự đăng ký phụ huynh, gia sư rồi vào admin duyệt.
- Không dùng chung database giữa Preview và Production nếu có người dùng thật.
- App tự tắt khi không ai dùng, lần mở đầu tiên sau đó phải đợi khởi động.
- Địa chỉ xem trước có thể đòi đăng nhập Vercel (Deployment Protection). Tắt trong Settings nếu muốn người khác xem.
- Ảnh CCCD nằm trong database. Giới hạn người được truy cập Neon.

## Biến môi trường khác (không bắt buộc)

| Biến | Dùng để |
|---|---|
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | Dùng PostgreSQL khác thay cho Neon (`DB_URL` dạng `jdbc:postgresql://...`) |
| `APP_PUBLICURL` | Tên miền dùng cho mã QR và link chia sẻ, ví dụ `https://tenmien.vn` |
