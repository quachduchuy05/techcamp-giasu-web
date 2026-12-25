package techcamp.giasu.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/** Giáo trình được gán cho một lớp (một gia sư dạy một học sinh) và cam kết của gia sư. */
@Entity @Getter @Setter
public class CourseAssignment {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(optional = false) private Curriculum curriculum;
    @ManyToOne(optional = false) private TutorProfile tutor;
    @ManyToOne private Account parent;
    @ManyToOne private Learner learner;
    private String studentName;
    private LocalDateTime assignedAt = LocalDateTime.now();
    /** Ngày và phiên bản gia sư đã cam kết dạy đúng giáo trình. */
    private LocalDateTime pledgedAt;
    private Integer pledgedVersion;
    /** Lớp chuyển sang phiên bản khác thì bản cũ chuyển thành false, vẫn giữ lịch sử. */
    private boolean active = true;
}
