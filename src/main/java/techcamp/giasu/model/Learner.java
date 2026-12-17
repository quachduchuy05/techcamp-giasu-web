package techcamp.giasu.model;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/** Người học do phụ huynh quản lý; tách khỏi học sinh riêng của gia sư. */
@Entity @Getter @Setter
public class Learner {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(optional = false) private Account parent;
    private String name;
    private LocalDate birthDate;
    private String grade;
    private String school;
    @Column(length = 1000) private String goal;
    private LocalDateTime consentAt;
    private boolean archived;
}
