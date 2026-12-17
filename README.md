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

## Chức năng hiện có

| Chức năng | Hiện trạng |
|---|---|
| Thu tiền, rút tiền, hoàn tiền | Để phase sau (theo tab Admin) |
| Đăng nhập SMS OTP, Google | Chưa tích hợp nhà cung cấp; đăng nhập bằng mật khẩu |
| Bài kiểm tra đầu vào | Ngân hàng câu hỏi theo môn, làm bài, chấm điểm và xem kết quả khi duyệt |
| Nút SOS | Có cấu hình bật/tắt, tạo phiếu ưu tiên cho CSKH |
| Xác thực hai lớp cho admin | TOTP qua ứng dụng xác thực, cấu hình tại Tài khoản; mã tự đổi theo thời gian |
| Thông báo đẩy | Web Push, đăng ký thiết bị và gửi thông báo; có gửi nhóm và hẹn giờ |
| Gợi ý gia sư bằng AI | Chấm điểm theo quy tắc |
| Điểm danh GPS | Chặn ngoài bán kính 100 m (chỉnh được), chỉ khi nơi học có toạ độ |
| Xuất báo cáo | CSV, Excel `.xlsx`; PDF qua trang báo cáo → In / lưu PDF |
| Hồ sơ phụ huynh | Nhiều người học, ngày sinh, đồng ý xử lý dữ liệu, người học mặc định và nơi học có tọa độ |
| Tìm gia sư | Radar/GPS, môn, cấp học, chương trình, học thử, học phí; sắp xếp gần nhất/giá/đánh giá |
| Phiên bản pháp lý | Lưu lịch sử, đặt số phiên bản và ngày hiệu lực; chỉ công khai phiên bản đã có hiệu lực |

## Đối chiếu bộ 47 ảnh giao diện ngày 15–16/12/2026

Các màn hình điện thoại và máy tính dùng chung nghiệp vụ, bố cục tự đổi theo kích thước. Bảng này ghi đường dẫn và hành vi thực tế, không cam kết trùng từng pixel với ảnh mẫu. Dữ liệu thống kê lấy từ database nên khác số minh họa trong ảnh.

