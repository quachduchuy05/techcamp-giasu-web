package techcamp.giasu.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import techcamp.giasu.model.Types.*;

@Entity @Getter @Setter
public class Certificate {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(optional = false) private TutorProfile tutor;
    private String title;
    private String file;
    @Enumerated(EnumType.STRING) private Approval status = Approval.PENDING;
    private String note;
    /** Thông tin trên bằng do gia sư khai, dùng đối chiếu và hỏi trường. */
    private String issuer;
    private String serialNo;
    private String holderName;
    private Integer gradYear;
    @jakarta.persistence.Column(length = 64) private String fileHash;
    @Enumerated(EnumType.STRING) private Types.SchoolConfirm schoolStatus = Types.SchoolConfirm.NONE;
    private String schoolEmail;
    private LocalDateTime schoolRequestedAt;
    private LocalDateTime schoolAnsweredAt;
    private LocalDateTime uploadedAt = LocalDateTime.now();

    /** Bằng cũ chưa có cột này thì coi là chưa gửi trường. */
    public Types.SchoolConfirm getSchoolStatus() { return schoolStatus == null ? Types.SchoolConfirm.NONE : schoolStatus; }
}
