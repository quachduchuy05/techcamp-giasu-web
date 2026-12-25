package techcamp.giasu.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import techcamp.giasu.model.*;
import techcamp.giasu.model.Types.*;
import techcamp.giasu.repo.Repos.*;

/** Tự đưa gia sư vào danh sách cần xem xét khi chạm ngưỡng chất lượng (FR-AD-40). */
@Service
public class QualityWatch {
    private final Tutors tutors;
    private final Reviews reviews;
    private final Tickets tickets;
    private final Lessons lessons;
    private final Core core;

    public QualityWatch(Tutors tutors, Reviews reviews, Tickets tickets, Lessons lessons, Core core) {
        this.tutors = tutors; this.reviews = reviews; this.tickets = tickets; this.lessons = lessons; this.core = core;
    }

    /** Một gia sư chạm ngưỡng: số liệu và các lý do. */
    public record Flag(TutorProfile tutor, Double average, int reviewCount, int violations, Integer switchPercent, int trials, List<String> reasons) {}

    public List<Flag> flags() {
        int window = core.number("QUALITY_WINDOW", 5);
        double minRating = core.decimal("QUALITY_MIN_RATING", 3.0);
        int maxViolations = core.number("QUALITY_VIOLATIONS", 2);
        int days = core.number("QUALITY_VIOLATION_DAYS", 30);
        int switchLimit = core.number("QUALITY_SWITCH_PERCENT", 40);
        int switchMin = core.number("QUALITY_SWITCH_MIN", 3);
        LocalDateTime since = LocalDateTime.now().minusDays(days);

        Map<Long, List<Review>> byTutor = new HashMap<>();
        for (Review r : reviews.findAllByOrderByCreatedAtDesc()) if (!r.isHidden()) byTutor.computeIfAbsent(r.getTutor().getId(), k -> new ArrayList<>()).add(r);
        Map<Long, List<Ticket>> reports = new HashMap<>();
        for (Ticket x : tickets.findAllByOrderByCreatedAtDesc())
            if (x.getType() == TicketType.VIOLATION && x.getTarget() != null && !Boolean.TRUE.equals(x.getDismissed()))
                reports.computeIfAbsent(x.getTarget().getId(), k -> new ArrayList<>()).add(x);
        Map<Long, List<Lesson>> trialsBy = new HashMap<>();
        for (Lesson l : lessons.findAll()) if (l.getTrialDecision() != null) trialsBy.computeIfAbsent(l.getTutor().getId(), k -> new ArrayList<>()).add(l);

        List<Flag> out = new ArrayList<>();
        for (TutorProfile t : tutors.findAll()) {
            if (t.getProfileStatus() != Approval.APPROVED) continue;
            LocalDateTime checked = t.getQualityCheckedAt() == null ? LocalDateTime.MIN : t.getQualityCheckedAt();
            List<String> reasons = new ArrayList<>();

            List<Review> mine = byTutor.getOrDefault(t.getId(), List.of());
            Double avg = null;
            int used = Math.min(window, mine.size());
            if (used > 0) avg = mine.subList(0, used).stream().mapToInt(Review::getStars).average().orElse(0);
            if (mine.size() >= window && avg != null && avg < minRating && mine.getFirst().getCreatedAt().isAfter(checked))
                reasons.add(String.format(java.util.Locale.US, "Điểm trung bình %.1f/5 trong %d đánh giá gần nhất (ngưỡng %.1f)", avg, window, minRating));

            int recent = (int) reports.getOrDefault(t.getAccount().getId(), List.of()).stream()
                    .filter(x -> x.getCreatedAt().isAfter(since) && x.getCreatedAt().isAfter(checked)).count();
            if (recent >= maxViolations) reasons.add(recent + " báo cáo vi phạm trong " + days + " ngày (ngưỡng " + maxViolations + ")");

            var trials = trialsBy.getOrDefault(t.getId(), List.of()).stream().filter(l -> l.getStartAt().isAfter(checked)).toList();
            Integer pct = trials.isEmpty() ? null : (int) Math.round(trials.stream().filter(l -> "CHANGE".equals(l.getTrialDecision())).count() * 100.0 / trials.size());
            if (trials.size() >= switchMin && pct != null && pct >= switchLimit)
                reasons.add("Phụ huynh chọn \"Đổi gia sư\" sau " + pct + "% buổi học thử (" + trials.size() + " buổi, ngưỡng " + switchLimit + "%)");

            if (!reasons.isEmpty()) out.add(new Flag(t, avg, mine.size(), recent, pct, trials.size(), reasons));
        }
        out.sort(Comparator.comparingInt((Flag f) -> -f.reasons().size()));
        return out;
    }
}
