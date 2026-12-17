package techcamp.giasu.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import techcamp.giasu.model.Types.*;

@Entity @Getter @Setter
public class TutorRequest {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Version private int version;
    @ManyToOne(optional = false) private Account parent;
    @ManyToOne private Learner learner;
    private Integer minutes;

    public int getDuration() { return minutes == null ? (trial ? 60 : 90) : minutes; }
    @Enumerated(EnumType.STRING) private RequestType type;
    private String subject;
    private String grade;
    private String schedule;
    private LocalDateTime startAt;
    private boolean online;
    private String area;
    private String program;
    private String building;
    /** Điểm yếu / mục tiêu chọn nhanh. */
    @Column(length = 500) private String weakPoints;
    private String address;
    private Double lat;
    private Double lng;
    private long fee;
    private boolean trial;
    private int studentCount = 1;
    @Enumerated(EnumType.STRING) private TutorRank tutorRank;
    @Column(length = 1000) private String note;
    @Enumerated(EnumType.STRING) private RequestStatus status = RequestStatus.OPEN;
    private String cancelReason;
    /** Khung giờ muốn học, cùng dạng với lịch rảnh của gia sư (VD "T2 Tối"). */
    @Column(length = 300) private String slots;
    private String cancelGroup;
    private LocalDateTime createdAt = LocalDateTime.now();
    /** Lần gần nhất phụ huynh bấm "Tìm lại" (null = tính từ lúc tạo). */
    private LocalDateTime searchAt;

    /** Yêu cầu học ngay quá thời gian chờ thì không còn gửi tới gia sư nữa. */
    public boolean expired(int waitMinutes) {
        LocalDateTime from = searchAt != null ? searchAt : createdAt;
        return type == RequestType.INSTANT && status == RequestStatus.OPEN && from.isBefore(LocalDateTime.now().minusMinutes(waitMinutes));
    }
}
