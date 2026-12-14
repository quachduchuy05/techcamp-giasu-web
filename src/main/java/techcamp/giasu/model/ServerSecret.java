package techcamp.giasu.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

/** Khóa bí mật của máy chủ, không hiển thị ở bất kỳ trang nào. */
@Entity @Getter @Setter
public class ServerSecret {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(unique = true, nullable = false, length = 40) private String code;
    @Column(length = 500) private String secret;
}
