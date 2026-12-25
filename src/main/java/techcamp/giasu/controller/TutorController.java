package techcamp.giasu.controller;

import java.security.Principal;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import techcamp.giasu.model.*;
import techcamp.giasu.model.Types.*;
import techcamp.giasu.repo.Repos.*;
import techcamp.giasu.service.Core;
import techcamp.giasu.service.Matching;

@Controller
@RequestMapping("/gs")
@Transactional
public class TutorController {
    private final Certificates certificates;
    private final Requests requests;
    private final Invitations invitations;
    private final Lessons lessons;
    private final Students students;
    private final Receipts receipts;
    private final Parents parents;
    private final Core core;
    private final Matching matching;
    private final techcamp.giasu.service.LessonRules rules;
    private final Questions questions;
    private final TestResults results;
    private final Tickets tickets;
    private final techcamp.giasu.service.Verification verification;
    private final techcamp.giasu.service.IdentityChecks identityChecks;
    private final Reviews reviews;
    private final ProfileChanges profileChanges;
    private final MeetingSlots meetingSlots;

    public TutorController(Questions questions, TestResults results, techcamp.giasu.service.LessonRules rules, Certificates certificates, Requests requests, Invitations invitations, Lessons lessons,
                           Students students, Receipts receipts, Parents parents, Core core, Matching matching,
                           ProfileChanges profileChanges, MeetingSlots meetingSlots, Reviews reviews, Tickets tickets,
                           techcamp.giasu.service.Verification verification, techcamp.giasu.service.IdentityChecks identityChecks) {
        this.identityChecks = identityChecks;
        this.verification = verification; this.tickets = tickets; this.reviews = reviews; this.profileChanges = profileChanges; this.meetingSlots = meetingSlots;
        this.certificates = certificates; this.requests = requests; this.invitations = invitations;
        this.lessons = lessons; this.students = students; this.receipts = receipts; this.parents = parents;
        this.core = core; this.matching = matching; this.rules = rules; this.questions = questions; this.results = results;
    }

    @GetMapping
    String home(Principal principal, Model model) {
        TutorProfile t = core.tutor(principal);
        List<Invitation> invites = invitations.findByTutorOrderByCreatedAtDesc(t);
        var asked = invites.stream().map(i -> i.getRequest().getId()).collect(Collectors.toSet());
        model.addAttribute("t", t);
        model.addAttribute("invites", invites.stream().filter(i -> i.getStatus() == InviteStatus.PENDING).toList());
        model.addAttribute("items", classes(t).stream().filter(i -> !asked.contains(i.id())).toList());
        model.addAttribute("subjects", split(t.getSubjects()));
        var all = lessons.findByTutorOrderByStartAtDesc(t);
        var now = LocalDateTime.now();
        var weekStart = now.toLocalDate().with(java.time.DayOfWeek.MONDAY).atStartOfDay();
        model.addAttribute("today", all.stream().filter(l -> l.getStartAt().toLocalDate().equals(now.toLocalDate()) && l.getStatus() != LessonStatus.CANCELLED)
                .sorted(Comparator.comparing(Lesson::getStartAt)).toList());
        model.addAttribute("kUpcoming", all.stream().filter(l -> l.getStatus() == LessonStatus.UPCOMING && l.getStartAt().isAfter(now)).count());
        model.addAttribute("kClasses", all.stream().filter(l -> l.getStatus() == LessonStatus.UPCOMING || l.getStatus() == LessonStatus.ONGOING)
                .map(l -> l.getStudentName() + "|" + l.getSubject()).distinct().count());
        model.addAttribute("kWeek", all.stream().filter(l -> !l.getStartAt().isBefore(weekStart) && l.getStartAt().isBefore(weekStart.plusDays(7)) && l.getStatus() != LessonStatus.CANCELLED).count());
        var rv = reviews.findByTutorAndHiddenFalseOrderByCreatedAtDesc(t);
        model.addAttribute("kRating", rv.stream().mapToInt(Review::getStars).average().orElse(0));
        model.addAttribute("kReviews", rv.size());
        var reportLimit = core.number("REPORT_DEADLINE_HOURS", 24);
        model.addAttribute("kReports", all.stream().filter(l -> l.getStatus() == LessonStatus.DONE && l.getReportedAt() == null).count());
        int done = 0, total = 6;
        if (t.getBio() != null && !t.getBio().isBlank()) done++;
        if (t.getSubjects() != null && !t.getSubjects().isBlank() && t.getFee() > 0) done++;
        if (t.getArea() != null && !t.getArea().isBlank()) done++;
        if (t.getIdentityStatus() == Approval.APPROVED || t.getIdFront() != null) done++;
        if (certificates.findByTutor(t).size() > 0) done++;
        if (t.getAchievements() != null && !t.getAchievements().isBlank()) done++;
        model.addAttribute("complete", done * 100 / total);
        model.addAttribute("notes", core.notes(core.me(principal)).stream().limit(3).toList());
        return "gs/home";
    }

    @PostMapping("/vi-tri")
    String location(Principal principal, @RequestParam double lat, @RequestParam double lng) {
        Core.require(Math.abs(lat) <= 90 && Math.abs(lng) <= 180, "Vị trí không hợp lệ.");
        TutorProfile t = core.tutor(principal);
        t.setLat(lat); t.setLng(lng);
        return "redirect:/gs/tim-lop";
    }

    private static boolean fits(TutorRequest r, TutorProfile t) {
        return Matching.contains(t.getSubjects(), r.getSubject()) && (r.getTutorRank() == null || r.getTutorRank() == t.getTutorRank());
    }

    @PostMapping("/san-sang")
    String toggleAvailable(Principal principal) {
        TutorProfile t = core.tutor(principal);
        Core.require(!t.isSuspended(), "Hồ sơ đang tạm đình chỉ trong lúc trung tâm xác minh, chưa thể bật nhận lớp.");
        Core.require(t.isAvailable() || t.isListed(), "Hồ sơ cần được duyệt trước khi bật nhận lớp.");
        t.setAvailable(!t.isAvailable());
        return "redirect:/gs";
    }

    // ----- Hồ sơ -----

    @GetMapping("/ho-so")
    String profile(Principal principal, @RequestParam(defaultValue = "false") boolean edit, Model model) {
        TutorProfile t = core.tutor(principal);
        if (!edit && (t.getProfileStatus() != Approval.NONE || t.getSubmittedAt() != null)) return profilePage("xac-minh", principal, model);
        model.addAttribute("t", t);
        model.addAttribute("certs", certificates.findByTutor(t));
        model.addAttribute("subjects", core.names(CatalogType.SUBJECT));
        model.addAttribute("grades", core.names(CatalogType.GRADE));
        model.addAttribute("areas", core.names(CatalogType.AREA));
        model.addAttribute("slots", Core.SLOTS);
        model.addAttribute("programs", core.names(CatalogType.PROGRAM));
        model.addAttribute("buildings", core.names(CatalogType.BUILDING));
        model.addAttribute("myPrograms", split(t.getPrograms()));
        model.addAttribute("mySubjects", split(t.getSubjects()));
        model.addAttribute("myGrades", split(t.getGrades()));
        model.addAttribute("mySlots", split(t.getSchedule()));
        model.addAttribute("stage", techcamp.giasu.service.ReviewFlow.stage(t, certificates.findByTutor(t).stream().anyMatch(c -> c.getStatus() == Approval.PENDING)));
        model.addAttribute("supplementLines", t.getSupplement() == null || t.getSupplement().isBlank() ? List.<String>of() : List.of(t.getSupplement().split("\n")));
        model.addAttribute("meeting", meetingSlots.findByTutorOrderByStartAtDesc(t).stream()
                .filter(m -> m.getStatus() != SlotStatus.OPEN).findFirst().orElse(null));
        model.addAttribute("pendingChanges", profileChanges.findByTutorAndStatus(t, ChangeStatus.PENDING));
        var certList = certificates.findByTutor(t);
        var checks = new ArrayList<Check>();
        checks.add(new Check("Thông tin cơ bản", t.getBio() != null && !t.getBio().isBlank() && t.getArea() != null));
        checks.add(new Check("Chuyên môn, học phí", t.getSubjects() != null && !t.getSubjects().isBlank() && t.getFee() > 0));
        checks.add(new Check("Bằng cấp, chứng chỉ", !certList.isEmpty()));
        checks.add(new Check("CCCD và chân dung", t.getIdentityStatus() != Approval.NONE));
        checks.add(new Check("Thành tích nổi bật", t.getAchievements() != null && !t.getAchievements().isBlank()));
        model.addAttribute("checks", checks);
        model.addAttribute("complete", checks.stream().filter(Check::ok).count() * 100 / checks.size());
        model.addAttribute("heading", "Chỉnh sửa hồ sơ");
        model.addAttribute("back", "/gs");
        return "gs/profile";
    }

