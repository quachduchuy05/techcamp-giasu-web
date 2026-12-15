package techcamp.giasu.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

@Entity @Getter @Setter
public class TestResult {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(optional = false) private TutorProfile tutor;
    private String subject;
    private int correct;
    private int total;
    private LocalDateTime createdAt = LocalDateTime.now();
}
