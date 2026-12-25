package techcamp.giasu.controller;

import java.security.Principal;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import techcamp.giasu.model.TutorProfile;
import techcamp.giasu.repo.Repos.Tutors;
import techcamp.giasu.service.Core;
import techcamp.giasu.service.Suspensions;

/** Tạm đình chỉ và gỡ đình chỉ gia sư (FR-AD-39). */
@Controller
@Transactional
public class SuspensionController {
    private final Tutors tutors;
    private final Suspensions suspensions;

    public SuspensionController(Tutors tutors, Suspensions suspensions) {
        this.tutors = tutors; this.suspensions = suspensions;
    }

    /** Chỉ quay về trang quản trị, không chuyển hướng ra ngoài. */
    private static String back(String to, Long fallbackTutor) {
        return to != null && to.matches("/admin/[a-z0-9/-]{1,60}") ? "redirect:" + to : "redirect:/admin/nguoi-dung";
    }

    @PostMapping("/admin/gia-su/{id}/dinh-chi")
    String suspend(@PathVariable Long id, @RequestParam String reason, @RequestParam(defaultValue = "keep") String classes,
                   @RequestParam(required = false) Long ticket, @RequestParam(required = false) String to, Principal principal, RedirectAttributes ra) {
        TutorProfile t = tutors.findById(id).orElseThrow(Core::notFound);
        Core.require("keep".equals(classes) || "stop".equals(classes), "Chọn cho dạy tiếp hoặc dừng hẳn các lớp đang có.");
        suspensions.suspend(t, reason, "keep".equals(classes), ticket, principal);
        ra.addFlashAttribute("ok", "Đã tạm đình chỉ gia sư. Hồ sơ đã ẩn khỏi tìm kiếm và không nhận lớp mới.");
        return back(to, id);
    }

    @PostMapping("/admin/gia-su/{id}/go-dinh-chi")
    String lift(@PathVariable Long id, @RequestParam(defaultValue = "Admin gỡ đình chỉ") String why, @RequestParam(required = false) String to,
                Principal principal, RedirectAttributes ra) {
        TutorProfile t = tutors.findById(id).orElseThrow(Core::notFound);
        suspensions.lift(t, why, principal);
        ra.addFlashAttribute("ok", "Đã gỡ tạm đình chỉ.");
        return back(to, id);
    }
}
