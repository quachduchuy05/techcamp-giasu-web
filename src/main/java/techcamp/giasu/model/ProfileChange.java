package techcamp.giasu.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import techcamp.giasu.model.Types.*;

@Entity @Getter @Setter
public class ProfileChange {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(optional = false) private TutorProfile tutor;
    /** SUBJECTS hoặc GRADES. */
    private String field;
    private String label;
    @Column(length = 1000) private String oldValue;
    @Column(length = 1000) private String newValue;
    @Enumerated(EnumType.STRING) private ChangeStatus status = ChangeStatus.PENDING;
    private LocalDateTime createdAt = LocalDateTime.now();
    @ManyToOne private Account decidedBy;
    private LocalDateTime decidedAt;
    @Column(length = 500) private String reason;
}
