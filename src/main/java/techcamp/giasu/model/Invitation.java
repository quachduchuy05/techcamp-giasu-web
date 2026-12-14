package techcamp.giasu.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import techcamp.giasu.model.Types.*;

@Entity @Getter @Setter
public class Invitation {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(optional = false) private TutorRequest request;
    @ManyToOne(optional = false) private TutorProfile tutor;
    private boolean fromTutor;
    @Enumerated(EnumType.STRING) private InviteStatus status = InviteStatus.PENDING;
    private LocalDateTime createdAt = LocalDateTime.now();
}
