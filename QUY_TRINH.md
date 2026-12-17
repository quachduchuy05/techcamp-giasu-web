# Quy trình làm việc với Git

## Các nhánh

| Nhánh | Dùng để | Tách từ | Gộp vào |
|---|---|---|---|
| `main` | Bản chạy ổn định | | |
| `develop` | Nhánh phát triển chung | `main` | `main` |
| `tinh-nang/<ten>` | Thêm chức năng | `develop` | `develop` |
| `sua-loi/<ten>` | Sửa lỗi | `develop` | `develop` |
| `xoa/<ten>` | Xóa chức năng, mã thừa | `develop` | `develop` |

Tên nhánh viết không dấu, nối bằng gạch ngang. Ví dụ: `sua-loi/diem-danh-gps`.

Không commit thẳng vào `main`.

## Làm một việc mới

```
git checkout develop
git pull
git checkout -b sua-loi/ten-loi

# sửa code, rồi:
git add -A
git commit -m "Sửa lỗi ..."

git checkout develop
git merge --no-ff sua-loi/ten-loi -m "Gộp nhánh sua-loi/ten-loi vào develop"
git push origin develop sua-loi/ten-loi
```

## Đưa lên main

Chỉ gộp khi **đủ cả bốn** điều kiện:

1. `.\mvnw.cmd test` chạy qua trên nhánh `develop`.
2. Mục "Kiểm tra" trên GitHub Actions của `develop` có dấu xanh.
3. Đã chạy app, bấm thử các chức năng vừa sửa và không thấy lỗi.
4. Người dùng đã cho phép rõ ràng việc gộp vào `main`. Yêu cầu commit hoặc đẩy lên `develop` không phải là sự cho phép gộp vào `main`.

```
git checkout main
git pull
git merge --no-ff develop -m "Gộp develop vào main: <nội dung>"
git push origin main
git checkout develop
```

## Quy ước commit

- Viết bằng tiếng Việt, nói rõ đã làm gì.
- Bắt đầu bằng động từ: Thêm, Sửa, Xóa, Cập nhật.
- Không thêm dòng đồng tác giả của công cụ AI.
