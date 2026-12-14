package techcamp.giasu.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/** Một trình duyệt đã đồng ý nhận thông báo đẩy. */
@Entity @Getter @Setter
public class PushDevice {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(optional = false) private Account account;
    @Column(length = 1000, nullable = false) private String endpoint;
    private String p256dh;
    private String auth;
    private LocalDateTime createdAt = LocalDateTime.now();
}
