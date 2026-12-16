package techcamp.giasu.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import techcamp.giasu.model.Types.*;

@Entity @Getter @Setter
public class BroadcastLog {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(optional = false) private Account sender;
    private String audience;
    private String kind;
    private String title;
    @Column(length = 2000) private String content;
    private int recipients;
    private LocalDateTime scheduledAt;
    private Boolean sent;
    public boolean isSentOut() { return sent == null || sent; }
    public void setSent(boolean v) { this.sent = v; }
    private LocalDateTime createdAt = LocalDateTime.now();
}
