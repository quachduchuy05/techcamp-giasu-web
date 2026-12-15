package techcamp.giasu.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import techcamp.giasu.model.Types.*;

/** Một lần áp dụng chế tài, giữ lại để xét tái phạm. */
@Entity @Getter @Setter
public class Violation {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(optional = false) private Account account;
    @Enumerated(EnumType.STRING) private ViolationLevel level;
    @Column(length = 500) private String reason;
    /** Chỉ có với tạm khóa. */
    private LocalDateTime lockedUntil;
    @ManyToOne private Account admin;
    private LocalDateTime createdAt = LocalDateTime.now();
}