    /** Tạo (hoặc thay) yêu cầu đổi thông tin chờ duyệt; không làm gì nếu giá trị không đổi. */
    private void requestChange(TutorProfile t, String field, String label, String oldValue, String newValue) {
        String old = oldValue == null ? "" : oldValue;
        var pending = profileChanges.findByTutorAndStatus(t, ChangeStatus.PENDING).stream().filter(c -> c.getField().equals(field)).toList();
        pending.forEach(profileChanges::delete);
        if (old.equals(newValue)) return;
        ProfileChange c = new ProfileChange();
        c.setTutor(t); c.setField(field); c.setLabel(label); c.setOldValue(old); c.setNewValue(Core.text(newValue, 900));
        profileChanges.save(c);
    }

    private static List<String> split(String csv) {
        return csv == null || csv.isBlank() ? List.of() : List.of(csv.split(",\\s*"));
    }

    @PostMapping("/ho-so")
    String saveProfile(Principal principal, @RequestParam String fullName, @RequestParam String area,
                       @RequestParam String bio, @RequestParam(required = false) Double lat,
                       @RequestParam(required = false) Double lng, @RequestParam(required = false) MultipartFile avatar,
                       @RequestParam(required = false) List<String> subjects, @RequestParam(required = false) List<String> grades,
                       @RequestParam(defaultValue = "0") long fee, @RequestParam(defaultValue = "0") int experienceYears,
                       @RequestParam(defaultValue = "") String achievements, @RequestParam(defaultValue = "2") int radiusKm,
                       @RequestParam(required = false) List<String> slots,
                       @RequestParam(defaultValue = "false") boolean acceptTrial,
                       @RequestParam(defaultValue = "false") boolean publicOnGoogle,
                       @RequestParam(defaultValue = "") String school,
                       @RequestParam(defaultValue = "false") boolean resident, @RequestParam(defaultValue = "") String building,
                       @RequestParam(required = false) List<String> programs, @RequestParam(defaultValue = "") String strengths,
                       RedirectAttributes ra) {
        TutorProfile t = core.tutor(principal);
        Core.require(!fullName.isBlank(), "Vui lòng nhập họ tên.");
        Core.require(subjects != null && grades != null, "Chọn ít nhất một môn và một cấp.");
        Core.require(fee > 0 && experienceYears >= 0 && experienceYears < 60, "Học phí hoặc kinh nghiệm không hợp lệ.");
        Core.require(radiusKm >= 1 && radiusKm <= 30, "Bán kính từ 1 đến 30 km.");
        t.getAccount().setFullName(Core.text(fullName, 80));
        t.setArea(area); t.setBio(Core.text(bio, 2000)); t.setLat(lat); t.setLng(lng);
        String newSubjects = String.join(", ", subjects), newGrades = String.join(", ", grades);
        if (t.getProfileStatus() == Approval.APPROVED) {
            // hồ sơ đã duyệt: đổi môn dạy / cấp học phải chờ quản trị viên duyệt, trong lúc chờ vẫn hiển thị thông tin cũ
            requestChange(t, "SUBJECTS", "Môn dạy", t.getSubjects(), newSubjects);
            requestChange(t, "GRADES", "Cấp học", t.getGrades(), newGrades);
        } else { t.setSubjects(newSubjects); t.setGrades(newGrades); }
        t.setFee(fee);
        t.setExperienceYears(experienceYears); t.setAchievements(Core.text(achievements, 2000));
        t.setSchool(Core.text(school, 150)); t.setRadiusKm(radiusKm); t.setAcceptTrial(acceptTrial); t.setPublicOnGoogle(publicOnGoogle);
        t.setSchedule(slots == null ? "" : String.join(", ", slots.stream().filter(Core.SLOTS::contains).toList()));
        t.setResident(resident);
        t.setBuilding(core.names(CatalogType.BUILDING).contains(building) ? building : null);
        t.setPrograms(programs == null ? "" : String.join(", ", programs.stream().filter(core.names(CatalogType.PROGRAM)::contains).toList()));
        t.setStrengths(Core.text(strengths, 500));
        String file = core.saveImage(avatar, false);
        if (file != null) t.setAvatar(file);
        return saved(ra);
    }

    /** Các trang con của hồ sơ ứng tuyển: xác minh, nộp, trạng thái, lịch gặp, bổ sung, kết quả. */
    @GetMapping("/ho-so/{page:xac-minh|nop|trang-thai|lich-gap|bo-sung|ket-qua}")
    String profilePage(@PathVariable String page, Principal principal, Model model) {
        TutorProfile t = core.tutor(principal);
        var certList = certificates.findByTutor(t);
        model.addAttribute("t", t);
        model.addAttribute("certs", certList);
        model.addAttribute("stage", techcamp.giasu.service.ReviewFlow.stage(t, certList.stream().anyMatch(c -> c.getStatus() == Approval.PENDING)));
        model.addAttribute("supplementLines", t.getSupplement() == null || t.getSupplement().isBlank() ? List.<String>of() : List.of(t.getSupplement().split("\n")));
        model.addAttribute("meetings", meetingSlots.findByTutorOrderByStartAtDesc(t).stream().filter(m -> m.getStatus() != SlotStatus.OPEN).toList());
        model.addAttribute("meeting", meetingSlots.findByTutorOrderByStartAtDesc(t).stream().filter(m -> m.getStatus() != SlotStatus.OPEN).findFirst().orElse(null));
        model.addAttribute("office", core.setting("OFFICE_ADDRESS", "Văn phòng CoreLink"));
        var checks = new ArrayList<Check>();
        checks.add(new Check("CCCD và ảnh chân dung", t.getIdentityStatus() != Approval.NONE));
        checks.add(new Check("Bằng cấp, chứng chỉ", !certList.isEmpty()));
        checks.add(new Check("Môn và cấp lớp dạy", t.getSubjects() != null && !t.getSubjects().isBlank()));
        checks.add(new Check("Học phí và khu vực", t.getFee() > 0 && t.getArea() != null && !t.getArea().isBlank()));
        checks.add(new Check("Cam kết Thông tư 29/2024 & 19/2026", t.getCommittedAt() != null));
        model.addAttribute("checks", checks);
        model.addAttribute("ready", checks.stream().limit(4).allMatch(Check::ok));
        model.addAttribute("page", page);
        model.addAttribute("identityDocuments", List.of(
                document(t, "front", "CCCD mặt trước", t.getIdFront(), t.getIdFrontUploadedAt()),
                document(t, "back", "CCCD mặt sau", t.getIdBack(), t.getIdBackUploadedAt()),
                document(t, "portrait", "Ảnh chân dung", t.getPortrait(), t.getPortraitUploadedAt()),
                document(t, "selfie", "Ảnh cầm CCCD kèm mã", t.getIdSelfie(), t.getIdSelfieUploadedAt())));
        if (t.getIdChallenge() == null) t.setIdChallenge(techcamp.giasu.service.IdentityChecks.newChallenge());
        model.addAttribute("challenge", t.getIdChallenge());
        model.addAttribute("identityEditable", t.getIdentityStatus() != Approval.PENDING);
        model.addAttribute("badgeGranted", t.isVerified() && t.getContractSignedAt() != null);
        var layers = verification.layers(t);
        model.addAttribute("layers", layers);
        model.addAttribute("layerDone", verification.doneCount(layers));
        var verificationAlerts = new ArrayList<>(supplementLines(t));
        certList.stream().filter(c -> c.getStatus() == Approval.REJECTED).forEach(c -> verificationAlerts.add(c.getTitle() + ": " + (c.getNote() == null ? "Cần bổ sung ảnh." : c.getNote())));
        if (t.getIdentityStatus() == Approval.REJECTED && verificationAlerts.isEmpty() && t.getRejectReason() != null) verificationAlerts.add(t.getRejectReason());
        model.addAttribute("verificationAlerts", verificationAlerts.stream().distinct().toList());
        return "gs/sub";
    }