| Ảnh | Màn hình / đường dẫn | Chức năng đã nối |
|---|---|---|
| 1–2 | Trang chủ `/` | Điều hướng, đăng ký, đăng nhập, ảnh và CSS; thêm phiên bản URL CSS để tránh dùng bản lưu cũ |
| 3 | Điều hướng `/quet` | Chuyển đúng vai trò; xử lý yêu cầu quay lại sau đăng nhập; trang lỗi 403/404 thân thiện |
| 4 | Radar `/ph/quet` | GPS, chọn vị trí trên bản đồ, bán kính, bộ lọc, đánh giá và liên kết hồ sơ; radar vẫn chạy nếu thư viện bản đồ không tải được |
| 5 | `/login?quantri`, `/xac-thuc` | Đăng nhập quản trị, hiện mật khẩu, xác thực TOTP; tách thành hai bước, không có gửi lại mã SMS |
| 6, 22 | `/admin` | KPI, hàng việc, biểu đồ 7 ngày, phễu hồ sơ; thời gian chờ dùng cấu hình vận hành |
| 7 | `/admin/them` | Menu quản trị trên điện thoại, tài khoản, đăng xuất và liên kết chức năng |
| 8, 23 | `/admin/duyet` | Tìm hồ sơ, môn, ngày nộp, người duyệt, SLA, trạng thái và phân công |
| 9, 24 | `/admin/duyet/gia-su/{id}` | Đối chiếu CCCD, bằng cấp, cam kết, bài kiểm tra và các chặng duyệt |
| 10 | `/admin/duyet/gia-su/{id}/bo-sung` | Chọn mục thiếu, ghi chú, gửi yêu cầu bổ sung và thông báo gia sư |
| 11 | `/admin/duyet/gia-su/{id}/ket-luan` | Đạt/không đạt, điều kiện duyệt, lý do, thời gian chờ nộp lại |
| 12, 41 | `/admin/lich-moi-gap` | Tuần/ngày, mở khung, mời, xác nhận, có mặt/vắng, hủy; chặn tính lặp lần vắng |
| 13 | `/admin/thay-doi-ho-so` | So sánh trước/sau, duyệt/từ chối kèm lý do |
| 14, 37 | `/admin/nguoi-dung` | Phụ huynh, người học, gia sư; tìm kiếm, trạng thái, xác minh, khu vực |
| 15, 38 | `/admin/nguoi-dung/{id}` | Chi tiết, lịch sử vi phạm, cảnh cáo/hạ hạng/tạm khóa/khóa vĩnh viễn, mở khóa theo quyền |
| 16 | `/admin/yeu-cau-xoa` | Xác thực bằng mật khẩu khi gửi, theo dõi 72 giờ, từ chối hoặc xóa; chặn khi còn buổi học đang chờ/đang diễn ra |
| 17, 39 | `/admin/quan-tri-vien` | Tạo tài khoản bằng tên/email/số điện thoại, vai trò, khóa, trạng thái 2FA và ma trận quyền |
| 18, 40 | `/admin/nhat-ky` | Lọc loại, từ khóa, người thao tác, thời gian và xuất CSV đúng cột |
| 19, 25 | `/admin/yeu-cau/{id}` | Radar 500 m/1 km, ứng viên theo môn/cấp/chương trình/lịch/hạng, gửi lời mời; gia sư xác nhận mới chốt ghép |
| 20–21, 26 | `/admin/buoi-hoc`, `/{id}` | Tìm kiếm, trạng thái, báo cáo trễ theo cấu hình, nhắc từng người/tất cả, xem GPS/báo cáo và điều chỉnh có lý do |
| 27–28, 42 | `/admin/phieu`, `/{id}` | SOS, lọc loại/tìm phiếu, phân công, chứng cứ, phản hồi, nhắc nhở, đổi gia sư, chuyển chế tài |
| 29 | `/admin/tranh-chap` | Xem tin nhắn qua phiếu, chọn khoảng ngày, hiển thị phạm vi và ghi nhật ký truy cập |
| 30 | `/admin/danh-gia` | Bị báo cáo/tất cả/đã ẩn; ẩn, hiện lại hoặc bỏ báo cáo và giữ đánh giá |
| 31 | `/admin/thong-bao` | Nhóm phụ huynh/gia sư, loại, tiêu đề, nội dung, gửi ngay/hẹn giờ và lịch sử |
| 32 | `/admin/danh-muc` | Môn/cấp/chương trình/khu vực/tòa nhà; thêm, sửa, ẩn/hiện, kiểm tra tham chiếu khi xóa |
| 33 | `/admin/cau-hinh` | Bán kính, thời gian chờ, hạn báo cáo, SLA, nộp lại, số lần vắng và lưu nhật ký |
| 34, 43 | `/admin/phap-ly`, `/phap-ly/{page}` | Sửa nội dung, lịch sử phiên bản, ngày hiệu lực và ba trang công khai |
| 35 | `/admin/cau-hoi` | Tiêu chí hạng, ngân hàng câu hỏi, thêm/xóa, số câu theo môn |
| 36 | `/admin/thong-ke` | Chất lượng/tuyển dụng, thời gian duyệt thực tế, lý do không đạt, Excel và in PDF; bản ghi cũ chưa có ngày kết luận không được tính vào thời gian trung bình |
| 44–45 | `/ph/ho-so` | Form ba bước, nhiều người học, chọn mặc định, sửa nơi học, dừng nhận đề nghị và đăng xuất |
| 46 | `/gia-su` | Từ khóa, môn/cấp/chương trình, học phí, học thử, khoảng cách và sắp xếp |
| 47 | `/gia-su/{id}` | Hồ sơ, thành tích, đánh giá, lịch rảnh, nhắn tin, mời dạy và học thử cho người học được chọn |

Người học đã chọn được giữ trong yêu cầu, buổi học ghép và các buổi gia sư thêm tiếp. Xóa dữ liệu ẩn danh người học, địa chỉ/vị trí và thông tin cá nhân liên quan, xóa tin nhắn/ảnh; giữ bản ghi vận hành tối thiểu. Thao tác xóa dữ liệu không thể hoàn tác.

## Trước khi đưa lên mạng

- Đặt `app.demo-data=false` và đổi mật khẩu admin.
- Chạy sau HTTPS: trình duyệt trên điện thoại chỉ cho lấy GPS khi có HTTPS.
- Đăng nhập sai 5 lần bị khóa 15 phút theo tài khoản và địa chỉ; bộ đếm được lưu trong database.
- Đặt `app.public-url` là tên miền thật để mã QR và link chia sẻ trỏ đúng.
- Điều khoản và chính sách bảo mật đang là bản nháp, cần người có chuyên môn duyệt.
- Ảnh CCCD đang lưu dạng file thường trên máy chủ, nên mã hóa và giới hạn quyền truy cập ổ đĩa.

## Kiểm thử

```
.\mvnw.cmd test
```

`GiasuApplicationTests` kiểm tra luồng nghiệp vụ qua MockMvc, `PostgresTests` chạy lại trên PostgreSQL nhúng, `InterfaceFunctionsTests` kiểm tra người học, bộ lọc, ngày hiệu lực, phạm vi xem tin nhắn, xuất nhật ký và xóa dữ liệu. Web Push có bài kiểm tra mã hóa riêng.

Kiểm tra trình duyệt bằng `src/test/ui/screens.cjs`: đặt `PLAYWRIGHT_MODULE` tới gói `playwright-core` đã cài, chạy bản thử tại `http://localhost:18080` với dữ liệu mẫu, rồi chạy `node src/test/ui/screens.cjs`. Có thể đổi địa chỉ bằng `UI_BASE_URL`. Script ghi ảnh máy tính/điện thoại và kết quả vào `target/ui-review/`; không dùng với dữ liệu thật vì có gửi form thêm người học thử.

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
