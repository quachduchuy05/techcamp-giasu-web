package techcamp.giasu.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import techcamp.giasu.model.Types.*;

@Entity @Getter @Setter
public class Message {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(optional = false) private Account sender;
    @ManyToOne(optional = false) private Account receiver;
    @Column(length = 2000) private String body;
    private boolean seen;
    private LocalDateTime sentAt = LocalDateTime.now();
}
