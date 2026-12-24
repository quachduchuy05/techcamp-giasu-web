package techcamp.giasu.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import techcamp.giasu.model.Types.*;

@Entity @Getter @Setter @EntityListeners(techcamp.giasu.service.CacheBust.class)
public class Setting {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(unique = true, length = 60) private String code;
    @Column(length = 4000) private String content;
    private LocalDateTime updatedAt = LocalDateTime.now();
    /** Chỉ dùng cho văn bản pháp lý (mã LEGAL_...). */
    private Integer version;
    private java.time.LocalDate effectiveDate;
    private String updatedBy;

    public int getVersionNumber() { return version == null ? 1 : version; }
}
