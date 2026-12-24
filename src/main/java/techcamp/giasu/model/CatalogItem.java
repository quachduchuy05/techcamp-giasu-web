package techcamp.giasu.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import techcamp.giasu.model.Types.*;

@Entity @Getter @Setter @EntityListeners(techcamp.giasu.service.CacheBust.class)
public class CatalogItem {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Enumerated(EnumType.STRING) @Column(length = 20) @JdbcTypeCode(SqlTypes.VARCHAR) private CatalogType type;
    private String name;
    private Boolean hidden;

    /** Mục bị ẩn không còn xuất hiện trong các ô chọn, dữ liệu cũ vẫn giữ nguyên. */
    public boolean isShown() { return !Boolean.TRUE.equals(hidden); }
}
