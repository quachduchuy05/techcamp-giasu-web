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

## Tốc độ

Phần mã đã giảm số truy vấn mỗi trang, cho tệp tĩnh lưu đệm 30 ngày và không tạo phiên cho khách chỉ xem trang đăng nhập. Phần còn lại phụ thuộc vị trí đặt máy chủ và cơ sở dữ liệu, chỉ chỉnh được trên Vercel và Neon:

1. **Đặt app và database cùng khu vực, gần người dùng.** Mỗi trang gọi cơ sở dữ liệu vài lần nối tiếp nên khoảng cách giữa hai nơi nhân lên theo từng lần gọi.
   - Xem app đang chạy ở đâu: mở trang bất kỳ, xem tiêu đề phản hồi `X-Vercel-Id`. Dạng `hkg1::iad1::...` nghĩa là người dùng vào cổng Hồng Kông nhưng app chạy ở `iad1` (Washington, Mỹ).
   - Đổi vùng chạy của project về Singapore (`sin1`) hoặc nơi gần nhất có sẵn: **Settings → Functions/Compute → Region**.
   - Neon: tạo database ở vùng Singapore (AWS `ap-southeast-1`). Không đổi vùng được cho database có sẵn, phải tạo mới rồi chuyển dữ liệu.
2. **Lần mở đầu tiên sau khi app ngủ luôn chậm** do phải khởi động lại Java và Neon đánh thức máy cơ sở dữ liệu. Không nên ping giữ thức nếu dùng gói miễn phí vì tốn giờ chạy.
3. Sau khi đổi, đo lại bằng: `curl -s -o /dev/null -w "%{time_starttransfer}\n" https://<tên-miền>/login`, chạy 3 lần và bỏ lần đầu.
