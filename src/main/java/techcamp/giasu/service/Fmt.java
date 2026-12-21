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
    /** "10 phút trước", "Hôm qua"… cho danh sách thông báo. */
    public String ago(java.time.LocalDateTime t) {
        if (t == null) return "";
        long m = java.time.Duration.between(t, java.time.LocalDateTime.now()).toMinutes();
        if (m < 1) return "Vừa xong";
        if (m < 60) return m + " phút trước";
        if (m < 24 * 60) return m / 60 + " giờ trước";
        long d = java.time.temporal.ChronoUnit.DAYS.between(t.toLocalDate(), java.time.LocalDate.now());
        return d <= 1 ? "Hôm qua" : d < 7 ? d + " ngày trước" : t.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"));
    }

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

    public record GpsPoint(String label, java.time.LocalDateTime time, Double lat, Double lng,
                           Long meters, boolean valid, double x, double y) {}
    public record GpsView(boolean located, int radius, double circleRadius, java.util.List<GpsPoint> points) {}

    public GpsView gps(techcamp.giasu.model.Lesson l, int radius) {
        radius = Math.max(1, radius);
        boolean located = l.getLat() != null && l.getLng() != null;
        Double checkIn = Matching.km(l.getLat(), l.getLng(), l.getCheckInLat(), l.getCheckInLng());
        Double checkOut = Matching.km(l.getLat(), l.getLng(), l.getCheckOutLat(), l.getCheckOutLng());
        double extent = Math.max(radius, Math.max(checkIn == null ? 0 : checkIn * 1000, checkOut == null ? 0 : checkOut * 1000)) * 1.3;
        var points = new java.util.ArrayList<GpsPoint>();
        if (l.getCheckInAt() != null) points.add(point("Check-in", l.getCheckInAt(), l.getCheckInLat(), l.getCheckInLng(), l, checkIn, radius, extent));
        if (l.getCheckOutAt() != null) points.add(point("Check-out", l.getCheckOutAt(), l.getCheckOutLat(), l.getCheckOutLng(), l, checkOut, radius, extent));
        return new GpsView(located, radius, radius * 75.0 / extent, points);
    }

    private GpsPoint point(String label, java.time.LocalDateTime time, Double lat, Double lng,
                           techcamp.giasu.model.Lesson l, Double km, int radius, double extent) {
        double x = 150, y = 90;
        if (km != null) {
            x += (lng - l.getLng()) * 111320 * Math.cos(Math.toRadians(l.getLat())) * 75 / extent;
            y -= (lat - l.getLat()) * 111320 * 75 / extent;
        }
        return new GpsPoint(label, time, lat, lng, km == null ? null : Math.round(km * 1000), km != null && km * 1000 <= radius, x, y);
    }
}