    public record IdentityDocument(String key, String label, String file, LocalDateTime uploadedAt, String note) {
        public boolean needsReplacement() { return !note.isBlank(); }
    }

    private IdentityDocument document(TutorProfile t, String key, String label, String file, LocalDateTime time) {
        String note = supplementLines(t).stream().filter(s -> s.toLowerCase(java.util.Locale.ROOT).startsWith(label.toLowerCase(java.util.Locale.ROOT)))
                .map(s -> s.contains(":") ? s.substring(s.indexOf(':') + 1).strip() : "Cần tải lại ảnh theo yêu cầu của quản trị viên.").findFirst().orElse("");
        return new IdentityDocument(key, label, file, time, note);
    }

    private List<String> supplementLines(TutorProfile t) {
        return t.getSupplement() == null || t.getSupplement().isBlank() ? List.of() : List.of(t.getSupplement().split("\n"));
    }

    private void resolveSupplement(TutorProfile t, List<String> labels) {
        String remaining = supplementLines(t).stream().filter(s -> labels.stream().noneMatch(label -> s.equalsIgnoreCase(label)
                || s.toLowerCase(java.util.Locale.ROOT).startsWith(label.toLowerCase(java.util.Locale.ROOT) + ":")))
                .collect(Collectors.joining("\n"));
        t.setSupplement(remaining.isBlank() ? null : remaining);
    }

