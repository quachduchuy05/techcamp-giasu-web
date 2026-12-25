package techcamp.giasu.controller;

import java.security.Principal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import techcamp.giasu.model.*;
import techcamp.giasu.model.Types.*;
import techcamp.giasu.repo.Repos.*;
import techcamp.giasu.service.BizException;
import techcamp.giasu.service.Core;
import techcamp.giasu.service.ReviewFlow;

/** Lịch mời gặp tại văn phòng và duyệt thay đổi hồ sơ gia sư. */
@Controller
@RequestMapping("/admin")
@Transactional
public class AdminFlowController {
    private final Tutors tutors;
    private final Certificates certificates;
    private final MeetingSlots slots;
    private final ProfileChanges changes;
    private final Core core;
    private final techcamp.giasu.service.IdentityChecks identityChecks;

    public AdminFlowController(Tutors tutors, Certificates certificates, MeetingSlots slots, ProfileChanges changes, Core core, techcamp.giasu.service.IdentityChecks identityChecks) {
        this.identityChecks = identityChecks;
        this.tutors = tutors; this.certificates = certificates; this.slots = slots; this.changes = changes; this.core = core;
    }

    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("HH:mm 'ngày' dd/MM");

    // ----- Lịch mời gặp -----

    public record Day(LocalDate date, String label, boolean selected, long count) {}
    public record Waiting(TutorProfile t, String subjects) {}

    @GetMapping("/lich-moi-gap")
    String meetings(@RequestParam(defaultValue = "0") int week,
                    @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate day, Model model) {
        LocalDate monday = LocalDate.now().with(DayOfWeek.MONDAY).plusWeeks(week);
        LocalDate selected = day != null && !day.isBefore(monday) && day.isBefore(monday.plusDays(7)) ? day
                : (week == 0 && LocalDate.now().getDayOfWeek().getValue() <= 5 ? LocalDate.now() : monday);
        var weekSlots = slots.findByStartAtBetweenOrderByStartAt(monday.atStartOfDay(), monday.plusDays(7).atStartOfDay());
        var days = new ArrayList<Day>();
        String[] names = {"T2", "T3", "T4", "T5", "T6"};
        for (int i = 0; i < 5; i++) {
            var d = monday.plusDays(i);
            days.add(new Day(d, names[i], d.equals(selected), weekSlots.stream().filter(s -> s.getStartAt().toLocalDate().equals(d)).count()));
        }
        var today = weekSlots.stream().filter(s -> s.getStartAt().toLocalDate().equals(selected)).toList();
        // gia sư đã được xét nhưng chưa có lịch gặp
        var booked = slots.findAll().stream().filter(s -> s.getTutor() != null
                && (s.getStatus() == SlotStatus.INVITED || s.getStatus() == SlotStatus.CONFIRMED)).map(s -> s.getTutor().getId()).toList();
        var waiting = tutors.findAll().stream().filter(t -> {
            var st = ReviewFlow.stage(t, false);
            return (st == ReviewStage.SUBMITTED || st == ReviewStage.REVIEWING) && !booked.contains(t.getId());
        }).map(t -> new Waiting(t, t.getSubjects())).toList();
        model.addAttribute("days", days);
        model.addAttribute("selected", selected);
        model.addAttribute("daySlots", today);
        model.addAttribute("defaultSlot", selected.atTime(10, 30).toString());
        model.addAttribute("week", week);
        model.addAttribute("monday", monday);
        model.addAttribute("waiting", waiting);
        model.addAttribute("openSlots", slots.findByStatusOrderByStartAt(SlotStatus.OPEN).stream()
                .filter(s -> s.getStartAt().isAfter(LocalDateTime.now())).limit(30).toList());
        model.addAttribute("office", core.setting("OFFICE_ADDRESS", "Tòa S2, Vinhomes Smart City"));
        model.addAttribute("host", core.setting("MEETING_HOST", "Quản trị viên duyệt hồ sơ"));
        model.addAttribute("maxNoShow", core.number("MAX_NO_SHOW", 2));
        model.addAttribute("now", LocalDateTime.now());
        return "admin/meetings";
    }

