package techcamp.giasu.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import techcamp.giasu.model.Types.*;

@Entity @Getter @Setter
public class AuditLog {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(optional = false) private Account admin;
    @Column(length = 1000) private String action;
    /** Mã chức năng (FR-AD-xx) và nhóm, dùng để lọc nhật ký. */
    private String code;
    private String category;
    private LocalDateTime createdAt = LocalDateTime.now();
}
