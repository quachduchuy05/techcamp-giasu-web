package techcamp.giasu.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Ảnh tải lên khi lưu trong cơ sở dữ liệu (máy chủ không có ổ đĩa bền). */
@Entity @Getter @Setter
public class StoredFile {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(unique = true, nullable = false, length = 60) private String name;
    private boolean restricted;
    @JdbcTypeCode(SqlTypes.LONGVARBINARY) @Column(length = 6 * 1024 * 1024) private byte[] content;
}
