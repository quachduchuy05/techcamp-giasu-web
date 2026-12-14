package techcamp.giasu.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/** Mã QR đăng nhập đang chờ điện thoại xác nhận. */
@Entity @Getter @Setter
public class QrSession {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(unique = true, nullable = false, length = 40) private String token;
    private String username;
    private LocalDateTime expires;
}
