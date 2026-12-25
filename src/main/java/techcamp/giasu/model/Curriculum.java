package techcamp.giasu.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

/** Giáo trình chuẩn của trung tâm. Mỗi lần sửa nội dung tạo một phiên bản mới cùng mã. */
@Entity @Getter @Setter
public class Curriculum {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    /** Giữ nguyên qua các phiên bản. */
    @Column(nullable = false, length = 40) private String code;
    private String title;
    private String subject;
    private String grade;
    private int version = 1;
    /** Mỗi dòng một chuyên đề, theo thứ tự dạy. */
    @Column(length = 4000) private String topics = "";
    private boolean active = true;
    private LocalDateTime createdAt = LocalDateTime.now();

    public List<String> topicList() {
        return Arrays.stream(topics == null ? new String[0] : topics.split("\\R")).map(String::strip).filter(s -> !s.isEmpty()).toList();
    }
}
