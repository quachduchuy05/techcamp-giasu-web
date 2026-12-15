package techcamp.giasu.service;

import java.time.LocalDateTime;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import techcamp.giasu.model.Types.*;
import techcamp.giasu.repo.Repos.*;

/** Báo cáo quá 24 giờ mà phụ huynh không xác nhận và không khiếu nại thì tự xác nhận. */
@Service
public class LessonRules {
    private final Lessons lessons;
    private final Tickets tickets;

    public LessonRules(Lessons lessons, Tickets tickets) { this.lessons = lessons; this.tickets = tickets; }

    // Máy chủ có thể ngủ khi không có ai dùng, nên ngoài lịch chạy còn được gọi khi mở các trang buổi học
    @Scheduled(fixedDelay = 3_600_000, initialDelay = 60_000)
    @Transactional
    public void autoConfirm() {
        var due = lessons.findByParentConfirmedFalseAndReportedAtBefore(LocalDateTime.now().minusHours(24));
        if (due.isEmpty()) return;
        var disputed = tickets.findAll().stream()
                .filter(x -> x.getType() == TicketType.DISPUTE && x.getStatus() != TicketStatus.DONE && x.getLesson() != null)
                .map(x -> x.getLesson().getId()).collect(java.util.stream.Collectors.toSet());
        due.stream().filter(l -> l.getParent() != null && !disputed.contains(l.getId())).forEach(l -> {
            l.setParentConfirmed(true);
            l.setAutoConfirmed(true);
        });
    }
}
