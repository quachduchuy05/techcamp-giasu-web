package techcamp.giasu.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import techcamp.giasu.model.Types.TopicStatus;

/** Tiến độ của một chuyên đề trong giáo trình đã gán cho lớp. */
@Entity @Getter @Setter
public class TopicProgress {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(optional = false) private CourseAssignment assignment;
    @Column(length = 300) private String topic;
    @Enumerated(EnumType.STRING) private TopicStatus status = TopicStatus.NOT_STARTED;
    /** 1 đến 5, để trống khi chưa đánh giá. */
    private Integer comprehension;
    private boolean needReview;
    @Column(length = 500) private String note;
    private LocalDateTime updatedAt = LocalDateTime.now();
}