    @PostMapping("/lich-moi-gap/mo-khung")
    String openSlot(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startAt, Principal principal, RedirectAttributes ra) {
        Core.require(startAt.isAfter(LocalDateTime.now()), "Khung giờ phải ở tương lai.");
        MeetingSlot s = new MeetingSlot();
        s.setStartAt(startAt.withSecond(0).withNano(0)); s.setHost(core.me(principal));
        slots.save(s);
        core.audit(principal, "Mở khung giờ mời gặp " + startAt.format(WHEN));
        ra.addFlashAttribute("ok", "Đã mở khung giờ " + startAt.format(WHEN) + ".");
        return "redirect:/admin/lich-moi-gap?day=" + startAt.toLocalDate();
    }

    @PostMapping("/lich-moi-gap/moi")
    String invite(@RequestParam Long tutorId, @RequestParam Long slotId, Principal principal, RedirectAttributes ra) {
        TutorProfile t = tutors.findById(tutorId).orElseThrow(Core::notFound);
        MeetingSlot s = slots.findById(slotId).orElseThrow(Core::notFound);
        Core.require(s.getStatus() == SlotStatus.OPEN && s.getTutor() == null, "Khung giờ này đã có người.");
        Core.require(s.getStartAt().isAfter(LocalDateTime.now()), "Khung giờ này đã qua.");
        s.setTutor(t); s.setStatus(SlotStatus.INVITED);
        t.setStage(ReviewStage.INVITED);
        if (t.getReviewer() == null) t.setReviewer(core.me(principal));
        core.notify(t.getAccount(), "Bạn được mời gặp tại văn phòng CoreLink lúc " + s.getStartAt().format(WHEN)
                + ". Vui lòng xác nhận lịch.", "/gs/ho-so");
        core.audit(principal, "Mời gặp hồ sơ gia sư #" + t.getAccount().getId() + " lúc " + s.getStartAt().format(WHEN));
        ra.addFlashAttribute("ok", "Đã mời " + t.getAccount().getFullName() + " gặp lúc " + s.getStartAt().format(WHEN) + ".");
        return "redirect:/admin/lich-moi-gap?day=" + s.getStartAt().toLocalDate();
    }

    @PostMapping("/lich-moi-gap/{id}/co-mat")
    String attended(@PathVariable Long id, Principal principal, RedirectAttributes ra) {
        MeetingSlot s = slots.findById(id).orElseThrow(Core::notFound);
        Core.require(s.getStatus() == SlotStatus.INVITED || s.getStatus() == SlotStatus.CONFIRMED, "Buổi gặp đã được điểm danh hoặc chưa có lịch mời.");
        Core.require(s.getTutor() != null, "Khung giờ này chưa có ứng viên.");
        Core.require(!s.getStartAt().toLocalDate().isAfter(LocalDate.now()), "Chưa tới ngày gặp nên chưa thể điểm danh.");
        s.setStatus(SlotStatus.ATTENDED);
        TutorProfile t = s.getTutor();
        if (t.getStage() == ReviewStage.INVITED) t.setStage(ReviewStage.REVIEWING);
        core.audit(principal, "Điểm danh có mặt buổi mời gặp, hồ sơ gia sư #" + t.getAccount().getId());
        ra.addFlashAttribute("ok", t.getAccount().getFullName() + " có mặt. Hãy ghi nhận ký hợp đồng và kết luận hồ sơ.");
        return "redirect:/admin/lich-moi-gap?day=" + s.getStartAt().toLocalDate();
    }

