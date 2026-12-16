package techcamp.giasu.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import techcamp.giasu.model.Types.*;

@Entity @Getter @Setter
public class ErasureRequest {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(optional = false) private Account account;
    @Enumerated(EnumType.STRING) private ErasureStatus status = ErasureStatus.PENDING;
    /** Đã xác thực mật khẩu khi gửi yêu cầu. */
    private boolean verified;
    private LocalDateTime createdAt = LocalDateTime.now();
    @ManyToOne private Account handler;
    private LocalDateTime handledAt;
    @Column(length = 500) private String note;
}
