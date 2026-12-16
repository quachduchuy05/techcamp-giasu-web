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

    /** "Hôm nay 10:42", "Hôm qua 17:30" hoặc "14/12 11:08". */
    public String when(java.time.LocalDateTime t) {
        if (t == null) return "";
        var today = java.time.LocalDate.now();
        String hm = t.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"));
        if (t.toLocalDate().equals(today)) return "Hôm nay " + hm;
        if (t.toLocalDate().equals(today.minusDays(1))) return "Hôm qua " + hm;
        return t.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM")) + " " + hm;
    }

    /** Phần trăm của giá trị chữ (ví dụ "15") so với mức tối đa, giới hạn 0-100. */
    public int pctOf(String value, long max) {
        try { return (int) Math.max(0, Math.min(100, Long.parseLong(value.strip()) * 100 / max)); } catch (RuntimeException e) { return 0; }
    }

    /** Phần trăm làm tròn, an toàn khi chia cho 0. */
    public int pct(long part, long total) { return total <= 0 ? 0 : (int) (part * 100 / total); }
}
