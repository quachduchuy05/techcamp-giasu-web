package techcamp.giasu.model;

public final class Types {
    private Types() {}

    public interface Labeled { String getLabel(); }

    public enum Role implements Labeled {
        PARENT("Phụ huynh"), TUTOR("Gia sư"), ADMIN("Quản trị");
        private final String label; Role(String l) { label = l; } public String getLabel() { return label; }
    }
    public enum AdminRole implements Labeled {
        SUPER("Super admin"), REVIEWER("Duyệt hồ sơ"), SUPPORT("CSKH");
        private final String label; AdminRole(String l) { label = l; } public String getLabel() { return label; }
    }
    /** Sáu tầng xác minh gia sư; hiển thị cho phụ huynh dưới dạng "đã qua N/6 tầng". */
    public enum VerifyLayer implements Labeled {
        ACCOUNT("Tài khoản"), IDENTITY("Danh tính (CCCD)"), DEGREE("Văn bằng, chứng chỉ"), EXPERTISE("Năng lực chuyên môn"), INTERVIEW("Phỏng vấn tại văn phòng"), CONTRACT("Ký hợp đồng");
        private final String label; VerifyLayer(String l) { label = l; } public String getLabel() { return label; }
    }
    public enum LayerState implements Labeled {
        DONE("Đã xác minh"), PENDING("Đang xử lý"), FAILED("Chưa đạt"), TODO("Chưa thực hiện");
        private final String label; LayerState(String l) { label = l; } public String getLabel() { return label; }
    }
    public enum CheckResult implements Labeled {
        PASSED("Khớp"), FAILED("Không khớp");
        private final String label; CheckResult(String l) { label = l; } public String getLabel() { return label; }
    }
    public enum Approval implements Labeled {
        NONE("Chưa gửi"), PENDING("Chờ duyệt"), APPROVED("Đã duyệt"), REJECTED("Bị từ chối");
        private final String label; Approval(String l) { label = l; } public String getLabel() { return label; }
    }
    public enum ViolationLevel implements Labeled {
        WARNING("Cảnh cáo"), DEMOTE("Hạ hạng"), TEMP_LOCK("Tạm khóa"), PERMANENT_LOCK("Khóa vĩnh viễn");
        private final String label; ViolationLevel(String l) { label = l; } public String getLabel() { return label; }
    }
    public enum TutorRank implements Labeled {
        STANDARD("Tiêu chuẩn"), GOOD("Giỏi"), EXCELLENT("Xuất sắc");
        private final String label; TutorRank(String l) { label = l; } public String getLabel() { return label; }
    }
    public enum RequestType implements Labeled {
        ROUTE("Học theo lộ trình"), INSTANT("Học ngay");
        private final String label; RequestType(String l) { label = l; } public String getLabel() { return label; }
    }
    public enum RequestStatus implements Labeled {
        OPEN("Đang tìm gia sư"), MATCHED("Đã ghép"), CANCELLED("Đã hủy");
        private final String label; RequestStatus(String l) { label = l; } public String getLabel() { return label; }
    }
    public enum InviteStatus implements Labeled {
        PENDING("Chờ trả lời"), ACCEPTED("Đã nhận"), DECLINED("Đã từ chối");
        private final String label; InviteStatus(String l) { label = l; } public String getLabel() { return label; }
    }
    public enum LessonType implements Labeled {
        ROUTE("Theo lộ trình"), INSTANT("Học ngay"), TRIAL("Học thử");
        private final String label; LessonType(String l) { label = l; } public String getLabel() { return label; }
    }
    public enum LessonStatus implements Labeled {
        REQUESTED("Chờ xác nhận"), UPCOMING("Sắp tới"), ONGOING("Đang học"), DONE("Hoàn thành"), CANCELLED("Đã hủy");
        private final String label; LessonStatus(String l) { label = l; } public String getLabel() { return label; }
    }
    public enum TopicStatus implements Labeled {
        NOT_STARTED("Chưa học"), LEARNING("Đang học"), DONE("Đã xong");
        private final String label; TopicStatus(String l) { label = l; } public String getLabel() { return label; }
    }
    public enum SchoolConfirm implements Labeled {
        NONE("Chưa gửi trường"), REQUESTED("Chờ trường xác nhận"), CONFIRMED("Trường đã xác nhận"), DENIED("Trường không xác nhận");
        private final String label; SchoolConfirm(String l) { label = l; } public String getLabel() { return label; }
    }
    public enum TicketType implements Labeled {
        SUPPORT("Yêu cầu hỗ trợ"), VIOLATION("Báo cáo vi phạm"), DISPUTE("Khiếu nại buổi học"), DELETE_ACCOUNT("Xóa tài khoản");
        private final String label; TicketType(String l) { label = l; } public String getLabel() { return label; }
    }
    public enum TicketStatus implements Labeled {
        NEW("Mới"), PROCESSING("Đang xử lý"), DONE("Đã xử lý");
        private final String label; TicketStatus(String l) { label = l; } public String getLabel() { return label; }
    }
    /** Chặng trong quy trình duyệt hồ sơ gia sư. */
    public enum ReviewStage implements Labeled {
        SUBMITTED("Đã nộp"), REVIEWING("Đang xét"), SUPPLEMENT("Cần bổ sung"), INVITED("Mời gặp"), PASSED("Đạt"), FAILED("Không đạt");
        private final String label; ReviewStage(String l) { label = l; } public String getLabel() { return label; }
        public boolean isOpen() { return this != PASSED && this != FAILED; }
    }
    public enum SlotStatus implements Labeled {
        OPEN("Trống"), INVITED("Chờ phản hồi"), CONFIRMED("Đã xác nhận"), ATTENDED("Có mặt"), ABSENT("Vắng mặt");
        private final String label; SlotStatus(String l) { label = l; } public String getLabel() { return label; }
    }
    public enum ChangeStatus implements Labeled {
        PENDING("Chờ duyệt"), APPROVED("Đã duyệt"), REJECTED("Từ chối");
        private final String label; ChangeStatus(String l) { label = l; } public String getLabel() { return label; }
    }
    public enum ErasureStatus implements Labeled {
        PENDING("Chờ xử lý"), DONE("Đã xóa"), REJECTED("Đã từ chối");
        private final String label; ErasureStatus(String l) { label = l; } public String getLabel() { return label; }
    }
    public enum CatalogType implements Labeled {
        SUBJECT("Môn học"), GRADE("Cấp lớp"), AREA("Khu vực"), PROGRAM("Chương trình"), BUILDING("Tòa nhà / phân khu");
        private final String label; CatalogType(String l) { label = l; } public String getLabel() { return label; }
    }
}
