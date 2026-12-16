package techcamp.giasu.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import techcamp.giasu.model.Types.*;

@Entity @Getter @Setter
public class MeetingSlot {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private LocalDateTime startAt;
    @ManyToOne private TutorProfile tutor;
    @Enumerated(EnumType.STRING) private SlotStatus status = SlotStatus.OPEN;
    @ManyToOne private Account host;
    private LocalDateTime createdAt = LocalDateTime.now();
}