    @PostMapping("/lich-moi-gap/{id}/vang")
    String absent(@PathVariable Long id, Principal principal, RedirectAttributes ra) {
        MeetingSlot s = slots.findById(id).orElseThrow(Core::notFound);
        Core.require(s.getStatus() != SlotStatus.ABSENT && s.getStatus() != SlotStatus.ATTENDED, "Buổi gặp đã được điểm danh.");
        Core.require(s.getTutor() != null, "Khung giờ này chưa có ứng viên.");
        Core.require(!s.getStartAt().toLocalDate().isAfter(LocalDate.now()), "Chưa tới ngày gặp nên chưa thể điểm danh.");
        s.setStatus(SlotStatus.ABSENT);
        TutorProfile t = s.getTutor();
        int max = core.number("MAX_NO_SHOW", 2);
        t.setNoShowCount(t.getNoShows() + 1);
        if (t.getNoShows() >= max) {
            int wait = core.number("RESUBMIT_DAYS", 30);
            t.setStage(ReviewStage.FAILED); t.setProfileStatus(Approval.REJECTED);
            t.setReviewedAt(LocalDateTime.now());
            if (t.getIdentityStatus() == Approval.PENDING) t.setIdentityStatus(Approval.REJECTED);
            t.setFailReason("Khác"); t.setFailNote("Vắng buổi mời gặp quá " + max + " lần.");
            t.setResubmitAfter(LocalDate.now().plusDays(wait));
            t.setRejectReason("Vắng buổi mời gặp quá " + max + " lần.");
            core.notify(t.getAccount(), "Hồ sơ chuyển sang Không đạt vì vắng buổi mời gặp quá " + max + " lần. Bạn có thể nộp lại sau " + wait + " ngày.", "/gs/ho-so");
            ra.addFlashAttribute("ok", "Vắng quá " + max + " lần: hồ sơ " + t.getAccount().getFullName() + " đã tự chuyển sang Không đạt.");
        } else {
            t.setStage(ReviewStage.REVIEWING);
            core.notify(t.getAccount(), "Bạn đã vắng buổi mời gặp (" + t.getNoShows() + "/" + max + "). Quản trị viên sẽ mời lại bạn vào khung giờ khác.", "/gs/ho-so");
            ra.addFlashAttribute("ok", "Đã ghi nhận vắng mặt (" + t.getNoShows() + "/" + max + "). Hãy mời lại vào khung giờ khác.");
        }
        core.audit(principal, "Ghi nhận vắng buổi mời gặp, hồ sơ gia sư #" + t.getAccount().getId() + " (" + t.getNoShows() + "/" + max + ")");
        return "redirect:/admin/lich-moi-gap?day=" + s.getStartAt().toLocalDate();
    }

    /** Trả khung giờ về trạng thái trống (ví dụ ứng viên xin đổi lịch). */
    @PostMapping("/lich-moi-gap/{id}/huy")
    String release(@PathVariable Long id, Principal principal, RedirectAttributes ra) {
        MeetingSlot s = slots.findById(id).orElseThrow(Core::notFound);
        Core.require(s.getStatus() == SlotStatus.INVITED || s.getStatus() == SlotStatus.CONFIRMED || s.getTutor() == null,
                "Chỉ hủy được lịch chưa diễn ra.");
        var day = s.getStartAt().toLocalDate();
        if (s.getTutor() != null) {
            var t = s.getTutor();
            if (t.getStage() == ReviewStage.INVITED) t.setStage(ReviewStage.REVIEWING);
            core.notify(t.getAccount(), "Lịch gặp lúc " + s.getStartAt().format(WHEN) + " đã được hủy, bạn sẽ được mời lại sớm.", "/gs/ho-so");
            s.setTutor(null); s.setStatus(SlotStatus.OPEN);
            core.audit(principal, "Hủy lịch mời gặp hồ sơ gia sư #" + t.getAccount().getId());
        } else { slots.delete(s); core.audit(principal, "Xóa khung giờ trống " + s.getStartAt().format(WHEN)); }
        ra.addFlashAttribute("ok", "Đã cập nhật lịch.");
        return "redirect:/admin/lich-moi-gap?day=" + day;
    }

    // ----- Thay đổi hồ sơ -----

    public record Item(String kind, String label, String oldValue, String newValue, String status) {}
    public record Card(TutorProfile t, List<Item> items, LocalDateTime at, boolean pending) {}

    @GetMapping("/thay-doi-ho-so")
    String profileChanges(@RequestParam(defaultValue = "wait") String tab, Model model) {
        var map = new LinkedHashMap<Long, Card>();
        ChangeStatus want = switch (tab) { case "ok" -> ChangeStatus.APPROVED; case "no" -> ChangeStatus.REJECTED; default -> ChangeStatus.PENDING; };
        for (var c : changes.findAllByOrderByCreatedAtDesc()) {
            if (c.getStatus() != want) continue;
            map.computeIfAbsent(c.getTutor().getId(), k -> new Card(c.getTutor(), new ArrayList<>(), c.getCreatedAt(), want == ChangeStatus.PENDING))
                    .items().add(new Item("change", c.getLabel(), c.getOldValue(), c.getNewValue(), c.getStatus().getLabel()));
        }
        Approval certWant = switch (tab) { case "ok" -> Approval.APPROVED; case "no" -> Approval.REJECTED; default -> Approval.PENDING; };
        for (var c : certificates.findAll()) {
            var t = c.getTutor();
            if (t.getProfileStatus() != Approval.APPROVED || c.getStatus() != certWant) continue;
            map.computeIfAbsent(t.getId(), k -> new Card(t, new ArrayList<>(), null, want == ChangeStatus.PENDING))
                    .items().add(new Item("cert", "Bằng cấp", null, c.getTitle(), c.getStatus().getLabel()));
        }
        if (want == ChangeStatus.PENDING) for (var t : tutors.findAll())
            if (t.getProfileStatus() == Approval.APPROVED && t.getIdentityStatus() == Approval.PENDING)
                map.computeIfAbsent(t.getId(), k -> new Card(t, new ArrayList<>(), null, true))
                        .items().add(new Item("identity", "Ảnh CCCD", "Đã xác minh", "Ảnh mới, chờ đối chiếu", "Chờ duyệt"));
        model.addAttribute("cards", new ArrayList<>(map.values()));
        model.addAttribute("tab", tab);
        model.addAttribute("pendingCount", pendingChangeCount());
        model.addAttribute("changeNote", "Chỉ thông tin đã duyệt mới hiển thị với phụ huynh");
        return "admin/changes";
    }

