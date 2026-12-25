package techcamp.giasu.controller;

import java.security.Principal;
import java.time.LocalDateTime;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import techcamp.giasu.model.TutorProfile;
import techcamp.giasu.model.Types.TutorRank;
import techcamp.giasu.repo.Repos.Tutors;
import techcamp.giasu.service.Core;
import techcamp.giasu.service.QualityWatch;

/** Danh sách gia sư chất lượng thấp cần xem xét (FR-AD-40). */
@Controller
@Transactional
public class QualityController {
    private final QualityWatch watch;
    private final Tutors tutors;
    private final Core core;

    public QualityController(QualityWatch watch, Tutors tutors, Core core) {
        this.watch = watch; this.tutors = tutors; this.core = core;
    }

    @GetMapping("/admin/chat-luong")
    String list(Model model) {
        model.addAttribute("flags", watch.flags());
        model.addAttribute("minRating", core.decimal("QUALITY_MIN_RATING", 3.0));
        model.addAttribute("window", core.number("QUALITY_WINDOW", 5));
        model.addAttribute("maxViolations", core.number("QUALITY_VIOLATIONS", 2));
        model.addAttribute("days", core.number("QUALITY_VIOLATION_DAYS", 30));
        model.addAttribute("switchPercent", core.number("QUALITY_SWITCH_PERCENT", 40));
        return "admin/quality";
    }

    private TutorProfile tutor(Long id) {
        return tutors.findById(id).orElseThrow(Core::notFound);
    }

    @PostMapping("/admin/chat-luong/{id}/nhac-nho")
    String remind(@PathVariable Long id, @RequestParam String message, Principal principal, RedirectAttributes ra) {
        TutorProfile t = tutor(id);
        Core.require(!message.isBlank(), "Hãy nhập nội dung nhắc nhở.");
        core.notify(t.getAccount(), "Trung tâm nhắc nhở về chất lượng giảng dạy: " + Core.text(message, 600), "/gs/danh-gia");
        t.setQualityCheckedAt(LocalDateTime.now());
        core.audit(principal, "Nhắc nhở gia sư #" + id + " về chất lượng: " + Core.text(message, 200));
        ra.addFlashAttribute("ok", "Đã nhắc nhở gia sư. Gia sư rời danh sách cho đến khi có dữ liệu mới chạm ngưỡng.");
        return "redirect:/admin/chat-luong";
    }

    @PostMapping("/admin/chat-luong/{id}/bo-qua")
    String skip(@PathVariable Long id, @RequestParam String note, Principal principal, RedirectAttributes ra) {
        TutorProfile t = tutor(id);
        Core.require(!note.isBlank(), "Hãy ghi lý do bỏ qua để lưu nhật ký.");
        t.setQualityCheckedAt(LocalDateTime.now());
        core.audit(principal, "Xem xét gia sư #" + id + " về chất lượng, chưa cần xử lý: " + Core.text(note, 200));
        ra.addFlashAttribute("ok", "Đã ghi nhận. Gia sư rời danh sách cho đến khi có dữ liệu mới chạm ngưỡng.");
        return "redirect:/admin/chat-luong";
    }
}