    @PostMapping("/ho-so/gui-duyet")
    String submit(Principal principal, @RequestParam(defaultValue = "false") boolean commit, RedirectAttributes ra) {
        TutorProfile t = core.tutor(principal);
        Core.require(commit, "Bạn cần xác nhận cam kết trước khi gửi duyệt.");
        Core.require(t.getIdNumberHash() != null, "Hãy khai số CCCD, họ tên và ngày sinh ở mục Xác minh trước khi gửi duyệt.");
        t.setCommittedAt(LocalDateTime.now());
        Core.require(!split(t.getSubjects()).isEmpty() && t.getFee() > 0 && t.getArea() != null && !t.getArea().isBlank(),
                "Hãy điền khu vực, môn dạy và học phí trước khi gửi duyệt.");
        Core.require(t.getProfileStatus() != Approval.APPROVED, "Hồ sơ đã được duyệt.");
        Core.require(t.getResubmitAfter() == null || !java.time.LocalDate.now().isBefore(t.getResubmitAfter()),
                "Hồ sơ chưa đạt, bạn có thể nộp lại từ ngày " + (t.getResubmitAfter() == null ? "" : t.getResubmitAfter().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"))) + ".");
        t.setProfileStatus(Approval.PENDING);
        t.setStage(ReviewStage.SUBMITTED); t.setSubmittedAt(LocalDateTime.now());
        t.setSupplement(null); t.setFailReason(null); t.setFailNote(null); t.setResubmitAfter(null); t.setIdMatch(null);
        ra.addFlashAttribute("ok", "Đã gửi hồ sơ, chờ quản trị viên duyệt.");
        return "redirect:/gs/ho-so/xac-minh";
    }

    /** Gia sư xác nhận sẽ đến buổi mời gặp tại văn phòng. */
    @GetMapping("/danh-gia")
    String myReviews(Principal principal, Model model) {
        TutorProfile t = core.tutor(principal);
        var list = reviews.findByTutorAndHiddenFalseOrderByCreatedAtDesc(t);
        model.addAttribute("t", t);
        model.addAttribute("reviews", list);
        model.addAttribute("avg", list.stream().mapToInt(Review::getStars).average().orElse(0));
        model.addAttribute("trials", lessons.findByTutorOrderByStartAtDesc(t).stream()
                .filter(l -> l.getType() == LessonType.TRIAL && l.getTrialDecision() != null).toList());
        return "gs/reviews";
    }

    @PostMapping("/danh-gia/{id}/tra-loi")
    String replyReview(@PathVariable Long id, @RequestParam String reply, Principal principal, RedirectAttributes ra) {
        TutorProfile t = core.tutor(principal);
        Review r = reviews.findById(id).filter(x -> x.getTutor().getId().equals(t.getId())).orElseThrow(Core::notFound);
        Core.require(r.getTutorReply() == null, "Bạn chỉ trả lời công khai một lần cho mỗi đánh giá.");
        Core.require(!reply.isBlank(), "Hãy nhập nội dung trả lời.");
        r.setTutorReply(Core.text(reply, 500));
        ra.addFlashAttribute("ok", "Đã đăng trả lời công khai.");
        return "redirect:/gs/danh-gia";
    }

    /** Thay đổi hồ sơ đang chờ duyệt: so sánh trước/sau và hủy. */
    @GetMapping("/ho-so/thay-doi")
    String changes(Principal principal, Model model) {
        TutorProfile t = core.tutor(principal);
        model.addAttribute("t", t);
        model.addAttribute("pending", profileChanges.findByTutorAndStatus(t, ChangeStatus.PENDING));
        return "gs/changes";
    }

    @PostMapping("/ho-so/thay-doi/huy")
    String cancelChanges(Principal principal, RedirectAttributes ra) {
        TutorProfile t = core.tutor(principal);
        profileChanges.deleteAll(profileChanges.findByTutorAndStatus(t, ChangeStatus.PENDING));
        ra.addFlashAttribute("ok", "Đã hủy các thay đổi đang chờ duyệt.");
        return "redirect:/gs/ho-so/thay-doi";
    }

    /** Gia sư báo cáo một đánh giá sai sự thật để quản trị kiểm duyệt. */
    @PostMapping("/danh-gia/{id}/bao-cao")
    String reportReview(@PathVariable Long id, @RequestParam String reason, Principal principal, RedirectAttributes ra) {
        TutorProfile t = core.tutor(principal);
        Review r = reviews.findById(id).filter(x -> x.getTutor().getId().equals(t.getId())).orElseThrow(Core::notFound);
        Core.require(!reason.isBlank(), "Hãy nêu lý do báo cáo.");
        r.setReportReason(Core.text(reason, 200));
        r.setReportedAt(LocalDateTime.now());
        ra.addFlashAttribute("ok", "Đã gửi báo cáo, quản trị sẽ kiểm duyệt.");
        return "redirect:/gia-su/" + t.getId();
    }

    /** Rút hồ sơ khi chưa có kết quả. */
    @PostMapping("/ho-so/rut")
    String withdraw(Principal principal, @RequestParam String reason, RedirectAttributes ra) {
        TutorProfile t = core.tutor(principal);
        Core.require(t.getProfileStatus() == Approval.PENDING, "Chỉ rút được hồ sơ đang chờ kết quả.");
        Core.require(!reason.isBlank(), "Hãy chọn lý do rút hồ sơ.");
        t.setProfileStatus(Approval.NONE);
        t.setStage(null);
        core.audit(principal, "Gia sư rút hồ sơ: " + Core.text(reason, 100));
        ra.addFlashAttribute("ok", "Đã rút hồ sơ ứng tuyển.");
        return "redirect:/gs/ho-so";
    }

    /** Giải trình báo cáo vi phạm trong 48 giờ. */
    @GetMapping("/vi-pham")
    String violations(Principal principal, Model model) {
        var me = core.me(principal);
        model.addAttribute("list", tickets.findAllByOrderByCreatedAtDesc().stream()
                .filter(x -> x.getType() == TicketType.VIOLATION && x.getTarget() != null && x.getTarget().getId().equals(me.getId())).toList());
        return "gs/violations";
    }

    @PostMapping("/vi-pham/{id}")
    String explain(@PathVariable Long id, @RequestParam String explanation, Principal principal, RedirectAttributes ra) {
        var me = core.me(principal);
        Ticket x = tickets.findById(id).filter(v -> v.getTarget() != null && v.getTarget().getId().equals(me.getId())).orElseThrow(Core::notFound);
        Core.require(x.getExplainedAt() == null, "Bạn đã gửi giải trình.");
        Core.require(!explanation.isBlank(), "Hãy nhập nội dung giải trình.");
        x.setExplanation(Core.text(explanation, 2000));
        x.setExplainedAt(LocalDateTime.now());
        if (x.getHandler() != null) core.notify(x.getHandler(), "Gia sư đã gửi giải trình cho phiếu \"" + x.getSubject() + "\"", "/admin/phieu/" + id);
        ra.addFlashAttribute("ok", "Đã gửi giải trình.");
        return "redirect:/gs/vi-pham";
    }

    /** Xin đổi lịch gặp: trả khung giờ về danh sách trống để quản trị mời lại. */
    @PostMapping("/ho-so/lich-gap/doi")
    String rescheduleMeeting(Principal principal, RedirectAttributes ra) {
        TutorProfile t = core.tutor(principal);
        var slot = meetingSlots.findByTutorOrderByStartAtDesc(t).stream()
                .filter(m -> m.getStatus() == SlotStatus.INVITED || m.getStatus() == SlotStatus.CONFIRMED).findFirst()
                .orElseThrow(() -> new techcamp.giasu.service.BizException("Hiện chưa có lịch mời gặp."));
        slot.setStatus(SlotStatus.OPEN);
        slot.setTutor(null);
        if (slot.getHost() != null) core.notify(slot.getHost(), t.getAccount().getFullName() + " xin đổi lịch gặp.", "/admin/lich-moi-gap");
        ra.addFlashAttribute("ok", "Đã gửi đề nghị đổi lịch, quản trị viên sẽ mời lại.");
        return "redirect:/gs/ho-so/lich-gap";
    }

    @PostMapping("/ho-so/lich-gap/xac-nhan")
    String confirmMeeting(Principal principal, RedirectAttributes ra) {
        TutorProfile t = core.tutor(principal);
        var slot = meetingSlots.findByTutorOrderByStartAtDesc(t).stream().filter(m -> m.getStatus() == SlotStatus.INVITED).findFirst()
                .orElseThrow(() -> new techcamp.giasu.service.BizException("Hiện chưa có lịch mời gặp cần xác nhận."));
        slot.setStatus(SlotStatus.CONFIRMED);
        if (slot.getHost() != null) core.notify(slot.getHost(), t.getAccount().getFullName() + " đã xác nhận lịch gặp.", "/admin/lich-moi-gap");
        ra.addFlashAttribute("ok", "Đã xác nhận lịch gặp.");
        return "redirect:/gs/ho-so";
    }

    @PostMapping("/ho-so/bang-cap")
    String addCertificate(Principal principal, @RequestParam String title, @RequestParam MultipartFile file,
                          @RequestParam(defaultValue = "") String issuer, @RequestParam(defaultValue = "") String serialNo,
                          @RequestParam(defaultValue = "") String holderName, @RequestParam(required = false) Integer gradYear, RedirectAttributes ra) {
        Core.require(!title.isBlank() && !file.isEmpty(), "Nhập tên bằng cấp và chọn ảnh.");
        Core.require(!issuer.isBlank() && !serialNo.isBlank() && !holderName.isBlank() && gradYear != null,
                "Nhập đủ nơi cấp, số hiệu, họ tên trên bằng và năm tốt nghiệp để trung tâm đối chiếu với trường.");
        Core.require(gradYear >= 1950 && gradYear <= LocalDateTime.now().getYear(), "Năm tốt nghiệp không hợp lệ.");
        Certificate c = new Certificate();
        c.setTutor(core.tutor(principal)); c.setTitle(Core.text(title, 200)); c.setFile(core.saveImage(file, true));
        c.setIssuer(Core.text(issuer, 150)); c.setSerialNo(Core.text(serialNo, 60)); c.setHolderName(Core.text(holderName, 100)); c.setGradYear(gradYear);
        c.setFileHash(techcamp.giasu.service.IdentityChecks.hashFile(file));
        certificates.save(c);
        ra.addFlashAttribute("ok", "Đã gửi bằng cấp, chờ quản trị viên duyệt.");
        return "redirect:/gs/ho-so/xac-minh";
    }

    @PostMapping("/ho-so/bang-cap/{id}/thay")
    String replaceCertificate(@PathVariable Long id, @RequestParam MultipartFile file, Principal principal, RedirectAttributes ra) {
        Certificate c = certificates.findById(id).orElseThrow(Core::notFound);
        TutorProfile t = core.tutor(principal);
        Core.own(c.getTutor().getId().equals(t.getId()));
        Core.require(!file.isEmpty(), "Chọn ảnh bằng cấp mới.");
        String replacement = core.saveImage(file, true);
        String old = c.getFile();
        c.setFile(replacement); c.setStatus(Approval.PENDING); c.setNote(null); c.setUploadedAt(LocalDateTime.now());
        c.setFileHash(techcamp.giasu.service.IdentityChecks.hashFile(file));
        c.setSchoolStatus(SchoolConfirm.NONE); c.setSchoolRequestedAt(null); c.setSchoolAnsweredAt(null);
        resolveSupplement(t, List.of(c.getTitle()));
        if (old != null) core.delete(old, true);
        ra.addFlashAttribute("ok", "Đã thay bằng cấp. Tệp mới cần được quản trị viên duyệt lại.");
        return "redirect:/gs/ho-so/xac-minh";
    }

    @PostMapping("/ho-so/bang-cap/{id}/xoa")
    String removeCertificate(@PathVariable Long id, Principal principal) {
        Certificate c = certificates.findById(id).orElseThrow(Core::notFound);
        Core.own(c.getTutor().getId().equals(core.tutor(principal).getId()));
        certificates.delete(c);
        return "redirect:/gs/ho-so";
    }

    @PostMapping("/ho-so/cccd")
    String identity(Principal principal, @RequestParam(required = false) MultipartFile front, @RequestParam(required = false) MultipartFile back,
                    @RequestParam(required = false) MultipartFile portrait, @RequestParam(required = false) MultipartFile selfie, RedirectAttributes ra) {
        TutorProfile t = core.tutor(principal);
        Core.require(t.getIdentityStatus() != Approval.PENDING, "Giấy tờ đang chờ xác minh, chưa thể thay ảnh.");
        boolean hasFront = front != null && !front.isEmpty(), hasBack = back != null && !back.isEmpty(), hasPortrait = portrait != null && !portrait.isEmpty();
        boolean hasSelfie = selfie != null && !selfie.isEmpty();
        Core.require(hasFront || hasBack || hasPortrait || hasSelfie, "Chọn ít nhất một ảnh giấy tờ cần tải lên.");
        if (hasFront) techcamp.giasu.service.IdentityChecks.rememberImage(t, "front", techcamp.giasu.service.IdentityChecks.hashFile(front));
        if (hasBack) techcamp.giasu.service.IdentityChecks.rememberImage(t, "back", techcamp.giasu.service.IdentityChecks.hashFile(back));
        if (hasPortrait) techcamp.giasu.service.IdentityChecks.rememberImage(t, "portrait", techcamp.giasu.service.IdentityChecks.hashFile(portrait));
        if (hasSelfie) {
            techcamp.giasu.service.IdentityChecks.rememberImage(t, "selfie", techcamp.giasu.service.IdentityChecks.hashFile(selfie));
            String old = t.getIdSelfie(); t.setIdSelfie(core.saveImage(selfie, true)); t.setIdSelfieUploadedAt(LocalDateTime.now());
            if (old != null) core.delete(old, true);
            if (t.getIdChallenge() == null) t.setIdChallenge(techcamp.giasu.service.IdentityChecks.newChallenge());
            resolveSupplementSelfie(t);
        }
        var resolved = new ArrayList<String>();
        var now = LocalDateTime.now();
        if (hasFront) { String old = t.getIdFront(); t.setIdFront(core.saveImage(front, true)); t.setIdFrontUploadedAt(now); resolved.add("CCCD mặt trước"); if (old != null) core.delete(old, true); }
        if (hasBack) { String old = t.getIdBack(); t.setIdBack(core.saveImage(back, true)); t.setIdBackUploadedAt(now); resolved.add("CCCD mặt sau"); if (old != null) core.delete(old, true); }
        if (hasPortrait) { String old = t.getPortrait(); t.setPortrait(core.saveImage(portrait, true)); t.setPortraitUploadedAt(now); resolved.add("Ảnh chân dung"); if (old != null) core.delete(old, true); }
        resolveSupplement(t, resolved);
        boolean complete = t.getIdFront() != null && t.getIdBack() != null && t.getPortrait() != null;
        boolean needsMore = supplementLines(t).stream().anyMatch(s -> List.of("CCCD mặt trước", "CCCD mặt sau", "Ảnh chân dung").stream()
                .anyMatch(label -> s.toLowerCase(java.util.Locale.ROOT).startsWith(label.toLowerCase(java.util.Locale.ROOT))));
        t.setIdentityStatus(complete ? (needsMore ? Approval.REJECTED : Approval.PENDING) : Approval.NONE);
        t.setIdMatch(null);
        if (complete && t.getSupplement() == null && t.getProfileStatus() != Approval.APPROVED && t.getStage() == ReviewStage.SUPPLEMENT) {
            t.setStage(ReviewStage.SUBMITTED); t.setSubmittedAt(now);
            if (t.getProfileStatus() == Approval.REJECTED) t.setProfileStatus(Approval.PENDING);
        }
        ra.addFlashAttribute("ok", complete && !needsMore ? "Đã gửi CCCD, chờ xác minh." : "Đã lưu ảnh. Hãy bổ sung các mục còn thiếu.");
        return "redirect:/gs/ho-so/xac-minh";
    }

    private void resolveSupplementSelfie(TutorProfile t) { resolveSupplement(t, List.of("Ảnh cầm CCCD kèm mã")); }

    /** Gia sư khai số CCCD, họ tên và ngày sinh. Số thật không được lưu, chỉ lưu băm và 4 số cuối. */
    @PostMapping("/ho-so/cccd/thong-tin")
    String identityInfo(Principal principal, @RequestParam String idNumber, @RequestParam String fullName,
                        @RequestParam @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate birthDate,
                        RedirectAttributes ra) {
        TutorProfile t = core.tutor(principal);
        Core.require(t.getIdentityStatus() != Approval.PENDING || t.getIdNumberHash() == null, "Giấy tờ đang chờ xác minh, chưa thể sửa thông tin.");
        String number = idNumber.replaceAll("\\s", "");
        Core.require(!fullName.isBlank() && birthDate.isBefore(java.time.LocalDate.now()) && birthDate.isAfter(java.time.LocalDate.of(1930, 1, 1)), "Nhập họ tên và ngày sinh hợp lệ.");
        var problems = techcamp.giasu.service.IdentityChecks.numberProblems(number, birthDate);
        Core.require(problems.isEmpty(), problems.isEmpty() ? "" : problems.getFirst());
        t.setIdNumberHash(identityChecks.hashNumber(number)); t.setIdLast4(number.substring(8));
        t.setIdFullName(Core.text(fullName, 100)); t.setIdBirthDate(birthDate);
        boolean complete = t.getIdFront() != null && t.getIdBack() != null && t.getPortrait() != null;
        if (complete && t.getIdentityStatus() == Approval.APPROVED) { t.setIdentityStatus(Approval.PENDING); t.setIdMatch(null); }
        ra.addFlashAttribute("ok", "Đã lưu thông tin CCCD." + (identityChecks.duplicateNumber(t) ? " Số này đang gắn với một hồ sơ khác, quản trị viên sẽ liên hệ xác minh." : ""));
        return "redirect:/gs/ho-so/xac-minh";
    }

    private static String saved(RedirectAttributes ra) {
        ra.addFlashAttribute("ok", "Đã lưu.");
        return "redirect:/gs/ho-so";
    }

        // ----- Bài kiểm tra đầu vào -----

    @GetMapping("/kiem-tra")
    String test(Principal principal, @RequestParam(defaultValue = "") String subject, jakarta.servlet.http.HttpSession session, Model model) {
        TutorProfile t = core.tutor(principal);
        var mine = results.findByTutorOrderByCreatedAtDesc(t);
        model.addAttribute("subjects", split(t.getSubjects()).stream().filter(s -> !questions.findBySubjectOrderById(s).isEmpty()).toList());
        model.addAttribute("results", mine);
        model.addAttribute("subject", subject);
        if (!subject.isEmpty()) {
            requireCanTest(t, subject, mine);
            // tải lại trang vẫn là bộ câu cũ, không đổi đề để chọn câu dễ
            @SuppressWarnings("unchecked") List<Long> issued = (List<Long>) session.getAttribute("test:" + subject);
            if (issued == null) {
                var all = new ArrayList<>(questions.findBySubjectOrderById(subject));
                java.util.Collections.shuffle(all);
                issued = new ArrayList<>(all.stream().limit(10).map(Question::getId).toList());
                session.setAttribute("test:" + subject, issued);
            }
            model.addAttribute("questions", questions.findAllById(issued));
        }
        model.addAttribute("heading", "Kiểm tra đầu vào");
        model.addAttribute("back", "/gs/ho-so");
        return "gs/test";
    }

    private void requireCanTest(TutorProfile t, String subject, List<TestResult> mine) {
        Core.require(split(t.getSubjects()).contains(subject), "Bạn chưa khai dạy môn này.");
        Core.require(mine.stream().noneMatch(x -> x.getSubject().equals(subject) && x.getCreatedAt().isAfter(LocalDateTime.now().minusHours(24))),
                "Mỗi môn chỉ làm một lần trong 24 giờ.");
    }

    @PostMapping("/kiem-tra")
    String submitTest(Principal principal, @RequestParam String subject, @RequestParam Map<String, String> form,
                      jakarta.servlet.http.HttpSession session, RedirectAttributes ra) {
        TutorProfile t = core.tutor(principal);
        requireCanTest(t, subject, results.findByTutorOrderByCreatedAtDesc(t));
        @SuppressWarnings("unchecked") List<Long> issued = (List<Long>) session.getAttribute("test:" + subject);
        Core.require(issued != null, "Đề đã hết hạn, hãy mở lại bài kiểm tra.");
        var list = questions.findAllById(issued);
        TestResult result = new TestResult();
        result.setTutor(t); result.setSubject(subject); result.setTotal(list.size());
        result.setCorrect((int) list.stream().filter(q -> String.valueOf(q.getAnswer()).equals(form.get("q" + q.getId()))).count());
        results.save(result);
        session.removeAttribute("test:" + subject);
        ra.addFlashAttribute("ok", "Bạn đúng " + result.getCorrect() + "/" + result.getTotal() + " câu.");
        return "redirect:/gs/kiem-tra";
    }

    // ----- Tìm lớp & kết nối -----

    public record ClassItem(Long id, boolean instant, String type, String subject, String grade, String school, String area,
                            long fee, String schedule, boolean trial, String note, Double distance, Double lat, Double lng) {
        public String distanceText() {
            if (distance == null) return null;
            return distance < 1 ? Math.round(distance * 10) * 100 + "m" : distance + " km";
        }
    }

    /** Lớp đang mở, gần nhất xếp trước. Học ngay chỉ hiện khi gia sư đang sẵn sàng và phù hợp. */
    private List<ClassItem> classes(TutorProfile t) {
        return classes(t, t.getLat(), t.getLng());
    }

    private List<ClassItem> classes(TutorProfile t, Double lat, Double lng) {
        if (t.isSuspended()) return List.of();
        int wait = core.number("INSTANT_WAIT_MINUTES", 30);
        return requests.findByStatusOrderByCreatedAtDesc(RequestStatus.OPEN).stream()
                .filter(r -> r.getType() != RequestType.INSTANT
                        || (t.isListed() && t.isAvailable() && !r.expired(wait) && fits(r, t)))
                // chưa khai môn/cấp thì xem được tất cả
                .filter(r -> (t.getSubjects() == null || t.getSubjects().isBlank() || Matching.contains(t.getSubjects(), r.getSubject()))
                        && (t.getGrades() == null || t.getGrades().isBlank() || Matching.contains(t.getGrades(), r.getGrade())))
                .map(r -> {
                    ParentProfile p = parents.findByAccount(r.getParent()).orElse(null);
                    if (p != null && !p.isAcceptingInvites()) return null;
                    return new ClassItem(r.getId(), r.getType() == RequestType.INSTANT, r.getType().getLabel(), r.getSubject(),
                            r.getGrade(), t.isListed() && p != null && p.isConsented() ? p.getSchool() : null,
                            r.isOnline() ? "Online" : r.getBuilding() != null ? r.getBuilding() + ", " + r.getArea() : r.getArea(),
                            r.getFee(), r.getSchedule(), r.isTrial(), r.getNote(), distance(lat, lng, r), approx(r.getLat()), approx(r.getLng()));
                })
                .filter(java.util.Objects::nonNull)
                .sorted(Comparator.comparing((ClassItem i) -> i.distance() == null ? Double.MAX_VALUE : i.distance()))
                .toList();
    }

    @GetMapping("/tim-lop")
    String find(Principal principal, @RequestParam(defaultValue = "0") int r, Model model) {
        TutorProfile t = core.tutor(principal);
        model.addAttribute("t", t);
        model.addAttribute("items", classes(t).stream()
                .filter(i -> r <= 0 || (i.distance() != null && i.distance() * 1000 <= r)).toList());
        model.addAttribute("r", r);
        model.addAttribute("heading", "Tìm lớp quanh đây");
        model.addAttribute("back", "/gs");
        return "gs/find";
    }

    /** Dữ liệu cho bản đồ radar. save = true khi vị trí đủ chính xác để ghi vào hồ sơ. */
    @PostMapping("/radar")
    @ResponseBody
    List<ClassItem> radar(Principal principal, @RequestParam(required = false) Double lat,
                          @RequestParam(required = false) Double lng, @RequestParam(defaultValue = "0") int r,
                          @RequestParam(defaultValue = "false") boolean save) {
        TutorProfile t = core.tutor(principal);
        Core.require(lat == null || lng == null || (Math.abs(lat) <= 90 && Math.abs(lng) <= 180), "Vị trí không hợp lệ.");
        if (save && lat != null && lng != null) { t.setLat(lat); t.setLng(lng); }
        return classes(t, lat != null ? lat : t.getLat(), lng != null ? lng : t.getLng()).stream()
                .filter(i -> r <= 0 || (i.distance() != null && i.distance() * 1000 <= r)).toList();
    }

    @GetMapping("/lop/{id}")
    String classDetail(@PathVariable Long id, Principal principal, Model model) {
        TutorProfile t = core.tutor(principal);
        TutorRequest r = requests.findById(id).orElseThrow(Core::notFound);
        Invitation invite = invitations.findByRequestAndTutor(r, t).orElse(null);
        Core.own(invite != null || r.getStatus() == RequestStatus.OPEN);
        model.addAttribute("t", t);
        model.addAttribute("r", r);
        model.addAttribute("invite", invite);
        // chỉ gia sư đã được duyệt mới thấy thông tin của học sinh
        model.addAttribute("p", t.isListed() ? parents.findByAccount(r.getParent()).filter(ParentProfile::isConsented).orElse(null) : null);
        model.addAttribute("distance", distance(t, r));
        model.addAttribute("heading", "Chi tiết học sinh");
        model.addAttribute("back", "/gs");
        model.addAttribute("hideTabs", true);
        return "gs/class";
    }

    /** Làm tròn ~200m để không lộ địa chỉ nhà trước khi ghép lớp. */
    private static Double approx(Double v) { return v == null ? null : Math.round(v * 500) / 500.0; }

    private static Double distance(TutorProfile t, TutorRequest r) {
        return distance(t.getLat(), t.getLng(), r);
    }

    private static Double distance(Double lat, Double lng, TutorRequest r) {
        Double km = r.isOnline() ? null : Matching.km(lat, lng, r.getLat(), r.getLng());
        return km == null ? null : Math.round(km * 10) / 10.0;
    }

    @PostMapping("/yeu-cau/{id}/de-nghi")
    String offer(@PathVariable Long id, @RequestParam(defaultValue = "false") boolean commit, Principal principal,
                 RedirectAttributes ra) {
        Core.require(commit, "Bạn cần cam kết không dạy thêm học sinh chính khóa của mình.");
        TutorProfile t = core.tutor(principal);
        matching.invite(requests.findById(id).orElseThrow(Core::notFound), t, true);
        t.setCommittedAt(LocalDateTime.now());
        ra.addFlashAttribute("ok", "Đã gửi đề nghị dạy.");
        return "redirect:/gs";
    }

        /** Gia sư đề xuất giờ học thử; phụ huynh đồng ý thì lịch mới có hiệu lực. */
    @PostMapping("/yeu-cau/{id}/hoc-thu")
    String proposeTrial(@PathVariable Long id, @RequestParam(defaultValue = "false") boolean commit,
                        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startAt, Principal principal) {
        TutorProfile t = core.tutor(principal);
        commit(t, commit);
        TutorRequest r = requests.findById(id).orElseThrow(Core::notFound);
        Core.require(t.isListed() && t.isTrialAccepted(), "Hồ sơ cần được duyệt và đang nhận học thử.");
        Core.require(r.getStatus() == RequestStatus.OPEN, "Yêu cầu này đã được ghép hoặc đã hủy.");
        ParentProfile p = parents.findByAccount(r.getParent()).filter(ParentProfile::isConsented).orElse(null);
        Core.require(p != null && p.isAcceptingInvites(), "Phụ huynh hiện không nhận lời mời.");
        Core.require(startAt.isAfter(LocalDateTime.now()), "Thời gian phải ở tương lai.");
        matching.requireFree(t, startAt, Core.TRIAL_MINUTES, null);
        String subject = r.getSubject() + " - " + r.getGrade();
        Core.require(lessons.findByTutorOrderByStartAtDesc(t).stream().noneMatch(l -> l.getStatus() == LessonStatus.REQUESTED
                && l.getParent() != null && l.getParent().getId().equals(r.getParent().getId()) && subject.equals(l.getSubject())),
                "Bạn đã gửi đề xuất học thử cho lớp này.");
        Lesson l = new Lesson();
        l.setTutor(t); l.setParent(r.getParent()); l.setStudentName(p.getStudentName()); l.setSubject(subject);
        l.setType(LessonType.TRIAL); l.setStatus(LessonStatus.REQUESTED); l.setStartAt(startAt); l.setMinutes(Core.TRIAL_MINUTES);
        l.setFee(r.getFee() > 0 ? r.getFee() : t.getFee()); l.setLocation(r.isOnline() ? "Học online" : r.getArea());
        l.setProposedBy(t.getAccount());
        lessons.save(l);
        core.notify(r.getParent(), "Gia sư " + t.getAccount().getFullName() + " đề xuất một buổi học thử.", "/buoi-hoc/" + l.getId());
        return "redirect:/buoi-hoc/" + l.getId();
    }

    @PostMapping("/yeu-cau/{id}/nhan-ngay")
    String takeInstant(@PathVariable Long id, @RequestParam(defaultValue = "false") boolean commit, Principal principal) {
        TutorProfile t = core.tutor(principal);
        commit(t, commit);
        TutorRequest r = requests.findById(id).orElseThrow(Core::notFound);
        Core.require(t.isListed() && t.isAvailable(), "Hãy bật trạng thái sẵn sàng (hồ sơ cần được duyệt).");
        Core.require(r.getType() == RequestType.INSTANT && fits(r, t), "Yêu cầu này không phù hợp với hồ sơ của bạn.");
        Core.require(!r.expired(core.number("INSTANT_WAIT_MINUTES", 30)), "Yêu cầu học ngay này đã hết thời gian chờ.");
        matching.match(r, t);
        return "redirect:/gs";
    }

    @PostMapping("/loi-moi/{id}")
    String answer(@PathVariable Long id, @RequestParam boolean accept,
                  @RequestParam(defaultValue = "false") boolean commit, Principal principal) {
        Invitation i = invitations.findById(id).orElseThrow(Core::notFound);
        Core.own(i.getTutor().getId().equals(core.tutor(principal).getId()) && !i.isFromTutor());
        Core.require(i.getStatus() == InviteStatus.PENDING, "Lời mời này đã được trả lời.");
        if (accept) {
            commit(i.getTutor(), commit);
            matching.match(i.getRequest(), i.getTutor());
        }
        else {
            i.setStatus(InviteStatus.DECLINED);
            core.notify(i.getRequest().getParent(), "Gia sư " + i.getTutor().getAccount().getFullName() + " đã từ chối lời mời.",
                    "/ph/yeu-cau/" + i.getRequest().getId());
        }
        return "redirect:/gs";
    }

    /** Mọi cách nhận lớp đều phải kèm cam kết không dạy thêm học sinh chính khóa. */
    private static void commit(TutorProfile t, boolean agreed) {
        Core.require(agreed, "Bạn cần tích cam kết trước khi nhận lớp.");
        t.setCommittedAt(LocalDateTime.now());
    }

    // ----- Học sinh, lịch dạy, thu nhập, phiếu thu -----

    /** Phụ huynh đã ghép với gia sư qua ứng dụng. */
    private Map<Long, Account> linkedParents(TutorProfile t) {
        Map<Long, Account> map = new LinkedHashMap<>();
        lessons.findByTutorOrderByStartAtDesc(t).stream()
                .filter(l -> l.getParent() != null && l.getStatus() != LessonStatus.REQUESTED)
                .forEach(l -> map.putIfAbsent(l.getParent().getId(), l.getParent()));
        return map;
    }

        public record Day(java.time.LocalDate date, String name, List<Lesson> lessons) {}

    public record Check(String label, boolean ok) {}
    static final String[] DAYS = {"T2", "T3", "T4", "T5", "T6", "T7", "CN"};
    static final int[] HOURS = {8, 10, 14, 16, 18, 20};

    @GetMapping("/lich-ranh")
    String freeSlots(Principal principal, Model model) {
        TutorProfile t = core.tutor(principal);
        var set = new java.util.HashSet<>(java.util.Arrays.asList((t.getFreeSlots() == null ? "" : t.getFreeSlots()).split(",")));
        model.addAttribute("t", t);
        model.addAttribute("days", DAYS);
        model.addAttribute("hours", HOURS);
        model.addAttribute("on", set);
        model.addAttribute("count", set.stream().filter(s -> !s.isBlank()).count());
        var monday = java.time.LocalDate.now().with(java.time.DayOfWeek.MONDAY).atStartOfDay();
        model.addAttribute("booked", lessons.findByTutorOrderByStartAtDesc(t).stream()
                .filter(l -> l.getStatus() != LessonStatus.CANCELLED && !l.getStartAt().isBefore(monday) && l.getStartAt().isBefore(monday.plusDays(7))).count());
        return "gs/free";
    }

    @PostMapping("/lich-ranh")
    String saveFreeSlots(Principal principal, @RequestParam(required = false) List<String> slot, RedirectAttributes ra) {
        TutorProfile t = core.tutor(principal);
        var valid = new ArrayList<String>();
        for (String s : slot == null ? List.<String>of() : slot) {
            String[] p = s.split("-");
            if (p.length == 2 && java.util.Arrays.asList(DAYS).contains(p[0]) && java.util.Arrays.stream(HOURS).anyMatch(h -> String.valueOf(h).equals(p[1]))) valid.add(s);
        }
        t.setFreeSlots(String.join(",", valid));
        var byDay = new LinkedHashMap<String, List<String>>();
        for (String d : DAYS) for (int h : HOURS) if (valid.contains(d + "-" + h)) byDay.computeIfAbsent(d, k -> new ArrayList<>()).add(String.format("%02d:00", h));
        t.setSchedule(byDay.entrySet().stream().map(e -> e.getKey() + " " + String.join(", ", e.getValue())).collect(Collectors.joining(" · ")));
        ra.addFlashAttribute("ok", "Đã lưu lịch rảnh.");
        return "redirect:/gs/lich-ranh";
    }

    @GetMapping("/lich-day")
    String schedule(Principal principal, @RequestParam(required = false) LessonType type,
                    @RequestParam(defaultValue = "week") String tab, @RequestParam(defaultValue = "0") int week, Model model) {
        rules.autoConfirm();
        TutorProfile t = core.tutor(principal);
        if ("week".equals(tab)) {
            int offset = Math.max(-52, Math.min(52, week));
            var monday = java.time.LocalDate.now().with(java.time.DayOfWeek.MONDAY).plusWeeks(offset);
            var all = lessons.findByTutorOrderByStartAtDesc(t).reversed().stream()
                    .filter(l -> l.getStatus() != LessonStatus.CANCELLED && (type == null || l.getType() == type)).toList();
            String[] names = {"Thứ 2", "Thứ 3", "Thứ 4", "Thứ 5", "Thứ 6", "Thứ 7", "Chủ nhật"};
            model.addAttribute("days", java.util.stream.IntStream.range(0, 7).mapToObj(i -> new Day(monday.plusDays(i), names[i],
                    all.stream().filter(l -> l.getStartAt().toLocalDate().equals(monday.plusDays(i))).toList())).toList());
            model.addAttribute("week", offset);
        }
        List<Lesson> list = lessons.findByTutorOrderByStartAtDesc(t).stream()
                .filter(l -> type == null || l.getType() == type)
                .filter(l -> switch (tab) {
                    case "live" -> l.getStatus() == LessonStatus.ONGOING;
                    case "wait" -> l.getStatus() == LessonStatus.DONE && l.getReportedAt() != null && !l.isParentConfirmed();
                    case "done" -> l.getStatus() == LessonStatus.DONE && (l.getReportedAt() == null || l.isParentConfirmed());
                    case "cancelled" -> l.getStatus() == LessonStatus.CANCELLED;
                    default -> l.getStatus() == LessonStatus.UPCOMING || l.getStatus() == LessonStatus.REQUESTED;
                }).toList();
        model.addAttribute("t", t);
        model.addAttribute("lessons", "next".equals(tab) ? list.reversed() : list);
        model.addAttribute("students", students.findByTutor(t));
        model.addAttribute("parents", linkedParents(t).values());
        var linkedLearners = new java.util.LinkedHashMap<Long, Learner>();
        lessons.findByTutorOrderByStartAtDesc(t).stream().filter(l -> l.getLearner() != null && !l.getLearner().isArchived())
                .forEach(l -> linkedLearners.putIfAbsent(l.getLearner().getId(), l.getLearner()));
        model.addAttribute("linkedLearners", linkedLearners.values());
        model.addAttribute("tab", tab);
        model.addAttribute("type", type);
        model.addAttribute("soon", LocalDateTime.now().plusHours(1));
        model.addAttribute("radius", core.number("CHECKIN_RADIUS_M", 100));
        model.addAttribute("heading", "Lịch dạy của tôi");
        model.addAttribute("back", "/gs");
        return "gs/schedule";
    }

    @PostMapping("/hoc-sinh")
    String addStudent(Principal principal, @RequestParam String name, @RequestParam String contact,
                      @RequestParam String subject, @RequestParam long fee) {
        Core.require(!name.isBlank() && fee >= 0, "Nhập tên học sinh và học phí hợp lệ.");
        Student s = new Student();
        s.setTutor(core.tutor(principal)); s.setName(Core.text(name, 80)); s.setContact(Core.text(contact, 100));
        s.setSubject(Core.text(subject, 100)); s.setFee(fee);
        students.save(s);
        return "redirect:/gs/lich-day";
    }

    /** who = s:học sinh riêng, p:phụ huynh cũ, l:người học đã có buổi học với gia sư. */
    @PostMapping("/buoi-hoc")
    String addLesson(Principal principal, @RequestParam String who, @RequestParam String subject,
                     @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startAt,
                     @RequestParam int minutes, @RequestParam(defaultValue = "1") int weeks, RedirectAttributes ra) {
        TutorProfile t = core.tutor(principal);
        Core.require(t.canKeepTeaching(), "Hồ sơ đang tạm đình chỉ, bạn chưa thể tạo buổi học mới.");
        Core.require(who.matches("[spl]:\\d{1,18}"), "Chọn học sinh.");
        Core.require(minutes >= 30 && minutes <= 300 && weeks >= 1 && weeks <= 12, "Thời lượng hoặc số tuần không hợp lệ.");
        Core.require(startAt.isAfter(LocalDateTime.now().minusDays(31)), "Thời gian không hợp lệ.");
        Long id = Long.valueOf(who.substring(2));
        Account parent = null;
        Learner learner = null;
        String name;
        long fee = t.getFee();
        if (who.startsWith("s:")) {
            Student s = students.findById(id).orElseThrow(Core::notFound);
            Core.own(s.getTutor().getId().equals(t.getId()));
            name = s.getName(); fee = s.getFee();
        } else if (who.startsWith("l:")) {
            Lesson previous = lessons.findByTutorOrderByStartAtDesc(t).stream()
                    .filter(l -> l.getLearner() != null && l.getLearner().getId().equals(id) && !l.getLearner().isArchived())
                    .findFirst().orElseThrow(Core::notFound);
            learner = previous.getLearner(); parent = previous.getParent(); name = learner.getName(); fee = previous.getFee();
        } else {
            parent = linkedParents(t).get(id);
            Core.own(parent != null);
            name = parents.findByAccount(parent).map(ParentProfile::getStudentName).orElse(parent.getFullName());
            fee = lessons.findByTutorOrderByStartAtDesc(t).stream()
                    .filter(l -> l.getParent() != null && l.getParent().getId().equals(id))
                    .map(Lesson::getFee).findFirst().orElse(fee);
        }
        Account linked = parent;
        Learner selectedLearner = learner;
        Lesson place = linked == null ? null : lessons.findByTutorOrderByStartAtDesc(t).stream()
                .filter(l -> l.getParent() != null && l.getParent().getId().equals(linked.getId()) && l.getLat() != null)
                .filter(l -> selectedLearner == null || (l.getLearner() != null && l.getLearner().getId().equals(selectedLearner.getId())))
                .findFirst().orElse(null);
        List<Lesson> busy = new ArrayList<>(lessons.findByTutorOrderByStartAtDesc(t).stream()
                .filter(l -> l.getStatus() == LessonStatus.UPCOMING || l.getStatus() == LessonStatus.ONGOING).toList());
        for (int w = 0; w < weeks; w++) {
            LocalDateTime from = startAt.plusWeeks(w), to = from.plusMinutes(minutes);
            Core.require(busy.stream().noneMatch(l -> l.getStartAt().isBefore(to) && l.getStartAt().plusMinutes(l.getMinutes()).isAfter(from)),
                    "Trùng lịch với một buổi khác.");
            Lesson l = new Lesson();
            l.setTutor(t); l.setParent(parent); l.setStudentName(name); l.setSubject(Core.text(subject, 100));
            l.setLearner(learner);
            l.setType(LessonType.ROUTE); l.setStartAt(from); l.setMinutes(minutes); l.setFee(fee);
            if (place != null) { l.setLat(place.getLat()); l.setLng(place.getLng()); l.setLocation(place.getLocation()); }
            lessons.save(l);
        }
        if (parent != null) core.notify(parent, t.getAccount().getFullName() + " đã thêm lịch học mới.", "/buoi-hoc");
        ra.addFlashAttribute("ok", "Đã thêm lịch.");
        return "redirect:/gs/lich-day";
    }

    public record IncomeRow(String student, String key, int sessions, long amount) {}

    @GetMapping("/thu-nhap")
    String income(Principal principal, @RequestParam(required = false) String period, Model model) {
        TutorProfile t = core.tutor(principal);
        YearMonth month = month(period);
        List<IncomeRow> rows = rows(t, month);
        model.addAttribute("period", month.toString());
        model.addAttribute("rows", rows);
        model.addAttribute("sessions", rows.stream().mapToInt(IncomeRow::sessions).sum());
        model.addAttribute("total", rows.stream().mapToLong(IncomeRow::amount).sum());
        model.addAttribute("receipts", receipts.findByTutorOrderByCreatedAtDesc(t));
        model.addAttribute("heading", "Thu nhập");
        model.addAttribute("back", "/gs/ho-so");
        return "gs/income";
    }

    private static YearMonth month(String period) {
        try { return period == null || period.isBlank() ? YearMonth.now() : YearMonth.parse(period); }
        catch (java.time.format.DateTimeParseException e) { return YearMonth.now(); }
    }

    private List<IncomeRow> rows(TutorProfile t, YearMonth month) {
        Map<String, IncomeRow> map = new LinkedHashMap<>();
        lessons.findByTutorOrderByStartAtDesc(t).stream()
                .filter(l -> l.getStatus() == LessonStatus.DONE && YearMonth.from(l.getStartAt()).equals(month))
                .forEach(l -> {
                    String key = (l.getParent() == null ? "s:" : "p:" + l.getParent().getId() + ":") + l.getStudentName();
                    map.merge(key, new IncomeRow(l.getStudentName(), key, 1, l.getFee()),
                            (a, b) -> new IncomeRow(a.student(), a.key(), a.sessions() + 1, a.amount() + b.amount()));
                });
        return List.copyOf(map.values());
    }

    @PostMapping("/phieu-thu")
    String receipt(Principal principal, @RequestParam String period, @RequestParam String key,
                   @RequestParam(defaultValue = "") String note, RedirectAttributes ra) {
        TutorProfile t = core.tutor(principal);
        IncomeRow row = rows(t, month(period)).stream().filter(x -> x.key().equals(key)).findFirst().orElseThrow(Core::notFound);
        Receipt r = new Receipt();
        r.setTutor(t); r.setStudentName(row.student()); r.setPeriod(month(period).toString());
        r.setSessions(row.sessions()); r.setAmount(row.amount()); r.setNote(Core.text(note, 250));
        if (key.startsWith("p:")) r.setParent(linkedParents(t).get(Long.valueOf(key.split(":")[1])));
        receipts.save(r);
        if (r.getParent() != null)
            core.notify(r.getParent(), "Phiếu thu học phí tháng " + r.getPeriod() + " từ " + t.getAccount().getFullName(), "/ph");
        ra.addFlashAttribute("ok", r.getParent() != null ? "Đã gửi phiếu thu cho phụ huynh." : "Đã tạo phiếu thu.");
        return "redirect:/gs/thu-nhap?period=" + r.getPeriod();
    }
}
