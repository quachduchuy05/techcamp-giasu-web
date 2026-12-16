package techcamp.giasu.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import techcamp.giasu.model.Types.*;

@Entity @Getter @Setter
public class Review {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(optional = false) private Account parent;
    @ManyToOne(optional = false) private TutorProfile tutor;
    private int stars;
    @Column(length = 1000) private String comment;
    private boolean hidden;
    @Column(length = 200) private String reportReason;
    @Column(length = 500) private String tutorReply;
    private LocalDateTime reportedAt;
    private LocalDateTime createdAt = LocalDateTime.now();
}
