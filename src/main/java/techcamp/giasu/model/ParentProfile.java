package techcamp.giasu.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import techcamp.giasu.model.Types.*;

@Entity @Getter @Setter
public class ParentProfile {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @OneToOne(optional = false) private Account account;
    private String studentName;
    private String grade;
    private String school;
    private String area;
    private String address;
    @Column(length = 1000) private String goal;
    private boolean acceptingInvites = true;
}
