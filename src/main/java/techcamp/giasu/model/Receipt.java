package techcamp.giasu.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import techcamp.giasu.model.Types.*;

@Entity @Getter @Setter
public class Receipt {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(optional = false) private TutorProfile tutor;
    @ManyToOne private Account parent;
    private String studentName;
    private String period;
    private int sessions;
    private long amount;
    private String note;
    private LocalDateTime createdAt = LocalDateTime.now();
}
