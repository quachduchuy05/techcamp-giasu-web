# CoreLink Tutor

Web gia sư gồm 3 phân hệ: Phụ huynh, Gia sư, Quản trị. Spring Boot + Thymeleaf.

## Chạy

```
.\mvnw.cmd spring-boot:run
```

Mở http://localhost:8080. Dữ liệu lưu trong `data/` (H2), ảnh tải lên trong `uploads/`.

### Tài khoản thử (mật khẩu `123456`)

| Vai trò | Đăng nhập |
|---|---|
| Quản trị | `admin` |
| Phụ huynh | `0900000001` |
| Gia sư (đã duyệt) | `0900000002`, `0900000003` |
| Gia sư (chờ duyệt) | `0900000004` |

### Dùng SQL Server

Tạo database `giasu`, đặt biến môi trường `DB_USER`, `DB_PASSWORD`, `ADMIN_PASSWORD` rồi chạy:

```
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=sqlserver"
```

Profile này không tạo dữ liệu mẫu.

## Cấu trúc

| Thư mục (`src/main/java/techcamp/giasu`) | Nội dung |
|---|---|
| `model` | Bảng dữ liệu và các trạng thái |
| `repo` | Truy vấn |
| `service` | Ghép lớp, thông báo, lưu ảnh, dữ liệu mẫu |
| `controller` | Controller theo phân hệ |
| `config` | Phân quyền, xử lý lỗi |

Giao diện ở `src/main/resources/templates`, màu sắc ở `static/css/app.css`.

## Chưa làm / làm đơn giản

| Chức năng | Hiện trạng |
|---|---|
| Thu tiền, rút tiền, hoàn tiền | Để phase sau (theo tab Admin) |
| Đăng nhập OTP, Google | Chưa làm |
| Bài kiểm tra đầu vào, nút SOS | Chưa làm (ưu tiên Could) |
| Xác thực hai lớp cho admin | Chưa làm |
| Thông báo đẩy | Mới có thông báo trong web |
| Gợi ý gia sư bằng AI | Chấm điểm theo quy tắc |
| Điểm danh GPS | Chặn ngoài bán kính 100 m (chỉnh được), chỉ khi nơi học có toạ độ |
| Xuất báo cáo | CSV (mở bằng Excel), chưa có PDF |

## Trước khi đưa lên mạng

- Đặt `app.demo-data=false` và đổi mật khẩu admin.
- Chạy sau HTTPS: trình duyệt trên điện thoại chỉ cho lấy GPS khi có HTTPS.
- Đăng nhập sai 5 lần bị khóa 15 phút; bộ đếm nằm trong bộ nhớ, chạy nhiều máy chủ cần kho chung.
- Đặt `app.public-url` là tên miền thật để mã QR và link chia sẻ trỏ đúng.
- Điều khoản và chính sách bảo mật đang là bản nháp, cần người có chuyên môn duyệt.
- Ảnh CCCD đang lưu dạng file thường trên máy chủ, nên mã hóa và giới hạn quyền truy cập ổ đĩa.

## Kiểm thử

```
.\mvnw.cmd test
```

## Thử GPS trên điện thoại (HTTPS)

Tắt app đang chạy, rồi:

```
powershell -ExecutionPolicy Bypass -File .\chay-https.ps1
```

Một bản app mở hai cổng, dùng chung dữ liệu:

| Địa chỉ | Dùng ở đâu |
|---|---|
| `http://localhost:8080` | Trên chính máy chạy app. Không mở ra mạng. |
| `https://<IP máy>:8443` | Điện thoại cùng Wi-Fi. Script in ra địa chỉ. |

Chứng chỉ tự ký nên điện thoại sẽ cảnh báo, chỉ dùng để thử trong mạng nhà.

## Thông báo đẩy

Bấm **Bật thông báo** ở trang chính (phụ huynh, gia sư). Máy chủ cần ra được Internet.

- Hoạt động trên `http://localhost` và trên web có HTTPS **chứng chỉ hợp lệ**. Chứng chỉ tự ký thì không được.
- iPhone: phải bấm Chia sẻ → Thêm vào màn hình chính, rồi bật từ biểu tượng đó.
- Trình duyệt Brave: bật "Use Google services for push messaging".
- Khóa máy chủ tự sinh ở `data/vapid.txt`. Giữ lại khi chuyển máy, đổi khóa thì mọi thiết bị phải bật lại.
