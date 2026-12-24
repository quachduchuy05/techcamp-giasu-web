package techcamp.giasu.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import techcamp.giasu.model.Types.*;

/** Một lần đối soát thủ công của người duyệt: ai kiểm, kiểm ở đâu, kết quả và bằng chứng. */
@Entity @Getter @Setter
public class VerificationCheck {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(optional = false) private TutorProfile tutor;
    /** Có giá trị khi đối soát một bằng cấp cụ thể. */
    @ManyToOne private Certificate certificate;
    @Enumerated(EnumType.STRING) private VerifyLayer layer;
    @Enumerated(EnumType.STRING) private CheckResult result;
    @Column(length = 150) private String source;
    @Column(length = 500) private String note;
    /** Ảnh chụp kết quả tra cứu, lưu riêng tư: chỉ người duyệt xem được. */
    private String evidence;
    @ManyToOne private Account checkedBy;
    private LocalDateTime checkedAt = LocalDateTime.now();
}
