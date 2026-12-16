package techcamp.giasu.service;

import org.springframework.stereotype.Component;

/** Hàm định dạng nhỏ dùng trong giao diện: {@code ${@fmt.initials(tên)}}. */
@Component("fmt")
public class Fmt {
    /** Hai chữ cái đầu của họ và tên (hoặc chữ đầu nếu chỉ có một từ). */
    public String initials(String name) {
        if (name == null || name.isBlank()) return "?";
        String[] w = name.trim().split("\\s+");
        String a = w[0].substring(0, 1);
        String b = w.length > 1 ? w[w.length - 1].substring(0, 1) : "";
        return (a + b).toUpperCase();
    }

    /** Mã hồ sơ dạng HS-0412. */
    public String code(Long id) { return "HS-" + String.format("%04d", id == null ? 0 : id); }

    /** Phần trăm làm tròn, an toàn khi chia cho 0. */
    public int pct(long part, long total) { return total <= 0 ? 0 : (int) (part * 100 / total); }
}