    long pendingChangeCount() {
        long n = changes.findByStatusOrderByCreatedAtDesc(ChangeStatus.PENDING).stream().map(c -> c.getTutor().getId()).distinct().count();
        var ids = new java.util.HashSet<Long>();
        certificates.findByStatus(Approval.PENDING).stream().filter(c -> c.getTutor().getProfileStatus() == Approval.APPROVED).forEach(c -> ids.add(c.getTutor().getId()));
        tutors.findAll().stream().filter(t -> t.getProfileStatus() == Approval.APPROVED && t.getIdentityStatus() == Approval.PENDING).forEach(t -> ids.add(t.getId()));
        changes.findByStatusOrderByCreatedAtDesc(ChangeStatus.PENDING).forEach(c -> ids.add(c.getTutor().getId()));
        return ids.size();
    }

    /** Duyệt hoặc từ chối mọi thay đổi đang chờ của một gia sư (từ chối phải có lý do). */
    @PostMapping("/thay-doi-ho-so/{tutorId}")
    String decideChanges(@PathVariable Long tutorId, @RequestParam boolean approve, @RequestParam(defaultValue = "") String reason,
                         Principal principal, RedirectAttributes ra) {
        TutorProfile t = tutors.findById(tutorId).orElseThrow(Core::notFound);
        Core.require(approve || !reason.isBlank(), "Từ chối phải nhập lý do.");
        int done = 0;
        for (var c : changes.findByTutorAndStatus(t, ChangeStatus.PENDING)) {
            if (approve) {
                if ("SUBJECTS".equals(c.getField())) t.setSubjects(c.getNewValue());
                if ("GRADES".equals(c.getField())) t.setGrades(c.getNewValue());
            }
            c.setStatus(approve ? ChangeStatus.APPROVED : ChangeStatus.REJECTED);
            c.setDecidedBy(core.me(principal)); c.setDecidedAt(LocalDateTime.now()); c.setReason(approve ? null : Core.text(reason, 300));
            done++;
        }
        for (var c : certificates.findByTutor(t)) if (c.getStatus() == Approval.PENDING) {
            if (approve) { var blockers = identityChecks.certificateBlockers(c); Core.require(blockers.isEmpty(), "Chưa thể duyệt bằng: " + String.join("; ", blockers)); }
            c.setStatus(approve ? Approval.APPROVED : Approval.REJECTED); c.setNote(approve ? null : Core.text(reason, 250)); done++;
        }
        if (t.getIdentityStatus() == Approval.PENDING) {
            if (approve) { var blockers = identityChecks.identityBlockers(t); Core.require(blockers.isEmpty(), "Chưa thể duyệt danh tính: " + String.join("; ", blockers)); }
            t.setIdentityStatus(approve ? Approval.APPROVED : Approval.REJECTED); done++;
        }
        Core.require(done > 0, "Không có thay đổi nào đang chờ.");
        core.notify(t.getAccount(), approve ? "Thay đổi hồ sơ của bạn đã được duyệt." : "Thay đổi hồ sơ bị từ chối: " + reason, "/gs/ho-so");
        core.audit(principal, "Thay đổi hồ sơ gia sư #" + t.getAccount().getId() + ": " + (approve ? "duyệt" : "từ chối " + reason));
        ra.addFlashAttribute("ok", approve ? "Đã duyệt thay đổi." : "Đã từ chối thay đổi.");
        return "redirect:/admin/thay-doi-ho-so";
    }
}
