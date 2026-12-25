package techcamp.giasu.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import techcamp.giasu.model.Types.*;

@Entity @Getter @Setter
public class TutorProfile {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @OneToOne(optional = false) private Account account;
    @Column(length = 2000) private String bio;
    private String area;
    private Double lat;
    private Double lng;
    private String subjects;
    private String grades;
    private long fee;
    private int experienceYears;
    @Column(length = 2000) private String achievements;
    private String schedule;
    @Column(length = 400) private String freeSlots;
    private String avatar;
    private String idFront;
    private String idBack;
    private String portrait;
    private LocalDateTime idFrontUploadedAt;
    private LocalDateTime idBackUploadedAt;
    private LocalDateTime portraitUploadedAt;
    @Enumerated(EnumType.STRING) private Approval identityStatus = Approval.NONE;
    @Enumerated(EnumType.STRING) private Approval profileStatus = Approval.NONE;
    private String rejectReason;
    private boolean publicOnGoogle;
    private boolean available;
    private Boolean acceptTrial;
    private Integer radiusKm;
    private String school;
    /** Gia sư sống trong khu đô thị, hiện nhãn "Cư dân nội khu". */
    private Boolean resident;
    private String building;
    private String programs;
    /** Chuyên đề thế mạnh, làm dữ liệu gợi ý. */
    @Column(length = 500) private String strengths;
    private java.time.LocalDateTime committedAt;
    /** Ngày ký hợp đồng tại văn phòng, do quản trị viên ghi nhận. */
    private java.time.LocalDate contractSignedAt;
    private Double interviewScore;
    /** Ngày gửi duyệt (để tính hạn xử lý). */
    private LocalDateTime submittedAt;
    private LocalDateTime reviewedAt;
    @ManyToOne private Account reviewer;
    @Enumerated(EnumType.STRING) private ReviewStage stage;
    /** Các mục yêu cầu bổ sung, mỗi dòng một mục. */
    @Column(length = 1500) private String supplement;
    /** CCCD có khớp ảnh chân dung không (do người duyệt đối chiếu). */
    private Boolean idMatch;
    private Integer noShowCount;
    /** Sau ngày này gia sư mới được nộp lại hồ sơ (khi bị Không đạt). */
    private java.time.LocalDate resubmitAfter;
    /** Tạm đình chỉ khi đang xác minh vi phạm: ẩn khỏi tìm kiếm, không nhận lớp mới. */
    private LocalDateTime suspendedAt;
    @Column(length = 500) private String suspendReason;
    private Boolean suspendKeepClasses;
    /** Phiếu vi phạm gắn với đình chỉ, kết luận phiếu thì tự gỡ. */
    private Long suspendTicketId;
    @ManyToOne private Account suspendedBy;
    /** Lần cuối admin xem xét cảnh báo chất lượng, chỉ dữ liệu mới hơn mới cảnh báo lại. */
    private LocalDateTime qualityCheckedAt;
    /** Thông tin trên CCCD do gia sư khai. Số CCCD chỉ lưu dạng băm và 4 số cuối. */
    private String idNumberHash;
    @Column(length = 4) private String idLast4;
    private String idFullName;
    private java.time.LocalDate idBirthDate;
    /** Băm các ảnh giấy tờ, dùng phát hiện cùng một ảnh ở nhiều tài khoản. */
    @Column(length = 400) private String idImageHashes;
    /** Ảnh gia sư cầm CCCD kèm mã ngẫu nhiên. */
    private String idSelfie;
    private LocalDateTime idSelfieUploadedAt;
    @Column(length = 8) private String idChallenge;
    private String failReason;
    @Column(length = 500) private String failNote;
    public int getNoShows() { return noShowCount == null ? 0 : noShowCount; }

    public boolean isTrialAccepted() { return acceptTrial == null || acceptTrial; }
    public int getRadius() { return radiusKm == null ? 2 : radiusKm; }
    @Enumerated(EnumType.STRING) private TutorRank tutorRank = TutorRank.STANDARD;

    public boolean isVerified() { return identityStatus == Approval.APPROVED; }
    public boolean isLocal() { return Boolean.TRUE.equals(resident); }
    public String getBadge() { return contractSignedAt != null ? "Đã xác minh & Ký HĐ" : "Đã xác minh"; }
    public boolean isListed() { return profileStatus == Approval.APPROVED && !account.isLocked() && suspendedAt == null; }
    public boolean isSuspended() { return suspendedAt != null; }
    /** Còn được dạy các lớp đã có dù bị đình chỉ. */
    public boolean canKeepTeaching() { return suspendedAt == null || Boolean.TRUE.equals(suspendKeepClasses); }
}
