package techcamp.giasu.service;

/** Lỗi nghiệp vụ: hiển thị thông báo cho người dùng và quay lại trang trước. */
public class BizException extends RuntimeException {
    public BizException(String message) { super(message); }
}
