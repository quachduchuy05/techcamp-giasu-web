package techcamp.giasu.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import techcamp.giasu.model.Types.*;

@Entity @Getter @Setter
public class Account {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(unique = true, nullable = false, length = 100) private String username;
    private String password;
    private String fullName;
    @Enumerated(EnumType.STRING) private Role role;
    @Enumerated(EnumType.STRING) private AdminRole adminRole;
    private boolean locked;
    private String lockReason;
    private int warnings;
    private LocalDateTime createdAt = LocalDateTime.now();
}
