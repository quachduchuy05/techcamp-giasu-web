package techcamp.giasu.service;

import java.security.Principal;
import java.time.LocalDateTime;
import org.springframework.stereotype.Service;
import techcamp.giasu.model.*;
import techcamp.giasu.model.Types.*;
import techcamp.giasu.repo.Repos.*;

/** Tạm đình chỉ gia sư trong lúc xác minh vi phạm: ẩn khỏi tìm kiếm, khóa nhận lớp mới, lớp đang có dạy tiếp hoặc dừng. */
@Service
public class Suspensions {
    private final Lessons lessons;
    private final Core core;

    public Suspensions(Lessons lessons, Core core) {
        this.lessons = lessons; this.core = core;
    }

    public void suspend(TutorProfile t, String reason, boolean keepClasses, Long ticketId, Principal admin) {
        Core.require(!t.isSuspended(), "Gia sư đang bị tạm đình chỉ.");
        Core.require(reason != null && !reason.isBlank(), "Bắt buộc ghi lý do tạm đình chỉ.");
        t.setSuspendedAt(LocalDateTime.now());
        t.setSuspendReason(Core.text(reason, 500).replaceAll("[.\\s]+$", ""));
        t.setSuspendKeepClasses(keepClasses);
        t.setSuspendTicketId(ticketId);
        t.setSuspendedBy(core.me(admin));
        t.setAvailable(false);
        int cancelled = 0;
        if (!keepClasses) {
            for (Lesson l : lessons.findByTutorOrderByStartAtDesc(t)) {
                if (l.getStatus() != LessonStatus.UPCOMING && l.getStatus() != LessonStatus.REQUESTED) continue;
                l.setStatus(LessonStatus.CANCELLED);
                l.setAdminNote(Core.text("Gia sư tạm đình chỉ: " + reason, 500));
                cancelled++;
                if (l.getParent() != null) core.notify(l.getParent(), "Buổi học ngày " + l.getStartAt().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM HH:mm"))
                        + " bị hủy vì gia sư đang được trung tâm xác minh. Trung tâm sẽ hỗ trợ bạn tìm gia sư thay thế.", "/buoi-hoc/" + l.getId());
            }
        }
        core.notify(t.getAccount(), "Hồ sơ của bạn bị tạm đình chỉ trong lúc trung tâm xác minh: " + Core.text(t.getSuspendReason(), 200)
                + (keepClasses ? ". Bạn vẫn dạy tiếp các lớp đang có, nhưng chưa nhận lớp mới." : ". Các buổi học chưa diễn ra bị hủy.")
                + " Bạn có thể gửi giải trình trong mục Giải trình vi phạm.", "/gs/vi-pham");
        core.audit(admin, "Tạm đình chỉ gia sư #" + t.getId() + (keepClasses ? " (dạy tiếp lớp đang có)" : " (dừng hẳn, hủy " + cancelled + " buổi chưa diễn ra)")
                + (ticketId != null ? ", phiếu #" + ticketId : "") + ": " + reason);
    }

    /** Gỡ đình chỉ: gia sư phải tự bật lại trạng thái sẵn sàng nhận lớp. */
    public void lift(TutorProfile t, String why, Principal admin) {
        Core.require(t.isSuspended(), "Gia sư không bị tạm đình chỉ.");
        clear(t);
        core.notify(t.getAccount(), "Hồ sơ của bạn đã được gỡ tạm đình chỉ (" + Core.text(why, 200) + "). Hãy bật \"Sẵn sàng nhận lớp\" để nhận lớp mới.", "/gs");
        core.audit(admin, "Gỡ tạm đình chỉ gia sư #" + t.getId() + ": " + why);
    }

    /** Khi phiếu liên quan được kết luận thì tự gỡ đình chỉ gắn với phiếu đó. */
    public void releaseForTicket(Ticket x, TutorProfile t, String why, Principal admin) {
        if (t != null && t.isSuspended() && x.getId().equals(t.getSuspendTicketId())) lift(t, why, admin);
    }

    private static void clear(TutorProfile t) {
        t.setSuspendedAt(null); t.setSuspendReason(null); t.setSuspendKeepClasses(null); t.setSuspendTicketId(null); t.setSuspendedBy(null);
    }
}
