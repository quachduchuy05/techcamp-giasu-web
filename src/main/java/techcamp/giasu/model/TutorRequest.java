package techcamp.giasu.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import techcamp.giasu.model.Types.*;

@Entity @Getter @Setter
public class TutorRequest {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Version private int version;
    @ManyToOne(optional = false) private Account parent;
    @Enumerated(EnumType.STRING) private RequestType type;
    private String subject;
    private String grade;
    private String schedule;
    private LocalDateTime startAt;
    private boolean online;
    private String area;
    private String address;
    private Double lat;
    private Double lng;
    private long fee;
    private boolean trial;
    private int studentCount = 1;
    @Enumerated(EnumType.STRING) private TutorRank tutorRank;
    @Column(length = 1000) private String note;
    @Enumerated(EnumType.STRING) private RequestStatus status = RequestStatus.OPEN;
    private String cancelReason;
    private LocalDateTime createdAt = LocalDateTime.now();
}
