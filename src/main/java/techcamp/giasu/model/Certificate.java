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
    private LocalDateTime uploadedAt = LocalDateTime.now();
}
