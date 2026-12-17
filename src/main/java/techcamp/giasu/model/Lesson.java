package techcamp.giasu.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import techcamp.giasu.model.Types.*;

@Entity @Getter @Setter
public class Lesson {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Version private int version;
    @ManyToOne(optional = false) private TutorProfile tutor;
    @ManyToOne private Account parent;
    @ManyToOne private Learner learner;
    private String studentName;
    private String subject;
    @Enumerated(EnumType.STRING) private LessonType type;
    @Enumerated(EnumType.STRING) private LessonStatus status = LessonStatus.UPCOMING;
    private LocalDateTime startAt;
    private int minutes = 90;
    private long fee;
    private String location;
    private Double lat;
    private Double lng;
    private String focus;
    private String reportPhoto;
    private LocalDateTime checkInAt;
    private Double checkInLat;
    private Double checkInLng;
    private LocalDateTime checkOutAt;
    private Double checkOutLat;
    private Double checkOutLng;
    private LocalDateTime proposedAt;
    @ManyToOne private Account proposedBy;
    @Column(length = 2000) private String reportContent;
    @Column(length = 1000) private String comprehension;
    @Column(length = 1000) private String homework;
    @Column(length = 1000) private String nextPlan;
    private LocalDateTime reportedAt;
    @Column(length = 40) private String trialRatings;
    @Column(length = 1000) private String trialComment;
    @Column(length = 20) private String trialDecision;
    private boolean parentConfirmed;
    private Boolean autoConfirmed;
    private String adminNote;

    /** Đã qua giờ học mà chưa điểm danh. */
    public boolean isOverdue() { return status == LessonStatus.UPCOMING && startAt != null && startAt.plusMinutes(minutes).isBefore(LocalDateTime.now()); }
    public boolean isSelfConfirmed() { return Boolean.TRUE.equals(autoConfirmed); }
}
