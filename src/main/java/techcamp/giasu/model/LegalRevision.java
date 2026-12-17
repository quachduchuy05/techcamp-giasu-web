package techcamp.giasu.model;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

@Entity @Getter @Setter
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"code", "version_label"}))
public class LegalRevision {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(length = 60) private String code;
    private int revisionNumber;
    @Column(name = "version_label", length = 30) private String versionLabel;
    @Column(length = 4000) private String content;
    private LocalDate effectiveDate;
    private LocalDateTime publishedAt = LocalDateTime.now();
    private String publishedBy;
}
