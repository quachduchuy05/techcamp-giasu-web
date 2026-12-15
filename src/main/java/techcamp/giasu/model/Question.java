package techcamp.giasu.model;

import jakarta.persistence.*;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

/** Câu trắc nghiệm 4 lựa chọn của bài kiểm tra đầu vào. */
@Entity @Getter @Setter
public class Question {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String subject;
    @Column(length = 1000) private String content;
    private String optionA;
    private String optionB;
    private String optionC;
    private String optionD;
    private int answer;

    public List<String> getOptions() { return List.of(optionA, optionB, optionC, optionD); }
}
