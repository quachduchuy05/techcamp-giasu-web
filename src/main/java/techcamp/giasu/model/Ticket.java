package techcamp.giasu.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import techcamp.giasu.model.Types.*;

@Entity @Getter @Setter
public class Ticket {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(optional = false) private Account author;
    @ManyToOne private Account target;
    @ManyToOne private Lesson lesson;
    @Enumerated(EnumType.STRING) private TicketType type;
    @Enumerated(EnumType.STRING) private TicketStatus status = TicketStatus.NEW;
    private String subject;
    private Boolean changeTutor;
    private Boolean sos;

    public boolean isUrgent() { return Boolean.TRUE.equals(sos); }
    /** Admin kết luận không vi phạm, không tính vào cảnh báo chất lượng. */
    private Boolean dismissed;
    private Long replacementId;
    private LocalDateTime resolvedAt;
    @Column(length = 2000) private String content;
    @Column(length = 2000) private String reply;
    @ManyToOne private Account handler;
    @Column(length = 2000) private String explanation;
    private LocalDateTime explainedAt;
    private LocalDateTime createdAt = LocalDateTime.now();
}
