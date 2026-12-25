package techcamp.giasu.controller;

import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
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
import techcamp.giasu.service.Matching;

@Controller
@RequestMapping("/admin")
@Transactional
public class AdminController {
    private final Accounts accounts;
    private final PushDevices devices;
    private final Parents parents;
    private final Tutors tutors;
    private final Certificates certificates;
    private final Requests requests;
    private final Invitations invitations;
    private final Lessons lessons;
    private final Tickets tickets;
    private final Messages messages;
    private final Reviews reviews;
    private final AuditLogs audits;
    private final Catalog catalog;
    private final Violations violations;
    private final Questions questions;
    private final TestResults results;
    private final Settings settings;
    private final Core core;
    private final Matching matching;
    private final PasswordEncoder encoder;
    private final MeetingSlots meetingSlots;
    private final ErasureRequests erasures;
    private final Broadcasts broadcasts;
    private final techcamp.giasu.service.BroadcastJob job;
    private final techcamp.giasu.service.Verification verification;
    private final Learners learners;
    private final techcamp.giasu.service.LearnerService learnerService;
    private final techcamp.giasu.service.LegalDocuments legalDocuments;
    private final techcamp.giasu.service.AccountErasure accountErasure;
    private final techcamp.giasu.service.Suspensions suspensions;
    private final techcamp.giasu.service.IdentityChecks identityChecks;

    public AdminController(Questions questions, TestResults results, Violations violations, PushDevices devices, Accounts accounts, Parents parents, Tutors tutors, Certificates certificates, Requests requests,
                           Invitations invitations, Lessons lessons, Tickets tickets, Messages messages, Reviews reviews,
                           AuditLogs audits, Catalog catalog, Settings settings, Core core, Matching matching,
                           PasswordEncoder encoder, MeetingSlots meetingSlots, ErasureRequests erasures, Broadcasts broadcasts, techcamp.giasu.service.BroadcastJob job,
                           Learners learners, techcamp.giasu.service.LearnerService learnerService, techcamp.giasu.service.LegalDocuments legalDocuments,
                           techcamp.giasu.service.AccountErasure accountErasure, techcamp.giasu.service.Verification verification,
                           techcamp.giasu.service.Suspensions suspensions, techcamp.giasu.service.IdentityChecks identityChecks) {
        this.identityChecks = identityChecks;
        this.verification = verification; this.accountErasure = accountErasure; this.suspensions = suspensions;
        this.legalDocuments = legalDocuments;
        this.learners = learners; this.learnerService = learnerService;
        this.job = job; this.meetingSlots = meetingSlots; this.erasures = erasures; this.broadcasts = broadcasts;
        this.questions = questions; this.results = results; this.violations = violations; this.devices = devices; this.accounts = accounts; this.parents = parents; this.tutors = tutors; this.certificates = certificates;
        this.requests = requests; this.invitations = invitations; this.lessons = lessons; this.tickets = tickets;
        this.messages = messages; this.reviews = reviews; this.audits = audits; this.catalog = catalog;
        this.settings = settings; this.core = core; this.matching = matching; this.encoder = encoder;
    }

    public record Stat(String label, Object value) {}

    public record TutorStat(TutorProfile tutor, long done, long cancelled, double rating, long late) {
        public long lateRate() { return done == 0 ? 0 : late * 100 / done; }
        public long cancelRate() { return done + cancelled == 0 ? 0 : cancelled * 100 / (done + cancelled); }
    }

    /** Trễ: quá hạn mà chưa nộp, hoặc đã nộp sau hạn. */
    private static boolean late(Lesson l, int hours) {
        if (l.getStatus() != LessonStatus.DONE || l.getCheckOutAt() == null) return false;
        LocalDateTime deadline = l.getCheckOutAt().plusHours(hours);
        return (l.getReportedAt() == null ? LocalDateTime.now() : l.getReportedAt()).isAfter(deadline);
    }

    private List<TutorStat> quality() {
        var all = lessons.findAll();
        int hours = core.number("REPORT_DEADLINE_HOURS", 24);
        return tutors.findAll().stream().map(t -> {
            var own = all.stream().filter(l -> l.getTutor().getId().equals(t.getId())).toList();
            return new TutorStat(t, own.stream().filter(l -> l.getStatus() == LessonStatus.DONE).count(),
                    own.stream().filter(l -> l.getStatus() == LessonStatus.CANCELLED).count(),
                    reviews.findByTutorAndHiddenFalseOrderByCreatedAtDesc(t).stream().mapToInt(Review::getStars).average().orElse(0),
                    own.stream().filter(l -> late(l, hours)).count());
        }).toList();
    }

    public record Todo(String icon, String tone, String label, long n, String href) {}
    public record Bar(String day, long n, int pct, boolean max) {}
    public record Funnel(String label, long n, int pct, String css) {}

    /** Hồ sơ gia sư kèm chặng duyệt và hạn xử lý (chỉ hồ sơ đã gửi mới có chặng). */
    private List<Applicant> applicants() {
        var certs = certificates.findAll();
        int sla = core.number("REVIEW_SLA_DAYS", 3);
        var today = LocalDate.now();
        return tutors.findAll().stream().map(t -> {
            var own = certs.stream().filter(c -> c.getTutor().getId().equals(t.getId())).toList();
            boolean pendingCert = own.stream().anyMatch(c -> c.getStatus() == Approval.PENDING);
            var stage = ReviewFlow.stage(t, pendingCert);
            // hạn xử lý chỉ chạy khi hồ sơ đang chờ quản trị viên (không tính lúc chờ gia sư bổ sung)
            Long left = stage != null && stage.isOpen() && stage != ReviewStage.SUPPLEMENT
                    ? ReviewFlow.daysLeft(ReviewFlow.submitted(t), sla, today) : null;
            return new Applicant(t, own.stream().anyMatch(c -> c.getStatus() == Approval.APPROVED),
                    state(t, pendingCert), stage, left);
        }).filter(a -> a.stage() != null).toList();
    }

    /** Hồ sơ chờ quá hạn SLA duyệt. */
    private long overdueReviews(List<Applicant> all) {
        return all.stream().filter(a -> a.slaLeft() != null && a.slaLeft() < 0).count();
    }

    @GetMapping
    String dashboard(Model model, Principal principal) {
        AdminRole role = core.me(principal).getAdminRole();
        List<TutorRequest> all = requests.findAll();
        var apps = applicants();
        var today = LocalDate.now();
        long newToday = accounts.findAll().stream().filter(a -> a.getRole() != Role.ADMIN && a.getCreatedAt().toLocalDate().equals(today)).count();
        long newYesterday = accounts.findAll().stream().filter(a -> a.getRole() != Role.ADMIN && a.getCreatedAt().toLocalDate().equals(today.minusDays(1))).count();
        var allLessons = lessons.findAll();
        long running = allLessons.stream().filter(l -> l.getStatus() != LessonStatus.CANCELLED)
                .map(l -> l.getTutor().getId() + "-" + (l.getParent() == null ? 0 : l.getParent().getId()) + "-" + l.getSubject()).distinct().count();
        long todayLessons = allLessons.stream().filter(l -> l.getStartAt() != null && l.getStartAt().toLocalDate().equals(today)).count();
        long matched = all.stream().filter(r -> r.getStatus() == RequestStatus.MATCHED).count();
        long waiting = apps.stream().filter(a -> a.stage().isOpen()).count();
        long overdue = overdueReviews(apps);
        model.addAttribute("newToday", newToday);
        model.addAttribute("newDelta", newYesterday == 0 ? null : (int) ((newToday - newYesterday) * 100 / newYesterday));
        model.addAttribute("running", running);
        model.addAttribute("todayLessons", todayLessons);
        model.addAttribute("matchRate", all.isEmpty() ? null : (int) (matched * 100 / all.size()));
        model.addAttribute("waiting", waiting);
        model.addAttribute("overdue", overdue);
        // Việc cần xử lý ngay
        int hours = core.number("REPORT_DEADLINE_HOURS", 24);
        int waitMinutes = core.number("INSTANT_WAIT_MINUTES", 30);
        long openLong = all.stream().filter(r -> r.getStatus() == RequestStatus.OPEN && r.getCreatedAt().isBefore(LocalDateTime.now().minusMinutes(waitMinutes))).count();
        long unassigned = tickets.findAll().stream().filter(t -> t.getStatus() != TicketStatus.DONE && t.getHandler() == null).count();
        long noReport = allLessons.stream().filter(l -> l.getStatus() == LessonStatus.DONE && l.getReportedAt() == null && l.getCheckOutAt() != null
                && l.getCheckOutAt().plusHours(hours).isBefore(LocalDateTime.now())).count();
        var todo = new java.util.ArrayList<Todo>();
        if (role != AdminRole.SUPPORT) todo.add(new Todo("doc", "r", "Hồ sơ quá hạn duyệt", overdue, "/admin/duyet"));
        if (role != AdminRole.REVIEWER) {
            todo.add(new Todo("target", "y", "Yêu cầu chờ ghép hơn " + waitMinutes + " phút", openLong, "/admin/yeu-cau"));
            todo.add(new Todo("flag", "y", "Phiếu hỗ trợ chưa phân công", unassigned, "/admin/phieu"));
            todo.add(new Todo("clock", "y", "Buổi học chưa báo cáo quá " + hours + " giờ", noReport, "/admin/buoi-hoc?late=true"));
        }
        model.addAttribute("todo", todo);
        // Yêu cầu ghép lớp 7 ngày qua
        var names = new String[]{"CN", "T2", "T3", "T4", "T5", "T6", "T7"};
        var counts = new long[7];
        for (int i = 0; i < 7; i++) { var d = today.minusDays(6 - i); counts[i] = all.stream().filter(r -> r.getCreatedAt().toLocalDate().equals(d)).count(); }
        long peak = java.util.Arrays.stream(counts).max().orElse(0);
        var bars = new java.util.ArrayList<Bar>();
        for (int i = 0; i < 7; i++) {
            var d = today.minusDays(6 - i);
            bars.add(new Bar(names[d.getDayOfWeek().getValue() % 7], counts[i], peak == 0 ? 6 : (int) Math.max(6, counts[i] * 100 / peak), peak > 0 && counts[i] == peak));
        }
        model.addAttribute("bars", bars);
        model.addAttribute("barTotal", java.util.Arrays.stream(counts).sum());
        model.addAttribute("barAvg", java.util.Arrays.stream(counts).sum() / 7.0);
        // Tuyển gia sư
        long submitted = apps.size();
        long interviewed = apps.stream().filter(a -> a.t().getInterviewScore() != null || a.stage() == ReviewStage.INVITED || a.stage() == ReviewStage.PASSED).count();
        long passed = apps.stream().filter(a -> a.stage() == ReviewStage.PASSED).count();
        long base = Math.max(1, submitted);
        model.addAttribute("funnel", List.of(new Funnel("Đã nộp hồ sơ", submitted, 100, "s1"),
                new Funnel("Đã phỏng vấn", interviewed, (int) (interviewed * 100 / base), "s2"),
                new Funnel("Đã duyệt", passed, (int) (passed * 100 / base), "s3")));
        return "admin/dashboard";
    }

    /** Thống kê chất lượng gia sư và tuyển dụng. */
    @GetMapping("/thong-ke")
    String statistics(@RequestParam(defaultValue = "quality") String tab, Model model) {
        model.addAttribute("tab", tab);
        var q = quality();
        var all = lessons.findAll();
        double rating = reviews.findAll().stream().filter(r -> !r.isHidden()).mapToInt(Review::getStars).average().orElse(0);
        long done = q.stream().mapToLong(TutorStat::done).sum();
        long cancelled = q.stream().mapToLong(TutorStat::cancelled).sum();
        long late = q.stream().mapToLong(TutorStat::late).sum();
        var monthStart = LocalDate.now().withDayOfMonth(1).atStartOfDay();
        var apps = applicants();
        model.addAttribute("avgRating", rating);
        model.addAttribute("cancelRate", done + cancelled == 0 ? 0 : cancelled * 100 / (done + cancelled));
        model.addAttribute("lateRate", done == 0 ? 0 : late * 100 / done);
        model.addAttribute("submittedMonth", apps.stream().filter(a -> ReviewFlow.submitted(a.t()).isAfter(monthStart)).count());
        long submitted = apps.size();
        model.addAttribute("passRate", submitted == 0 ? 0 : apps.stream().filter(a -> a.stage() == ReviewStage.PASSED).count() * 100 / submitted);
        model.addAttribute("waiting", apps.stream().filter(a -> a.stage().isOpen()).count());
        model.addAttribute("quality", q);
        var finished = tutors.findAll().stream().filter(t -> t.getReviewedAt() != null && t.getSubmittedAt() != null
                && !t.getReviewedAt().isBefore(t.getSubmittedAt())).toList();
        model.addAttribute("reviewDays", finished.isEmpty() ? null : finished.stream()
                .mapToDouble(t -> java.time.Duration.between(t.getSubmittedAt(), t.getReviewedAt()).toMinutes() / 1440.0).average().orElse(0));
        model.addAttribute("failReasons", tutors.findAll().stream().filter(t -> t.getStage() == ReviewStage.FAILED && t.getFailReason() != null)
                .collect(Collectors.groupingBy(TutorProfile::getFailReason, Collectors.counting())).entrySet().stream()
                .sorted(java.util.Map.Entry.<String, Long>comparingByValue().reversed()).toList());
        model.addAttribute("cancelReasons", requests.findAll().stream().filter(r -> r.getStatus() == RequestStatus.CANCELLED)
                .collect(Collectors.groupingBy(x -> x.getCancelGroup() != null ? x.getCancelGroup() : "Khác", Collectors.counting())).entrySet());
        return "admin/stats";
    }

    /** Trang "Thêm" trên điện thoại: các mục quản trị còn lại. */
    @GetMapping("/them")
    String more(Model model) { return "admin/more"; }

    /** Xuất CSV (mở được bằng Excel). */
    @GetMapping("/nguoi-dung/xuat-csv")
    ResponseEntity<byte[]> export(Principal principal) {
        var out = new StringBuilder("﻿Họ tên,Vai trò,Ngày tạo,Trạng thái\n");
        accounts.findAll().stream().filter(a -> a.getRole() != Role.ADMIN).forEach(a -> out.append(csv(a.getFullName())).append(',')
                .append(a.getRole().getLabel()).append(',').append(a.getCreatedAt().toLocalDate()).append(',')
                .append(a.isLocked() ? "Bị khóa" : "Hoạt động").append('\n'));
        core.audit(principal, "Xuất danh sách người dùng");
        return ResponseEntity.ok().header("Content-Type", "text/csv; charset=UTF-8")
                .header("Content-Disposition", "attachment; filename=nguoi-dung.csv")
                .body(out.toString().getBytes(StandardCharsets.UTF_8));
    }

    /** Chặn công thức Excel chèn qua tên người dùng. */
    private static String csv(String s) {
        if (s.matches("(?s)^[=+\\-@\\t\\r].*")) s = "'" + s;
        return "\"" + s.replace("\"", "\"\"") + "\"";
    }

        // ----- Báo cáo vận hành (Excel, PDF): không kèm số điện thoại, địa chỉ hay ảnh CCCD -----

    private java.util.Map<String, List<List<Object>>> report() {
        var users = new ArrayList<List<Object>>();
        users.add(List.of("Họ tên", "Vai trò", "Ngày tạo", "Trạng thái"));
        accounts.findAll().stream().filter(a -> a.getRole() != Role.ADMIN).forEach(a -> users.add(List.of(a.getFullName(),
                a.getRole().getLabel(), a.getCreatedAt().toLocalDate().toString(), a.isLocked() ? "Bị khóa" : "Hoạt động")));
        var classes = new ArrayList<List<Object>>();
        classes.add(List.of("Thời gian", "Môn", "Học sinh", "Gia sư", "Loại", "Trạng thái", "Báo cáo"));
        int hours = core.number("REPORT_DEADLINE_HOURS", 24);
        lessons.findAllByOrderByStartAtDesc().forEach(l -> classes.add(List.of(
                l.getStartAt().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")), Objects.toString(l.getSubject(), ""),
                Objects.toString(l.getStudentName(), ""), l.getTutor().getAccount().getFullName(), l.getType().getLabel(), l.getStatus().getLabel(),
                late(l, hours) ? "Trễ" : l.getReportedAt() != null ? "Đã nộp" : "")));
        var tutorRows = new ArrayList<List<Object>>();
        tutorRows.add(List.of("Gia sư", "Buổi hoàn thành", "Buổi hủy", "Tỷ lệ hủy (%)", "Báo cáo trễ", "Tỷ lệ trễ (%)", "Điểm đánh giá"));
        quality().forEach(x -> tutorRows.add(List.of(x.tutor().getAccount().getFullName(), x.done(), x.cancelled(), x.cancelRate(),
                x.late(), x.lateRate(), x.rating() > 0 ? (Object) (Math.round(x.rating() * 10) / 10.0) : "")));
        var sheets = new java.util.LinkedHashMap<String, List<List<Object>>>();
        sheets.put("Người dùng", users);
        sheets.put("Lớp học", classes);
        sheets.put("Chất lượng gia sư", tutorRows);
        var recruitment = new ArrayList<List<Object>>();
        recruitment.add(List.of("Gia sư", "Chặng duyệt", "Ngày nộp", "Ngày kết luận", "Thời gian duyệt (ngày)", "Lý do không đạt"));
        tutors.findAll().stream().filter(t -> ReviewFlow.stage(t, false) != null).forEach(t -> {
            var submitted = ReviewFlow.submitted(t);
            Object days = t.getReviewedAt() == null || t.getReviewedAt().isBefore(submitted) ? ""
                    : Math.round(java.time.Duration.between(submitted, t.getReviewedAt()).toMinutes() / 144.0) / 10.0;
            recruitment.add(List.of(t.getAccount().getFullName(), ReviewFlow.stage(t, false).getLabel(), submitted.toLocalDate().toString(),
                    t.getReviewedAt() == null ? "" : t.getReviewedAt().toLocalDate().toString(), days, Objects.toString(t.getFailReason(), "")));
        });
        sheets.put("Tuyển dụng", recruitment);
        return sheets;
    }

    /** Trang để in hoặc lưu thành PDF từ trình duyệt. */
    @GetMapping("/bao-cao")
    String printReport(Model model, Principal principal) {
        model.addAttribute("sheets", report());
        core.audit(principal, "Xem báo cáo vận hành để in");
        return "admin/report";
    }

    @GetMapping("/bao-cao/excel")
    ResponseEntity<byte[]> excel(Principal principal) {
        core.audit(principal, "Xuất báo cáo vận hành Excel");
        return ResponseEntity.ok().header("Content-Type", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
                .header("Content-Disposition", "attachment; filename=bao-cao.xlsx").body(techcamp.giasu.service.Xlsx.write(report()));
    }

    // ----- Người dùng -----

    public record UserRow(Account u, String area, TutorProfile tutor, long classes, double rating, long done, TutorRank suggested) {}

    @GetMapping("/nguoi-dung")
    String users(@RequestParam(defaultValue = "") String area, @RequestParam(defaultValue = "PARENT") Role role, @RequestParam(defaultValue = "") String q,
                 @RequestParam(required = false) Boolean locked, @RequestParam(required = false) Boolean verified,
                 @RequestParam(defaultValue = "false") boolean students, Model model) {
        Core.own(role != Role.ADMIN);
        String key = q.strip().toLowerCase();
        var all = lessons.findAll();
        model.addAttribute("users", accounts.findByRoleOrderByCreatedAtDesc(role).stream()
                .filter(a -> key.isEmpty() || (a.getFullName() + " " + a.getUsername()).toLowerCase().contains(key))
                .filter(a -> locked == null || a.isLocked() == locked)
                .map(a -> row(a, all))
                .filter(x -> verified == null || (x.tutor() != null && x.tutor().isVerified() == verified))
                .filter(x -> area.isEmpty() || area.equals(x.area()))
                .toList());
        model.addAttribute("area", area);
        model.addAttribute("areas", core.names(CatalogType.AREA));
        model.addAttribute("role", role);
        model.addAttribute("q", q);
        model.addAttribute("locked", locked);
        model.addAttribute("verified", verified); model.addAttribute("studentsTab", students);
        var learnerRows = accounts.findByRoleOrderByCreatedAtDesc(Role.PARENT).stream()
                .flatMap(a -> learnerService.list(a).stream()).toList();
        model.addAttribute("cStudents", learnerRows.size());
        model.addAttribute("learnerRows", learnerRows.stream()
                .filter(l -> locked == null || l.getParent().isLocked() == locked)
                .filter(l -> area.isEmpty() || parents.findByAccount(l.getParent()).map(p -> area.equals(p.getArea())).orElse(false))
                .filter(l -> key.isEmpty() || (l.getName() + " " + l.getParent().getFullName() + " " + l.getSchool()).toLowerCase().contains(key)).toList());
        var parentsAll = accounts.findByRoleOrderByCreatedAtDesc(Role.PARENT);
        var tutorsAll = accounts.findByRoleOrderByCreatedAtDesc(Role.TUTOR);
        model.addAttribute("cParent", parentsAll.size());
        model.addAttribute("cTutor", tutorsAll.size());
        model.addAttribute("kActive", tutorsAll.stream().filter(a -> !a.isLocked()).count());
        model.addAttribute("kLocked", tutorsAll.stream().filter(Account::isLocked).count());
        model.addAttribute("kPending", tutors.findAll().stream().filter(t -> !t.isVerified()).count());
        return "admin/users";
    }

    private UserRow row(Account a, List<Lesson> all) {
        TutorProfile t = a.getRole() == Role.TUTOR ? tutors.findByAccount(a).orElse(null) : null;
        if (t == null) return new UserRow(a, parents.findByAccount(a).map(ParentProfile::getArea).orElse(null), null, 0, 0, 0, null);
        // Số lớp đang dạy = số học sinh còn buổi sắp tới hoặc đang học
        long classes = all.stream().filter(l -> l.getTutor().getId().equals(t.getId())
                        && (l.getStatus() == LessonStatus.UPCOMING || l.getStatus() == LessonStatus.ONGOING))
                .map(l -> (l.getParent() == null ? "" : l.getParent().getId()) + ":" + l.getStudentName()).distinct().count();
        double rating = reviews.findByTutorAndHiddenFalseOrderByCreatedAtDesc(t).stream().mapToInt(Review::getStars).average().orElse(0);
        long done = all.stream().filter(l -> l.getTutor().getId().equals(t.getId()) && l.getStatus() == LessonStatus.DONE).count();
        return new UserRow(a, t.getArea(), t, classes, rating, done, suggestedRank(t, done, rating));
    }

    /** Giỏi: đã xác minh CCCD, đủ số buổi và điểm. Xuất sắc: thêm hợp đồng đã ký, ngưỡng cao hơn. */
    private TutorRank suggestedRank(TutorProfile t, long done, double rating) {
        if (!t.isVerified()) return TutorRank.STANDARD;
        if (t.getContractSignedAt() != null && done >= core.number("RANK_EXCELLENT_LESSONS", 50)
                && rating >= core.decimal("RANK_EXCELLENT_RATING", 4.5)) return TutorRank.EXCELLENT;
        if (done >= core.number("RANK_GOOD_LESSONS", 20) && rating >= core.decimal("RANK_GOOD_RATING", 4.0)) return TutorRank.GOOD;
        return TutorRank.STANDARD;
    }

    private Account user(Long id) {
        return accounts.findById(id).filter(a -> a.getRole() != Role.ADMIN).orElseThrow(Core::notFound);
    }

    @GetMapping("/nguoi-dung/{id}")
    String userDetail(@PathVariable Long id, Model model, Principal principal) {
        Account account = user(id);
        model.addAttribute("learners", account.getRole() == Role.PARENT ? learnerService.list(account) : List.of());
        Account u = user(id);
        model.addAttribute("u", u);
        model.addAttribute("studentProfile", parents.findByAccount(u).orElse(null));
        TutorProfile t = tutors.findByAccount(u).orElse(null);
        model.addAttribute("tutorProfile", t);
        model.addAttribute("lessons", t != null ? lessons.findByTutorOrderByStartAtDesc(t) : lessons.findByParentOrderByStartAtDesc(u));
        model.addAttribute("ranks", TutorRank.values());
        model.addAttribute("requests", requests.findByParentOrderByCreatedAtDesc(u));
        model.addAttribute("violations", violations.findByAccountOrderByCreatedAtDesc(u));
        model.addAttribute("row", row(u, lessons.findAll()));
        core.audit(principal, "Xem hồ sơ người dùng #" + id);
        return "admin/user";
    }

    @PostMapping("/nguoi-dung/{id}/khoa")
    String lock(@PathVariable Long id, @RequestParam boolean locked, @RequestParam(defaultValue = "") String reason, Principal principal) {
        Account u = user(id);
        Core.require(!locked || !reason.isBlank(), "Vui lòng ghi lý do khóa.");
        u.setLocked(locked);
        u.setLockedUntil(null);
        u.setLockReason(locked ? Core.text(reason, 250) : null);
        if (locked) record(u, ViolationLevel.PERMANENT_LOCK, reason, null, principal);
        core.audit(principal, (locked ? "Khóa" : "Mở khóa") + " tài khoản #" + id + " " + reason);
        return "redirect:/admin/nguoi-dung/" + id;
    }

    /** Cấp mật khẩu tạm, chỉ hiện một lần cho nhân viên đã xác minh chủ tài khoản. */
    @PostMapping("/nguoi-dung/{id}/mat-khau")
    String resetPassword(@PathVariable Long id, Principal principal, RedirectAttributes ra) {
        Account u = user(id);
        String chars = "abcdefghjkmnpqrstuvwxyz23456789";
        var random = new java.security.SecureRandom();
        var temp = new StringBuilder();
        for (int i = 0; i < 10; i++) temp.append(chars.charAt(random.nextInt(chars.length())));
        u.setPassword(encoder.encode(temp));
        core.audit(principal, "Đặt lại mật khẩu tài khoản #" + id);
        ra.addFlashAttribute("ok", "Mật khẩu tạm: " + temp + " (chỉ hiện một lần, nhắc người dùng đổi ngay).");
        return "redirect:/admin/nguoi-dung/" + id;
    }

    /** Chế tài theo cấp độ: cảnh cáo, hạ hạng, tạm khóa, khóa vĩnh viễn. */
    @PostMapping("/nguoi-dung/{id}/che-tai")
    String sanction(@PathVariable Long id, @RequestParam ViolationLevel level, @RequestParam String reason,
                    @RequestParam(defaultValue = "7") int days, Principal principal) {
        Account u = user(id);
        Core.require(!reason.isBlank(), "Vui lòng ghi lý do.");
        LocalDateTime until = null;
        String message = "Cảnh cáo vi phạm: " + reason;
        switch (level) {
            case WARNING -> u.setWarnings(u.getWarnings() + 1);
            case DEMOTE -> {
                TutorProfile t = tutors.findByAccount(u).orElse(null);
                Core.require(t != null && t.getTutorRank() != TutorRank.STANDARD, "Chỉ hạ được hạng của gia sư đang trên hạng Tiêu chuẩn.");
                t.setTutorRank(TutorRank.values()[t.getTutorRank().ordinal() - 1]);
                message = "Bạn bị hạ xuống hạng " + t.getTutorRank().getLabel() + ": " + reason;
            }
            case TEMP_LOCK -> {
                Core.require(days >= 1 && days <= 365, "Số ngày tạm khóa từ 1 đến 365.");
                Core.require(!u.isLocked(), "Tài khoản đang bị khóa.");
                until = LocalDateTime.now().plusDays(days);
                u.setLocked(true); u.setLockedUntil(until); u.setLockReason(Core.text(reason, 250));
                message = "Tài khoản bị tạm khóa " + days + " ngày: " + reason;
            }
            case PERMANENT_LOCK -> {
                u.setLocked(true); u.setLockedUntil(null); u.setLockReason(Core.text(reason, 250));
                message = "Tài khoản bị khóa: " + reason;
            }
        }
        record(u, level, reason, until, principal);
        tutors.findByAccount(u).ifPresent(tp -> {
            tp.setQualityCheckedAt(LocalDateTime.now());
            if (tp.isSuspended()) suspensions.lift(tp, "đã áp dụng chế tài: " + level.getLabel(), principal);
        });
        core.notify(u, message, "/ho-tro");
        core.audit(principal, level.getLabel() + " tài khoản #" + id + ": " + reason);
        return "redirect:/admin/nguoi-dung/" + id;
    }

    private void record(Account u, ViolationLevel level, String reason, LocalDateTime until, Principal principal) {
        Violation v = new Violation();
        v.setAccount(u); v.setLevel(level); v.setReason(Core.text(reason, 500)); v.setLockedUntil(until);
        v.setAdmin(core.me(principal));
        violations.save(v);
    }

    @PostMapping("/nguoi-dung/{id}/hang")
    String rank(@PathVariable Long id, @RequestParam TutorRank tutorRank, Principal principal) {
        TutorProfile t = tutors.findByAccount(user(id)).orElseThrow(Core::notFound);
        t.setTutorRank(tutorRank);
        core.audit(principal, "Đổi hạng gia sư #" + id + " thành " + tutorRank.getLabel());
        return "redirect:/admin/nguoi-dung/" + id;
    }

    /** Xóa dữ liệu cá nhân nhưng giữ bản ghi buổi học (ẩn danh). */
    @PostMapping("/nguoi-dung/{id}/an-danh")
    String anonymize(@PathVariable Long id, @RequestParam(defaultValue = "false") boolean verified,
                     @RequestParam(defaultValue = "") String note, Principal principal, RedirectAttributes ra) {
        Account u = user(id);
        Core.require(verified && !note.isBlank(), "Hãy gọi xác minh đúng chủ tài khoản, đánh dấu và ghi cách xác minh trước khi xóa.");
        eraseAccount(u);
        core.audit(principal, "Xóa dữ liệu cá nhân tài khoản #" + id + ", đã xác minh: " + note);
        ra.addFlashAttribute("ok", "Đã xóa dữ liệu cá nhân.");
        return "redirect:/admin/nguoi-dung/" + id;
    }

    /** Xóa dữ liệu cá nhân, giữ lại mã giao dịch và lịch sử buổi học để đối chiếu theo luật. */
    private void eraseAccount(Account u) {
        accountErasure.erase(u);
    }

    private void deleteFile(String name, boolean isPrivate) {
        core.delete(name, isPrivate);
    }

    // ----- Duyệt & xác minh -----

    public record Applicant(TutorProfile t, boolean hasCertificate, String state, ReviewStage stage, Long slaLeft) {}

    /** wait: còn mục chờ duyệt; more: bị trả lại; ok: đã xác minh. */
    private String state(TutorProfile t, boolean pendingCertificate) {
        if (t.getProfileStatus() == Approval.PENDING || t.getIdentityStatus() == Approval.PENDING || pendingCertificate) return "wait";
        if (t.getProfileStatus() == Approval.REJECTED || t.getIdentityStatus() == Approval.REJECTED) return "more";
        return t.getProfileStatus() == Approval.APPROVED && t.isVerified() ? "ok" : "";
    }

    @GetMapping("/duyet")
    String review(@RequestParam(defaultValue = "all") String tab, @RequestParam(defaultValue = "") String q,
                  @RequestParam(defaultValue = "") String subject, @RequestParam(defaultValue = "0") int days,
                  @RequestParam(defaultValue = "0") long reviewer, @RequestParam(defaultValue = "false") boolean late, Model model) {
        List<Applicant> all = applicants();
        List<Applicant> open = all.stream().filter(a -> a.stage().isOpen()).toList();
        String key = switch (tab) { case "wait" -> "all"; case "ok" -> "PASSED"; case "more" -> "SUPPLEMENT"; default -> tab; };
        var needle = q.strip().toLowerCase();
        var since = days > 0 ? LocalDateTime.now().minusDays(days) : null;
        var list = all.stream().filter(a -> switch (key) {
                    case "all" -> a.stage().isOpen();
                    case "done" -> !a.stage().isOpen();
                    default -> a.stage().name().equals(key);
                })
                .filter(a -> needle.isEmpty() || a.t().getAccount().getFullName().toLowerCase().contains(needle)
                        || fmtCode(a.t().getId()).toLowerCase().contains(needle) || a.t().getAccount().getUsername().contains(needle))
                .filter(a -> subject.isBlank() || (a.t().getSubjects() != null && a.t().getSubjects().contains(subject)))
                .filter(a -> since == null || ReviewFlow.submitted(a.t()).isAfter(since))
                .filter(a -> !late || (a.slaLeft() != null && a.slaLeft() < 0))
                .filter(a -> reviewer == 0 || (reviewer == -1 ? a.t().getReviewer() == null
                        : a.t().getReviewer() != null && a.t().getReviewer().getId() == reviewer))
                .sorted(Comparator.comparing((Applicant a) -> a.slaLeft() == null ? Long.MAX_VALUE : a.slaLeft())
                        .thenComparing(a -> ReviewFlow.submitted(a.t())))
                .toList();
        var counts = new java.util.LinkedHashMap<String, Long>();
        counts.put("all", (long) open.size());
        for (var st : List.of(ReviewStage.SUBMITTED, ReviewStage.REVIEWING, ReviewStage.INVITED, ReviewStage.SUPPLEMENT))
            counts.put(st.name(), open.stream().filter(a -> a.stage() == st).count());
        counts.put("done", all.stream().filter(a -> !a.stage().isOpen()).count());
        model.addAttribute("list", list);
        model.addAttribute("counts", counts);
        model.addAttribute("tab", key);
        model.addAttribute("q", q); model.addAttribute("subject", subject); model.addAttribute("days", days); model.addAttribute("reviewer", reviewer); model.addAttribute("late", late);
        model.addAttribute("subjectsAll", core.names(CatalogType.SUBJECT));
        model.addAttribute("reviewers", reviewerAccounts());
        model.addAttribute("slaDays", core.number("REVIEW_SLA_DAYS", 3));
        model.addAttribute("overdue", overdueReviews(all));
        return "admin/review";
    }

    static String fmtCode(Long id) { return "HS-" + String.format("%04d", id == null ? 0 : id); }

    private List<Account> reviewerAccounts() {
        return accounts.findByRoleOrderByCreatedAtDesc(Role.ADMIN).stream()
                .filter(a -> a.getAdminRole() == AdminRole.SUPER || a.getAdminRole() == AdminRole.REVIEWER).toList();
    }

    @GetMapping("/duyet/gia-su/{id}")
    String reviewDetail(@PathVariable Long id, Model model, Principal principal) {
        TutorProfile t = tutors.findById(id).orElseThrow(Core::notFound);
        var certs = certificates.findByTutor(t);
        boolean pendingCert = certs.stream().anyMatch(c -> c.getStatus() == Approval.PENDING);
        var stage = ReviewFlow.stage(t, pendingCert);
        // người duyệt mở hồ sơ đã nộp thì hồ sơ chuyển sang "Đang xét" và gán cho chính người đó
        if (stage == ReviewStage.SUBMITTED) {
            t.setStage(ReviewStage.REVIEWING);
            if (t.getReviewer() == null) t.setReviewer(core.me(principal));
            stage = ReviewStage.REVIEWING;
        }
        var meetings = meetingSlots.findByTutorOrderByStartAtDesc(t);
        model.addAttribute("x", t);
        model.addAttribute("certs", certs);
        var layers = verification.layers(t);
        model.addAttribute("layers", layers);
        model.addAttribute("layerDone", verification.doneCount(layers));
        model.addAttribute("checks", verification.history(t));
        model.addAttribute("sources", techcamp.giasu.service.Verification.SOURCES);
        model.addAttribute("idReport", identityChecks.identityReport(t));
        var certReports = new java.util.LinkedHashMap<Long, java.util.List<techcamp.giasu.service.IdentityChecks.Check>>();
        var schoolMail = new java.util.LinkedHashMap<Long, String>();
        for (Certificate cert : certs) {
            certReports.put(cert.getId(), identityChecks.certificateReport(cert));
            if (cert.getSchoolEmail() != null && cert.getIssuer() != null && cert.getSerialNo() != null) schoolMail.put(cert.getId(), mailto(cert));
        }
        model.addAttribute("certReports", certReports);
        model.addAttribute("schoolMail", schoolMail);
        model.addAttribute("results", results.findByTutorOrderByCreatedAtDesc(t));
        model.addAttribute("state", state(t, pendingCert));
        model.addAttribute("stage", stage);
        model.addAttribute("code", fmtCode(t.getId()));
        model.addAttribute("meeting", meetings.isEmpty() ? null : meetings.getFirst());
        model.addAttribute("reviewers", reviewerAccounts());
        model.addAttribute("phone", t.getAccount().getUsername().replaceAll("(?<=^.{3}).(?=.{4})", "*"));
        model.addAttribute("heading", "Duyệt hồ sơ · " + t.getAccount().getFullName());
        model.addAttribute("back", "/admin/duyet");
        model.addAttribute("hideTabs", true);
        model.addAttribute("failReasons", FAIL_REASONS);
        core.audit(principal, "Xem hồ sơ thẩm định #" + id);
        return "admin/review-detail";
    }

    static final List<String> FAIL_REASONS = List.of("Chuyên môn chưa đạt", "Hồ sơ không hợp lệ", "Thái độ / giao tiếp", "Khác");

    @PostMapping("/duyet/gia-su/{id}/nguoi-duyet")
    String assignReviewer(@PathVariable Long id, @RequestParam long reviewerId, Principal principal, RedirectAttributes ra,
                          @RequestHeader(value = "Referer", required = false) String referer) {
        TutorProfile t = tutors.findById(id).orElseThrow(Core::notFound);
        Account who = reviewerId == 0 ? null : reviewerAccounts().stream().filter(a -> a.getId() == reviewerId).findFirst()
                .orElseThrow(() -> new BizException("Người duyệt không hợp lệ."));
        t.setReviewer(who);
        core.audit(principal, "Gán người duyệt hồ sơ #" + id + ": " + (who == null ? "bỏ gán" : who.getFullName()));
        if (who != null && who.getId() != core.me(principal).getId())
            core.notify(who, "Bạn được giao duyệt hồ sơ " + t.getAccount().getFullName() + ".", "/admin/duyet/gia-su/" + id);
        ra.addFlashAttribute("ok", "Đã cập nhật người duyệt.");
        return "redirect:" + (referer != null && referer.contains("/admin/duyet") ? referer.substring(referer.indexOf("/admin/duyet")) : "/admin/duyet");
    }

    @PostMapping("/duyet/gia-su/{id}/cccd")
    String idCheck(@PathVariable Long id, @RequestParam boolean match, Principal principal) {
        TutorProfile t = tutors.findById(id).orElseThrow(Core::notFound);
        Core.require(t.getIdFront() != null, "Gia sư chưa gửi CCCD.");
        t.setIdMatch(match);
        core.audit(principal, "Đối chiếu CCCD hồ sơ #" + id + ": " + (match ? "khớp" : "không khớp"));
        return "redirect:/admin/duyet/gia-su/" + id;
    }

    /** Màn "Yêu cầu bổ sung": chọn mục thiếu hoặc sai kèm ghi chú cho từng mục. */
    @GetMapping("/duyet/gia-su/{id}/bo-sung")
    String supplementForm(@PathVariable Long id, Model model) {
        TutorProfile t = tutors.findById(id).orElseThrow(Core::notFound);
        var items = new java.util.ArrayList<String[]>();
        items.add(new String[]{"CCCD mặt trước", t.getIdFront() == null ? "Chưa gửi" : "Ảnh đã gửi"});
        items.add(new String[]{"CCCD mặt sau", t.getIdBack() == null ? "Chưa gửi" : "Ảnh đã gửi"});
        items.add(new String[]{"Ảnh chân dung", t.getPortrait() == null ? "Chưa gửi" : "Ảnh đã gửi"});
        items.add(new String[]{"Ảnh cầm CCCD kèm mã", t.getIdSelfie() == null ? "Chưa gửi" : "Ảnh đã gửi"});
        certificates.findByTutor(t).forEach(c -> items.add(new String[]{c.getTitle(), c.getStatus().getLabel()}));
        items.add(new String[]{"Thành tích", t.getAchievements() == null || t.getAchievements().isBlank() ? "Chưa khai" : "Đã khai"});
        items.add(new String[]{"Cam kết Thông tư", t.getCommittedAt() == null ? "Chưa xác nhận" : "Đã xác nhận"});
        model.addAttribute("x", t);
        model.addAttribute("items", items);
        model.addAttribute("heading", "Yêu cầu bổ sung");
        model.addAttribute("back", "/admin/duyet/gia-su/" + id);
        model.addAttribute("hideTabs", true);
        return "admin/supplement";
    }

    /** Màn "Kết luận hồ sơ". */
    @GetMapping("/duyet/gia-su/{id}/ket-luan")
    String conclusionForm(@PathVariable Long id, Model model) {
        TutorProfile t = tutors.findById(id).orElseThrow(Core::notFound);
        var meetings = meetingSlots.findByTutorOrderByStartAtDesc(t);
        model.addAttribute("x", t);
        model.addAttribute("meeting", meetings.isEmpty() ? null : meetings.getFirst());
        model.addAttribute("failReasons", FAIL_REASONS);
        model.addAttribute("resubmitDays", core.number("RESUBMIT_DAYS", 30));
        model.addAttribute("heading", "Kết luận hồ sơ");
        model.addAttribute("back", "/admin/duyet/gia-su/" + id);
        model.addAttribute("hideTabs", true);
        return "admin/conclusion";
    }

    @PostMapping("/duyet/gia-su/{id}/ket-luan")
    String conclude(@PathVariable Long id, @RequestParam String result, @RequestParam(defaultValue = "") String reason,
                    @RequestParam(defaultValue = "") String note, Principal principal, RedirectAttributes ra) {
        TutorProfile t = tutors.findById(id).orElseThrow(Core::notFound);
        if ("pass".equals(result)) {
            approve(t, principal);
            ra.addFlashAttribute("ok", "Đã chốt: Đạt. Hồ sơ được công khai và gắn tích xanh.");
        } else {
            Core.require(FAIL_REASONS.contains(reason), "Hãy chọn lý do không đạt.");
            int wait = core.number("RESUBMIT_DAYS", 30);
            t.setStage(ReviewStage.FAILED); t.setProfileStatus(Approval.REJECTED);
            t.setReviewedAt(LocalDateTime.now());
            if (t.getIdentityStatus() == Approval.PENDING) t.setIdentityStatus(Approval.REJECTED);
            t.setFailReason(reason); t.setFailNote(Core.text(note, 500)); t.setResubmitAfter(LocalDate.now().plusDays(wait));
            t.setRejectReason(reason + (note.isBlank() ? "" : ": " + Core.text(note, 200)));
            core.notify(t.getAccount(), "Hồ sơ chưa đạt (" + reason + "). " + (note.isBlank() ? "" : Core.text(note, 300) + " ")
                    + "Bạn có thể nộp lại sau " + wait + " ngày.", "/gs/ho-so");
            core.audit(principal, "Chốt không đạt hồ sơ gia sư #" + t.getAccount().getId() + ": " + reason);
            ra.addFlashAttribute("ok", "Đã chốt: Không đạt. Gia sư được thông báo và có thể nộp lại sau " + wait + " ngày.");
        }
        return "redirect:/admin/duyet";
    }

    /** Điều kiện duyệt: đã đối chiếu CCCD, đã gặp hoặc chấm phỏng vấn, đã cam kết và ký hợp đồng. */
    private void approve(TutorProfile t, Principal principal) {
        Core.require(t.getProfileStatus() == Approval.PENDING || t.getIdentityStatus() == Approval.PENDING, "Không có mục nào chờ duyệt.");
        Core.require(!Boolean.FALSE.equals(t.getIdMatch()), "CCCD đang đánh dấu không khớp: hãy yêu cầu bổ sung hoặc chọn Không đạt.");
        if (t.getIdentityStatus() == Approval.PENDING) {
            var blockers = identityChecks.identityBlockers(t);
            Core.require(blockers.isEmpty(), "Chưa thể duyệt danh tính: " + String.join("; ", blockers));
        }
        requireComplete(t, t.getIdentityStatus() == Approval.PENDING || t.isVerified(), attended(t));
        if (t.getProfileStatus() == Approval.PENDING) requireTeaching(t);
        if (t.getProfileStatus() == Approval.PENDING) t.setProfileStatus(Approval.APPROVED);
        if (t.getIdentityStatus() == Approval.PENDING) t.setIdentityStatus(Approval.APPROVED);
        t.setStage(ReviewStage.PASSED); t.setRejectReason(null); t.setSupplement(null); t.setFailReason(null); t.setFailNote(null);
        t.setReviewedAt(LocalDateTime.now());
        core.notify(t.getAccount(), t.isVerified() ? "Hồ sơ đã được duyệt và gắn tích xanh." : "Hồ sơ đã được duyệt.", "/gs/ho-so");
        core.audit(principal, "Phê duyệt gia sư #" + t.getAccount().getId());
    }

    private boolean attended(TutorProfile t) {
        return meetingSlots.findByTutorOrderByStartAtDesc(t).stream().anyMatch(m -> m.getStatus() == SlotStatus.ATTENDED);
    }

    /** Duyệt một lần mọi mục đang chờ (hồ sơ giảng dạy và danh tính). Bằng cấp duyệt riêng từng tấm. */
    /** Gia sư chỉ được nhận lớp khi đã đối chiếu CCCD và phỏng vấn. */
    private static void requireTeaching(TutorProfile t) {
        Core.require(t.getCommittedAt() != null, "Chưa thể duyệt: gia sư chưa xác nhận cam kết dạy thêm.");
        Core.require(t.getContractSignedAt() != null, "Chưa thể duyệt: hãy ghi nhận ngày ký hợp đồng tại văn phòng.");
    }

    private static void requireComplete(TutorProfile t, boolean identityOk, boolean met) {
        Core.require(identityOk, "Chưa thể duyệt: gia sư chưa gửi CCCD hoặc CCCD chưa đạt.");
        Core.require(t.getInterviewScore() != null || met, "Chưa thể duyệt: hãy ghi nhận buổi mời gặp hoặc nhập điểm phỏng vấn trước.");
    }

    @PostMapping("/duyet/gia-su/{id}/phe-duyet")
    String approveAll(@PathVariable Long id, Principal principal, RedirectAttributes ra) {
        approve(tutors.findById(id).orElseThrow(Core::notFound), principal);
        ra.addFlashAttribute("ok", "Đã phê duyệt.");
        return "redirect:/admin/duyet/gia-su/" + id;
    }

    @PostMapping("/duyet/gia-su/{id}/bo-sung")
    String askMore(@PathVariable Long id, @RequestParam(defaultValue = "") String reason, @RequestParam(required = false) List<String> items,
                   @RequestParam java.util.Map<String, String> form, Principal principal, RedirectAttributes ra) {
        TutorProfile t = tutors.findById(id).orElseThrow(Core::notFound);
        var lines = new java.util.ArrayList<String>();
        if (items != null) for (String it : items) {
            String note = form.getOrDefault("note_" + it, "").strip();
            lines.add(it + (note.isEmpty() ? "" : ": " + note));
        }
        if (!reason.isBlank()) lines.add(reason.strip());
        Core.require(!lines.isEmpty(), "Hãy chọn ít nhất một mục cần bổ sung hoặc ghi rõ cần bổ sung gì.");
        Core.require(t.getProfileStatus() == Approval.PENDING || t.getIdentityStatus() == Approval.PENDING, "Không có mục nào chờ duyệt.");
        String all = Core.text(String.join("\n", lines), 1400);
        if (t.getProfileStatus() == Approval.PENDING) t.setProfileStatus(Approval.REJECTED);
        if (t.getIdentityStatus() == Approval.PENDING) t.setIdentityStatus(Approval.REJECTED);
        t.setStage(ReviewStage.SUPPLEMENT);
        t.setSupplement(all);
        t.setRejectReason(Core.text(all.replace("\n", "; "), 250));
        core.notify(t.getAccount(), "Hồ sơ cần bổ sung: " + all.replace("\n", "; "), "/gs/ho-so");
        core.audit(principal, "Yêu cầu bổ sung hồ sơ gia sư #" + t.getAccount().getId() + ": " + all.replace("\n", "; "));
        ra.addFlashAttribute("ok", "Đã gửi yêu cầu bổ sung. Gia sư được thông báo và hồ sơ chuyển sang \"Cần bổ sung\".");
        return "redirect:/admin/duyet";
    }

    @PostMapping("/duyet/gia-su/{id}/phong-van")
    String interview(@PathVariable Long id, @RequestParam double score, Principal principal) {
        Core.require(score >= 0 && score <= 10, "Điểm từ 0 đến 10.");
        tutors.findById(id).orElseThrow(Core::notFound).setInterviewScore(score);
        core.audit(principal, "Chấm phỏng vấn hồ sơ #" + id + ": " + score);
        return "redirect:/admin/duyet/gia-su/" + id;
    }

    /** Bỏ trống ngày để hủy một lần ghi nhận nhầm. */
    @PostMapping("/duyet/gia-su/{id}/hop-dong")
    String contract(@PathVariable Long id, @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                    Principal principal) {
        Core.require(date == null || !date.isAfter(LocalDate.now()), "Ngày ký không được ở tương lai.");
        tutors.findById(id).orElseThrow(Core::notFound).setContractSignedAt(date);
        core.audit(principal, date == null ? "Hủy ghi nhận hợp đồng hồ sơ #" + id : "Ghi nhận hợp đồng hồ sơ #" + id + " ký ngày " + date);
        return "redirect:/admin/duyet/gia-su/" + id;
    }

    @PostMapping("/duyet/gia-su/{id}")
    String decide(@PathVariable Long id, @RequestParam String kind, @RequestParam boolean approve,
                  @RequestParam(defaultValue = "") String reason, Principal principal) {
        TutorProfile t = tutors.findById(id).orElseThrow(Core::notFound);
        Core.require(approve || !reason.isBlank(), "Từ chối phải ghi lý do.");
        Approval result = approve ? Approval.APPROVED : Approval.REJECTED;
        boolean identity = "identity".equals(kind);
        Core.require((identity ? t.getIdentityStatus() : t.getProfileStatus()) == Approval.PENDING, "Mục này không còn chờ duyệt.");
        if (approve && !identity) { requireComplete(t, t.isVerified(), attended(t)); requireTeaching(t); }
        if (identity) t.setIdentityStatus(result); else t.setProfileStatus(result);
        t.setRejectReason(approve ? null : Core.text(reason, 250));
        if (!identity) { if (approve) t.setStage(ReviewStage.PASSED); else { t.setStage(ReviewStage.SUPPLEMENT); t.setSupplement(Core.text(reason, 250)); } }
        String what = identity ? "Xác minh danh tính" : "Hồ sơ giảng dạy";
        core.notify(t.getAccount(), what + (approve ? " đã được duyệt." : " bị từ chối: " + reason), "/gs/ho-so");
        core.audit(principal, what + " gia sư #" + t.getAccount().getId() + ": " + result.getLabel() + " " + reason);
        return "redirect:/admin/duyet/gia-su/" + id;
    }

    private String mailto(Certificate c) {
        java.util.function.Function<String, String> enc = s -> java.net.URLEncoder.encode(s, java.nio.charset.StandardCharsets.UTF_8).replace("+", "%20");
        return "mailto:" + c.getSchoolEmail() + "?subject=" + enc.apply("Đề nghị xác nhận văn bằng - số hiệu " + c.getSerialNo()) + "&body=" + enc.apply(identityChecks.emailBody(c));
    }

    /** Ghi nhận đã gửi email xác nhận cho trường. Email do admin lấy từ trang chính thức của trường. */
    @PostMapping("/duyet/bang-cap/{id}/gui-truong")
    String askSchool(@PathVariable Long id, @RequestParam String email, Principal principal, RedirectAttributes ra) {
        Certificate c = certificates.findById(id).orElseThrow(Core::notFound);
        Core.require(email.strip().matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+"), "Nhập địa chỉ email của phòng đào tạo.");
        Core.require(c.getIssuer() != null && c.getSerialNo() != null && c.getGradYear() != null && c.getHolderName() != null, "Bằng chưa khai đủ nơi cấp, số hiệu, năm tốt nghiệp, họ tên.");
        c.setSchoolEmail(Core.text(email, 150)); c.setSchoolStatus(SchoolConfirm.REQUESTED); c.setSchoolRequestedAt(LocalDateTime.now());
        core.audit(principal, "Gửi trường xác nhận bằng #" + id + " của hồ sơ #" + c.getTutor().getId());
        ra.addFlashAttribute("ok", "Đã ghi nhận. Bấm \"Mở email soạn sẵn\" để gửi cho trường, rồi ghi kết quả khi trường trả lời.");
        return "redirect:/admin/duyet/gia-su/" + c.getTutor().getId();
    }

    @PostMapping("/duyet/bang-cap/{id}/truong-tra-loi")
    String schoolAnswer(@PathVariable Long id, @RequestParam boolean confirmed, @RequestParam(defaultValue = "") String note,
                        @RequestParam(required = false) org.springframework.web.multipart.MultipartFile evidence, Principal principal, RedirectAttributes ra) {
        Certificate c = certificates.findById(id).orElseThrow(Core::notFound);
        Core.require(c.getSchoolStatus() == SchoolConfirm.REQUESTED, "Bằng này chưa gửi trường hoặc đã có kết quả.");
        Core.require(confirmed || !note.isBlank(), "Trường không xác nhận thì phải ghi nội dung trả lời.");
        String file = evidence != null && !evidence.isEmpty() ? core.saveImage(evidence, true) : null;
        c.setSchoolStatus(confirmed ? SchoolConfirm.CONFIRMED : SchoolConfirm.DENIED); c.setSchoolAnsweredAt(LocalDateTime.now());
        verification.record(c.getTutor(), c, VerifyLayer.DEGREE, confirmed ? CheckResult.PASSED : CheckResult.FAILED,
                "Cơ sở đào tạo cấp bằng", note, file, core.me(principal));
        String msg;
        if (confirmed && identityChecks.certificateBlockers(c).isEmpty()) {
            c.setStatus(Approval.APPROVED); c.setNote(null);
            core.notify(c.getTutor().getAccount(), "Bằng cấp \"" + c.getTitle() + "\" đã được trường xác nhận và duyệt.", "/gs/ho-so/xac-minh");
            msg = "Trường xác nhận đúng, bằng đã được duyệt.";
        } else if (confirmed) {
            msg = "Trường xác nhận đúng nhưng còn điểm cần xử lý: " + String.join("; ", identityChecks.certificateBlockers(c));
        } else {
            c.setStatus(Approval.REJECTED); c.setNote(Core.text("Trường không xác nhận: " + note, 250));
            core.notify(c.getTutor().getAccount(), "Bằng cấp \"" + c.getTitle() + "\" bị từ chối vì trường không xác nhận.", "/gs/ho-so/xac-minh");
            msg = "Đã ghi nhận trường không xác nhận, bằng bị từ chối.";
        }
        core.audit(principal, "Trường trả lời bằng #" + id + ": " + (confirmed ? "xác nhận" : "không xác nhận"));
        ra.addFlashAttribute("ok", msg);
        return "redirect:/admin/duyet/gia-su/" + c.getTutor().getId();
    }

    @PostMapping("/duyet/bang-cap/{id}")
    String decideCert(@PathVariable Long id, @RequestParam boolean approve, @RequestParam(defaultValue = "") String reason,
                      @RequestParam(defaultValue = "") String source, @RequestParam(required = false) org.springframework.web.multipart.MultipartFile evidence,
                      Principal principal) {
        Certificate c = certificates.findById(id).orElseThrow(Core::notFound);
        Core.require(approve || !reason.isBlank(), "Từ chối phải ghi lý do.");
        if (approve) { var blockers = identityChecks.certificateBlockers(c); Core.require(blockers.isEmpty(), "Chưa thể duyệt bằng: " + String.join("; ", blockers)); }
        // duyệt hay từ chối bằng cấp đều phải ghi đã đối soát ở đâu, để truy vết được
        String file = evidence != null && !evidence.isEmpty() ? core.saveImage(evidence, true) : null;
        verification.record(c.getTutor(), c, VerifyLayer.DEGREE, approve ? CheckResult.PASSED : CheckResult.FAILED,
                source, approve ? "" : reason, file, core.me(principal));
        c.setStatus(approve ? Approval.APPROVED : Approval.REJECTED);
        c.setNote(approve ? null : Core.text(reason, 250));
        core.notify(c.getTutor().getAccount(), "Bằng cấp \"" + c.getTitle() + "\" " + (approve ? "đã được duyệt." : "bị từ chối: " + reason), "/gs/ho-so");
        core.audit(principal, "Duyệt bằng cấp #" + id + ": " + c.getStatus().getLabel());
        return "redirect:/admin/duyet/gia-su/" + c.getTutor().getId();
    }

    /** Bộ phận chuyên môn kiểm chứng năng lực (ngoài bài trắc nghiệm) và ghi lại kết quả. */
    @PostMapping("/duyet/gia-su/{id}/chuyen-mon")
    String expertiseCheck(@PathVariable Long id, @RequestParam CheckResult result, @RequestParam String source,
                          @RequestParam(defaultValue = "") String note, @RequestParam(required = false) org.springframework.web.multipart.MultipartFile evidence,
                          Principal principal, RedirectAttributes ra) {
        TutorProfile t = tutors.findById(id).orElseThrow(Core::notFound);
        String file = evidence != null && !evidence.isEmpty() ? core.saveImage(evidence, true) : null;
        verification.record(t, null, VerifyLayer.EXPERTISE, result, source, note, file, core.me(principal));
        core.audit(principal, "Kiểm chứng chuyên môn gia sư #" + t.getAccount().getId() + ": " + result.getLabel());
        ra.addFlashAttribute("ok", "Đã ghi phiếu kiểm chứng chuyên môn.");
        return "redirect:/admin/duyet/gia-su/" + id;
    }

    // ----- Yêu cầu xóa dữ liệu (Luật 91/2025/QH15, xử lý trong 72 giờ) -----

    public record Erasure(ErasureRequest r, String kind, long hoursLeft, long students, long activeClasses) {}

    @GetMapping("/yeu-cau-xoa")
    String erasureList(@RequestParam(defaultValue = "wait") String tab, Model model) {
        var list = erasures.findAllByOrderByCreatedAtDesc().stream()
                .filter(e -> "wait".equals(tab) == (e.getStatus() == ErasureStatus.PENDING))
                .map(e -> {
                    var a = e.getAccount();
                    long hours = java.time.Duration.between(LocalDateTime.now(), e.getCreatedAt().plusHours(72)).toHours();
                    long students = a.getRole() == Role.PARENT ? learnerService.list(a).size() : 0;
                    long active = activeLessons(a);
                    return new Erasure(e, a.getRole().getLabel(), hours, students, active);
                }).toList();
        model.addAttribute("list", list);
        model.addAttribute("tab", tab);
        model.addAttribute("waiting", erasures.findAllByOrderByCreatedAtDesc().stream().filter(e -> e.getStatus() == ErasureStatus.PENDING).count());
        return "admin/erasure";
    }

    private long activeLessons(Account a) {
        return lessons.findAll().stream().filter(l -> (l.getStatus() == LessonStatus.UPCOMING || l.getStatus() == LessonStatus.ONGOING || l.getStatus() == LessonStatus.REQUESTED)
                && (l.getParent() != null && l.getParent().getId().equals(a.getId())
                || l.getTutor().getAccount().getId().equals(a.getId()))).count();
    }

    @PostMapping("/yeu-cau-xoa/{id}/thuc-hien")
    String eraseNow(@PathVariable Long id, Principal principal, RedirectAttributes ra) {
        ErasureRequest e = erasures.findById(id).orElseThrow(Core::notFound);
        Core.require(e.getStatus() == ErasureStatus.PENDING, "Yêu cầu này đã được xử lý.");
        Core.require(e.isVerified(), "Yêu cầu chưa được xác thực chủ tài khoản.");
        Core.require(activeLessons(e.getAccount()) == 0, "Tài khoản còn lớp đang dạy hoặc sắp học, hãy xử lý lớp trước khi xóa.");
        eraseAccount(e.getAccount());
        e.setStatus(ErasureStatus.DONE); e.setHandler(core.me(principal)); e.setHandledAt(LocalDateTime.now());
        core.audit(principal, "Xóa dữ liệu cá nhân tài khoản #" + e.getAccount().getId() + " theo yêu cầu #" + id);
        ra.addFlashAttribute("ok", "Đã xóa dữ liệu cá nhân theo yêu cầu.");
        return "redirect:/admin/yeu-cau-xoa";
    }

    @PostMapping("/yeu-cau-xoa/{id}/tu-choi")
    String eraseReject(@PathVariable Long id, @RequestParam(defaultValue = "") String reason, Principal principal, RedirectAttributes ra) {
        ErasureRequest e = erasures.findById(id).orElseThrow(Core::notFound);
        Core.require(e.getStatus() == ErasureStatus.PENDING, "Yêu cầu này đã được xử lý.");
        Core.require(!reason.isBlank(), "Từ chối phải ghi lý do.");
        e.setStatus(ErasureStatus.REJECTED); e.setHandler(core.me(principal)); e.setHandledAt(LocalDateTime.now()); e.setNote(Core.text(reason, 300));
        core.notify(e.getAccount(), "Yêu cầu xóa dữ liệu chưa được thực hiện: " + reason, "/tai-khoan");
        core.audit(principal, "Từ chối yêu cầu xóa dữ liệu #" + id + ": " + reason);
        ra.addFlashAttribute("ok", "Đã từ chối yêu cầu.");
        return "redirect:/admin/yeu-cau-xoa";
    }

    // ----- Yêu cầu & ghép -----

    @GetMapping("/yeu-cau")
    String requestList(@RequestParam(required = false) RequestStatus status, @RequestParam(defaultValue = "") String q, Model model) {
        String key = q.strip().toLowerCase();
        model.addAttribute("q", q);
        model.addAttribute("requests", requests.findAll().stream()
                .filter(r -> status == null || r.getStatus() == status)
                .filter(r -> key.isEmpty() || (r.getId() + " " + r.getParent().getFullName() + " " + r.getSubject() + " " + r.getGrade() + " " + r.getArea()).toLowerCase().contains(key))
                .sorted(Comparator.comparing(TutorRequest::getCreatedAt).reversed()).toList());
        model.addAttribute("status", status);
        model.addAttribute("statuses", RequestStatus.values());
        model.addAttribute("instantLimit", LocalDateTime.now().minusMinutes(core.number("INSTANT_WAIT_MINUTES", 30)));
        model.addAttribute("routeLimit", LocalDateTime.now().minusDays(2));
        var iLim = LocalDateTime.now().minusMinutes(core.number("INSTANT_WAIT_MINUTES", 30));
        var rLim = LocalDateTime.now().minusDays(2);
        var open = requests.findAll().stream().filter(r -> r.getStatus() == RequestStatus.OPEN).toList();
        model.addAttribute("waiting", open.size());
        model.addAttribute("overdue", open.stream().filter(r -> r.getCreatedAt().isBefore(r.getType().name().equals("INSTANT") ? iLim : rLim)).count());
        return "admin/requests";
    }

    @GetMapping("/yeu-cau/{id}")
    String requestDetail(@PathVariable Long id, @RequestParam(defaultValue = "0") int within, Model model) {
        TutorRequest r = requests.findById(id).orElseThrow(Core::notFound);
        model.addAttribute("r", r);
        model.addAttribute("invites", invitations.findByRequest(r));
        model.addAttribute("suggested", candidates(r).stream()
                .filter(c -> within <= 0 || (c.meters() != null && c.meters() <= within)).limit(20).toList());
        model.addAttribute("within", within);
        model.addAttribute("dots", radarDots(r, candidates(r), within <= 0 ? 1000 : within));
        model.addAttribute("waitMinutes", java.time.Duration.between(r.getCreatedAt(), LocalDateTime.now()).toMinutes());
        model.addAttribute("located", !r.isOnline() && r.getLat() != null && r.getLng() != null);
        return "admin/request";
    }

    @PostMapping("/yeu-cau/{id}/moi")
    String manualInvite(@PathVariable Long id, @RequestParam Long tutorId, Principal principal, RedirectAttributes ra) {
        TutorRequest r = requests.findById(id).orElseThrow(Core::notFound);
        TutorProfile t = tutors.findById(tutorId).orElseThrow(Core::notFound);
        Core.require(candidates(r).stream().anyMatch(c -> c.tutor().getId().equals(tutorId)), "Gia sư không phù hợp hoặc đang tạm nghỉ.");
        matching.invite(r, t, false);
        core.audit(principal, "Mời thủ công gia sư hồ sơ #" + tutorId + " cho yêu cầu #" + id);
        ra.addFlashAttribute("ok", "Đã gửi lời mời cho gia sư.");
        return "redirect:/admin/yeu-cau/" + id;
    }

    // ----- Buổi học -----

    @GetMapping("/buoi-hoc")
    String lessonList(@RequestParam(required = false) LessonStatus status,
                      @RequestParam(defaultValue = "false") boolean late, @RequestParam(defaultValue = "") String q, Model model) {
        String key = q.strip().toLowerCase();
        model.addAttribute("q", q);
        model.addAttribute("reportHours", core.number("REPORT_DEADLINE_HOURS", 24));
        var limit = LocalDateTime.now().minusHours(core.number("REPORT_DEADLINE_HOURS", 24));
        model.addAttribute("lessons", lessons.findAllByOrderByStartAtDesc().stream()
                .filter(l -> status == null || l.getStatus() == status)
                .filter(l -> key.isEmpty() || ("B-" + l.getId() + " " + l.getSubject() + " " + l.getStudentName() + " " + l.getTutor().getAccount().getFullName()
                        + " " + (l.getParent() == null ? "" : l.getParent().getFullName())).toLowerCase().contains(key))
                .filter(l -> !late || (l.getStatus() == LessonStatus.DONE && l.getReportedAt() == null
                        && l.getCheckOutAt() != null && l.getCheckOutAt().isBefore(limit))).toList());
        model.addAttribute("status", status);
        model.addAttribute("late", late);
        model.addAttribute("statuses", LessonStatus.values());
        var all = lessons.findAllByOrderByStartAtDesc();
        java.util.Map<String, Long> counts = new java.util.LinkedHashMap<>();
        for (LessonStatus s : new LessonStatus[]{LessonStatus.UPCOMING, LessonStatus.ONGOING, LessonStatus.DONE, LessonStatus.CANCELLED})
            counts.put(s.name(), all.stream().filter(l -> l.getStatus() == s).count());
        model.addAttribute("counts", counts);
        model.addAttribute("lateCount", all.stream().filter(l -> isLate(l, limit)).count());
        return "admin/lessons";
    }

    @GetMapping("/buoi-hoc/{id}")
    String lesson(@PathVariable Long id, Model model) {
        model.addAttribute("l", lessons.findById(id).orElseThrow(Core::notFound));
        model.addAttribute("statuses", LessonStatus.values());
        model.addAttribute("reportHours", core.number("REPORT_DEADLINE_HOURS", 24));
        return "admin/lesson";
    }

    @PostMapping("/buoi-hoc/{id}/trang-thai")
    String adjust(@PathVariable Long id, @RequestParam LessonStatus status, @RequestParam String reason, Principal principal) {
        Lesson l = lessons.findById(id).orElseThrow(Core::notFound);
        Core.require(!reason.isBlank(), "Bắt buộc ghi lý do.");
        core.audit(principal, "Đổi buổi học #" + id + " từ " + l.getStatus().getLabel() + " sang " + status.getLabel() + ": " + reason);
        l.setStatus(status);
        if (status == LessonStatus.DONE && l.getCheckOutAt() == null) l.setCheckOutAt(LocalDateTime.now());
        l.setAdminNote(Core.text("Quản trị điều chỉnh: " + reason, 250));
        core.notify(l.getTutor().getAccount(), "Buổi học đã được điều chỉnh: " + status.getLabel(), "/buoi-hoc/" + id);
        if (l.getParent() != null) core.notify(l.getParent(), "Buổi học đã được điều chỉnh: " + status.getLabel(), "/buoi-hoc/" + id);
        return "redirect:/admin/buoi-hoc/" + id;
    }

    private static boolean isLate(Lesson l, LocalDateTime limit) {
        return l.getStatus() == LessonStatus.DONE && l.getReportedAt() == null && l.getCheckOutAt() != null && l.getCheckOutAt().isBefore(limit);
    }

    @PostMapping("/buoi-hoc/nhac-tat-ca")
    String remindAll(Principal principal, RedirectAttributes ra) {
        var limit = LocalDateTime.now().minusHours(core.number("REPORT_DEADLINE_HOURS", 24));
        var late = lessons.findAllByOrderByStartAtDesc().stream().filter(l -> isLate(l, limit)).toList();
        for (Lesson l : late)
            core.notify(l.getTutor().getAccount(), "Bạn chưa nộp báo cáo buổi học ngày " + l.getStartAt().toLocalDate(), "/buoi-hoc/" + l.getId());
        core.audit(principal, "Nhắc nộp báo cáo " + late.size() + " buổi quá hạn");
        ra.addFlashAttribute("ok", "Đã nhắc " + late.size() + " gia sư nộp báo cáo.");
        return "redirect:/admin/buoi-hoc";
    }

    @PostMapping("/buoi-hoc/{id}/nhac")
    String remind(@PathVariable Long id, Principal principal, RedirectAttributes ra) {
        Lesson l = lessons.findById(id).orElseThrow(Core::notFound);
        core.notify(l.getTutor().getAccount(), "Bạn chưa nộp báo cáo buổi học ngày " + l.getStartAt().toLocalDate(), "/buoi-hoc/" + id);
        core.audit(principal, "Nhắc nộp báo cáo buổi #" + id);
        ra.addFlashAttribute("ok", "Đã gửi nhắc.");
        return "redirect:/admin/buoi-hoc?late=true";
    }

    // ----- Quản lý lớp học -----

    public record OpenClass(TutorRequest r, String school, boolean urgent, long within500, long within1000) {}

    public record LiveClass(Lesson l, long number, Double meters, boolean valid) {}

    @GetMapping("/lop")
    String classes(@RequestParam(defaultValue = "match") String tab, Model model) {
        var instantLimit = LocalDateTime.now().minusMinutes(core.number("INSTANT_WAIT_MINUTES", 30));
        var routeLimit = LocalDateTime.now().minusDays(2);
        double radius = core.number("CHECKIN_RADIUS_M", 100);
        List<TutorRequest> open = requests.findByStatusOrderByCreatedAtDesc(RequestStatus.OPEN);
        List<Lesson> all = lessons.findAllByOrderByStartAtDesc();
        model.addAttribute("open", open.stream().map(r -> new OpenClass(r,
                        parents.findByAccount(r.getParent()).map(ParentProfile::getSchool).orElse(null),
                        r.getType() == RequestType.INSTANT || r.getCreatedAt().isBefore(r.getType() == RequestType.INSTANT ? instantLimit : routeLimit),
                        count(candidates(r), 500), count(candidates(r), 1000)))
                .sorted(Comparator.comparing((OpenClass c) -> !c.urgent())).toList());
        LessonStatus wanted = "done".equals(tab) ? LessonStatus.DONE : "next".equals(tab) ? LessonStatus.UPCOMING : LessonStatus.ONGOING;
        model.addAttribute("live", "match".equals(tab) ? List.of() : all.stream().filter(l -> l.getStatus() == wanted).map(l -> {
            Double km = Matching.km(l.getLat(), l.getLng(), l.getCheckInLat(), l.getCheckInLng());
            long number = all.stream().filter(x -> x.getStatus() != LessonStatus.CANCELLED && x.getTutor().getId().equals(l.getTutor().getId())
                    && Objects.equals(x.getStudentName(), l.getStudentName()) && !x.getStartAt().isAfter(l.getStartAt())).count();
            return new LiveClass(l, number, km == null ? null : (double) Math.round(km * 1000), km != null && km * 1000 <= radius);
        }).toList());
        model.addAttribute("openCount", open.size());
        model.addAttribute("ongoingCount", all.stream().filter(l -> l.getStatus() == LessonStatus.ONGOING).count());
        model.addAttribute("tab", tab);
        return "admin/classes";
    }

    public record Candidate(TutorProfile tutor, Long meters) {}

    /** Gia sư trên radar: x,y là % trong khung (tâm 50,50), pct là độ phù hợp. */
    public record Dot(Candidate c, double x, double y, int pct) {}

    private List<Dot> radarDots(TutorRequest r, List<Candidate> list, int radius) {
        List<Dot> out = new java.util.ArrayList<>();
        if (r.isOnline() || r.getLat() == null || r.getLng() == null) return out;
        for (Candidate c : list) {
            if (c.meters() == null || c.meters() > radius || c.tutor().getLat() == null) continue;
            double dy = c.tutor().getLat() - r.getLat();
            double dx = (c.tutor().getLng() - r.getLng()) * Math.cos(Math.toRadians(r.getLat()));
            double len = Math.hypot(dx, dy);
            double d = Math.min(1.0, c.meters() / (double) radius) * 40;
            double ux = len == 0 ? 0 : dx / len, uy = len == 0 ? 0 : dy / len;
            int pct = (int) Math.max(40, Math.round(98 - 58.0 * c.meters() / radius));
            out.add(new Dot(c, 50 + ux * d, 50 - uy * d, pct));
            if (out.size() >= 12) break;
        }
        return out;
    }

    /** Gia sư đã xác minh dạy đúng môn, gần điểm học nhất xếp trước. */
    private List<Candidate> candidates(TutorRequest r) {
        return tutors.findAll().stream()
                .filter(t -> t.isListed() && t.isVerified() && t.isAvailable() && Matching.contains(t.getSubjects(), r.getSubject()))
                .filter(t -> Matching.contains(t.getGrades(), r.getGrade()) && Matching.fitsTime(t, r.getSlots()))
                .filter(t -> r.getTutorRank() == null || t.getTutorRank() == r.getTutorRank())
                .filter(t -> Matching.contains(t.getPrograms(), r.getProgram()))
                .filter(t -> !r.isTrial() || t.isTrialAccepted())
                .map(t -> {
                    Double km = r.isOnline() ? null : Matching.km(t.getLat(), t.getLng(), r.getLat(), r.getLng());
                    return new Candidate(t, km == null ? null : Math.round(km * 1000));
                })
                .sorted(Comparator.comparing((Candidate c) -> c.meters(), Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
    }

    private static long count(List<Candidate> list, int meters) {
        return list.stream().filter(c -> c.meters() != null && c.meters() <= meters).count();
    }

    // ----- Khiếu nại, vi phạm, hỗ trợ -----

    public record Case(Ticket x, Account tutor) {}

    /** Kết luận phiếu thì gỡ đình chỉ gắn với phiếu đó. */
    private void releaseSuspension(Ticket x, String why, Principal principal) {
        Account a = tutorOf(x);
        suspensions.releaseForTicket(x, a == null ? null : tutors.findByAccount(a).orElse(null), why, principal);
    }

    private Account tutorOf(Ticket x) {
        if (x.getLesson() != null) return x.getLesson().getTutor().getAccount();
        if (x.getTarget() != null && x.getTarget().getRole() == Role.TUTOR) return x.getTarget();
        return x.getAuthor().getRole() == Role.TUTOR ? x.getAuthor() : null;
    }

    @GetMapping("/phieu")
    String ticketList(@RequestParam(defaultValue = "wait") String tab, @RequestParam(required = false) TicketType type,
                      @RequestParam(defaultValue = "") String q, Principal principal, Model model) {
        var all = tickets.findAllByOrderByCreatedAtDesc();
        var week = LocalDateTime.now().minusDays(7);
        model.addAttribute("type", type); model.addAttribute("q", q); model.addAttribute("types", TicketType.values());
        model.addAttribute("cases", all.stream().filter(x -> type == null || x.getType() == type)
                .filter(x -> q.isBlank() || (x.getSubject() + " " + x.getAuthor().getFullName() + " " + x.getId()).toLowerCase().contains(q.strip().toLowerCase()))
                .filter(x -> switch (tab) {
            case "change" -> Boolean.TRUE.equals(x.getChangeTutor()) && x.getStatus() != TicketStatus.DONE;
            case "done" -> x.getStatus() == TicketStatus.DONE;
            case "mine" -> x.getHandler() != null && x.getHandler().getId().equals(core.me(principal).getId()) && x.getStatus() != TicketStatus.DONE;
            default -> x.getStatus() != TicketStatus.DONE;
        }).sorted(Comparator.comparing((Ticket x) -> !(x.isUrgent() && x.getStatus() != TicketStatus.DONE)))
                .map(x -> new Case(x, tutorOf(x))).toList());
        model.addAttribute("waiting", all.stream().filter(x -> x.getStatus() != TicketStatus.DONE).count());
        model.addAttribute("sos", all.stream().filter(x -> x.isUrgent() && x.getStatus() != TicketStatus.DONE).findFirst().orElse(null));
        model.addAttribute("solved", all.stream().filter(x -> x.getResolvedAt() != null && x.getResolvedAt().isAfter(week)).count());
        model.addAttribute("tab", tab);
        return "admin/tickets";
    }

    @PostMapping("/phieu/{id}/nhac")
    String remindTutor(@PathVariable Long id, Principal principal, RedirectAttributes ra) {
        Ticket x = tickets.findById(id).orElseThrow(Core::notFound);
        Account tutor = tutorOf(x);
        Core.require(tutor != null && x.getStatus() != TicketStatus.DONE, "Phiếu này không có gia sư để nhắc.");
        core.notify(tutor, "Nhắc nhở từ quản trị: có phản ánh \"" + x.getSubject() + "\". Vui lòng đúng giờ và đúng cam kết.",
                x.getLesson() != null ? "/buoi-hoc/" + x.getLesson().getId() : "/ho-tro");
        x.setStatus(TicketStatus.PROCESSING); takeIfFree(x, principal);
        core.audit(principal, "Nhắc nhở gia sư theo phiếu #" + id);
        ra.addFlashAttribute("ok", "Đã gửi nhắc nhở cho gia sư.");
        return "redirect:/admin/phieu";
    }

    /** Mở yêu cầu mới thay mặt phụ huynh để điều phối gia sư khác. */
    @PostMapping("/phieu/{id}/doi-gia-su")
    String replaceTutor(@PathVariable Long id, Principal principal) {
        Ticket x = tickets.findById(id).orElseThrow(Core::notFound);
        Lesson l = x.getLesson();
        Core.require(l != null && l.getParent() != null, "Phiếu này không gắn với buổi học của phụ huynh trong ứng dụng.");
        if (x.getReplacementId() != null) return "redirect:/admin/yeu-cau/" + x.getReplacementId();
        var p = parents.findByAccount(l.getParent()).orElse(null);
        String[] subject = l.getSubject().split(" - ", 2);
        TutorRequest r = new TutorRequest();
        r.setParent(l.getParent()); r.setType(RequestType.ROUTE); r.setSubject(subject[0]);
        r.setLearner(l.getLearner()); r.setMinutes(l.getMinutes());
        r.setGrade(subject.length > 1 ? subject[1] : p != null && p.getGrade() != null ? p.getGrade() : "");
        r.setArea(p != null ? p.getArea() : null); r.setAddress(l.getLocation()); r.setLat(l.getLat()); r.setLng(l.getLng());
        r.setFee(l.getFee()); r.setNote("Đổi gia sư theo phiếu hỗ trợ #" + id);
        requests.save(r);
        x.setReplacementId(r.getId()); x.setStatus(TicketStatus.PROCESSING); takeIfFree(x, principal);
        core.notify(l.getParent(), "Chúng tôi đã mở yêu cầu tìm gia sư mới cho bạn.", "/ph/yeu-cau/" + r.getId());
        core.audit(principal, "Mở yêu cầu đổi gia sư theo phiếu #" + id);
        return "redirect:/admin/yeu-cau/" + r.getId();
    }

    /** Tin nhắn tranh chấp: bước 1 chọn phiếu, bước 2 đọc đoạn chat liên quan (ghi nhật ký). */
    @GetMapping("/tranh-chap")
    String disputes(@RequestParam(required = false) Long ticket,
                    @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                    @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                    Principal principal, Model model) {
        var list = tickets.findAllByOrderByCreatedAtDesc().stream()
                .filter(x -> (x.getType() == TicketType.DISPUTE || x.getType() == TicketType.VIOLATION) && x.getTarget() != null).toList();
        model.addAttribute("list", list);
        if (ticket != null) {
            Ticket t = tickets.findById(ticket).filter(list::contains).orElseThrow(Core::notFound);
            model.addAttribute("x", t);
            disputeHistory(t, from, to, principal, model);
        }
        return "admin/disputes";
    }

    @GetMapping("/phieu/{id}")
    String ticket(@PathVariable Long id, @RequestParam(defaultValue = "false") boolean chat,
                  @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                  @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                  Principal principal, Model model) {
        Ticket t = tickets.findById(id).orElseThrow(Core::notFound);
        model.addAttribute("x", t);
        Account accused = tutorOf(t);
        model.addAttribute("susp", accused == null || t.getType() == TicketType.SUPPORT ? null : tutors.findByAccount(accused).orElse(null));
        model.addAttribute("statuses", TicketStatus.values());
        model.addAttribute("staff", accounts.findByRoleOrderByCreatedAtDesc(Role.ADMIN).stream().filter(AdminController::handlesTickets).toList());
        if (chat && t.getTarget() != null) {
            Core.require(t.getType() == TicketType.DISPUTE || t.getType() == TicketType.VIOLATION,
                    "Chỉ xem tin nhắn khi có khiếu nại hoặc báo cáo vi phạm.");
            disputeHistory(t, from, to, principal, model);
        }
        return "admin/ticket";
    }

    private void disputeHistory(Ticket t, LocalDate from, LocalDate to, Principal principal, Model model) {
        Core.require(t.getTarget() != null && (t.getType() == TicketType.DISPUTE || t.getType() == TicketType.VIOLATION), "Phiếu không cho phép xem tin nhắn.");
        LocalDate day = t.getLesson() != null ? t.getLesson().getStartAt().toLocalDate() : t.getCreatedAt().toLocalDate();
        LocalDate start = from == null ? day : from, end = to == null ? start : to;
        Core.require(!end.isBefore(start) && java.time.temporal.ChronoUnit.DAYS.between(start, end) <= 30, "Chọn khoảng xem tin nhắn tối đa 31 ngày.");
        var history = messages.between(t.getAuthor(), t.getTarget()).stream()
                .filter(m -> !m.getSentAt().isBefore(start.atStartOfDay()) && m.getSentAt().isBefore(end.plusDays(1).atStartOfDay())).toList();
        model.addAttribute("history", history); model.addAttribute("from", start); model.addAttribute("to", end);
        core.audit(principal, "Xem tin nhắn theo phiếu #" + t.getId() + " từ " + start + " đến " + end + ", 2 người, " + history.size() + " tin");
    }

    private static boolean handlesTickets(Account a) {
        return !a.isLocked() && (a.getAdminRole() == AdminRole.SUPER || a.getAdminRole() == AdminRole.SUPPORT);
    }

    /** Phiếu chưa giao cho ai thì người đang xử lý nhận; phiếu đã giao thì giữ nguyên người phụ trách. */
    private void takeIfFree(Ticket x, Principal principal) {
        if (x.getHandler() == null) x.setHandler(core.me(principal));
    }

    @PostMapping("/phieu/{id}/phan-cong")
    String assign(@PathVariable Long id, @RequestParam Long staffId, Principal principal, RedirectAttributes ra) {
        Ticket t = tickets.findById(id).orElseThrow(Core::notFound);
        Account staff = accounts.findById(staffId).filter(a -> a.getRole() == Role.ADMIN && handlesTickets(a)).orElseThrow(Core::notFound);
        t.setHandler(staff);
        if (t.getStatus() == TicketStatus.NEW) t.setStatus(TicketStatus.PROCESSING);
        if (!staff.getId().equals(core.me(principal).getId()))
            core.notify(staff, "Bạn được giao phiếu \"" + t.getSubject() + "\"", "/admin/phieu/" + id);
        core.audit(principal, "Giao phiếu #" + id + " cho " + staff.getUsername());
        ra.addFlashAttribute("ok", "Đã giao cho " + staff.getFullName() + ".");
        return "redirect:/admin/phieu/" + id;
    }

    /** Chốt khiếu nại: nhắc nhở / hỗ trợ đổi gia sư / chuyển chế tài, kèm phản hồi cho phụ huynh. */
    @PostMapping("/phieu/{id}/chot")
    String settle(@PathVariable Long id, @RequestParam String action, @RequestParam String reply, Principal principal, RedirectAttributes ra) {
        Ticket x = tickets.findById(id).orElseThrow(Core::notFound);
        Core.require(x.getStatus() != TicketStatus.DONE, "Phiếu đã được chốt xử lý.");
        Core.require(!reply.isBlank(), "Hãy ghi phản hồi cho người gửi.");
        switch (action) {
            case "remind" -> remindTutor(id, principal, ra);
            case "replace" -> replaceTutor(id, principal);
            case "dismiss" -> { x.setDismissed(true); core.audit(principal, "Bác bỏ phiếu #" + id + ": không vi phạm"); }
            case "sanction" -> {
                x.setStatus(TicketStatus.PROCESSING); takeIfFree(x, principal);
                x.setReply(Core.text(reply, 2000));
                core.audit(principal, "Chuyển phiếu #" + id + " sang chế tài");
                Account tutor = tutorOf(x);
                return "redirect:/admin/nguoi-dung/" + (tutor != null ? tutor.getId() : x.getAuthor().getId());
            }
            default -> throw new techcamp.giasu.service.BizException("Hãy chọn cách xử lý.");
        }
        x.setReply(Core.text(reply, 2000)); x.setStatus(TicketStatus.DONE); x.setResolvedAt(LocalDateTime.now());
        core.notify(x.getAuthor(), "Phiếu \"" + x.getSubject() + "\" đã được " + ("dismiss".equals(action) ? "xem xét và bác bỏ." : "xử lý."), "/ho-tro");
        releaseSuspension(x, "dismiss".equals(action) ? "kết luận không vi phạm" : "đã kết luận phiếu #" + id, principal);
        core.audit(principal, "Chốt xử lý phiếu #" + id + " (" + action + ")");
        ra.addFlashAttribute("ok", "Đã chốt xử lý.");
        return "redirect:/admin/phieu/" + id;
    }

    @PostMapping("/phieu/{id}")
    String handle(@PathVariable Long id, @RequestParam TicketStatus status, @RequestParam String reply, Principal principal) {
        Ticket t = tickets.findById(id).orElseThrow(Core::notFound);
        t.setStatus(status); t.setReply(Core.text(reply, 2000)); takeIfFree(t, principal);
        t.setResolvedAt(status == TicketStatus.DONE ? LocalDateTime.now() : null);
        if (status == TicketStatus.DONE) releaseSuspension(t, "đã kết luận phiếu #" + id, principal);
        core.notify(t.getAuthor(), "Phiếu \"" + t.getSubject() + "\": " + status.getLabel(), "/ho-tro");
        core.audit(principal, "Xử lý phiếu #" + id + ": " + status.getLabel());
        return "redirect:/admin/phieu/" + id;
    }

    // ----- Đánh giá -----

    @GetMapping("/danh-gia")
    String reviewList(@RequestParam(defaultValue = "reported") String tab, Model model) {
        var all = reviews.findAllByOrderByCreatedAtDesc();
        model.addAttribute("reviews", all.stream().filter(r -> switch (tab) {
            case "all" -> true;
            case "hidden" -> r.isHidden();
            default -> r.getReportReason() != null && !r.isHidden();
        }).toList());
        model.addAttribute("tab", tab);
        model.addAttribute("cReported", all.stream().filter(r -> r.getReportReason() != null && !r.isHidden()).count());
        model.addAttribute("cAll", all.size());
        model.addAttribute("cHidden", all.stream().filter(Review::isHidden).count());
        return "admin/reviews";
    }

    @PostMapping("/danh-gia/{id}")
    String hide(@PathVariable Long id, @RequestParam boolean hidden, Principal principal) {
        var rv = reviews.findById(id).orElseThrow(Core::notFound);
        rv.setHidden(hidden);
        if (!hidden) { rv.setReportReason(null); rv.setReportedAt(null); }
        core.audit(principal, (hidden ? "Ẩn" : "Hiện") + " đánh giá #" + id);
        return "redirect:/admin/danh-gia";
    }

    // ----- Danh mục, thông báo, cấu hình -----

    @GetMapping("/danh-muc")
    String catalogPage(@RequestParam(defaultValue = "AREA") String tab, Model model) {
        model.addAttribute("tab", tab);
        model.addAttribute("v", settings.findAll().stream().collect(Collectors.toMap(Setting::getCode, Setting::getContent, (a, b) -> a)));
        model.addAttribute("types", CatalogType.values());
        model.addAttribute("items", catalog.findAll(Sort.by("id")));
        return "admin/catalog";
    }

    @PostMapping("/danh-muc")
    String addItem(@RequestParam CatalogType type, @RequestParam String name, Principal principal) {
        String value = Core.text(name, 80);
        Core.require(!value.isEmpty() && !value.contains(","), "Tên không được trống hoặc chứa dấu phẩy.");
        Core.require(!exists(type, value), "Mục này đã có (có thể đang bị ẩn).");
        CatalogItem c = new CatalogItem();
        c.setType(type); c.setName(value);
        catalog.save(c);
        core.audit(principal, "Thêm danh mục " + type.getLabel() + ": " + value);
        return "redirect:/admin/danh-muc";
    }

    @PostMapping("/danh-muc/{id}/xoa")
    String removeItem(@PathVariable Long id, Principal principal) {
        CatalogItem c = catalog.findById(id).orElseThrow(Core::notFound);
        int used = uses(c, null);
        Core.require(used == 0, "Mục này đang được " + used + " hồ sơ hoặc yêu cầu sử dụng, hãy ẩn thay vì xóa.");
        core.audit(principal, "Xóa danh mục " + c.getName());
        catalog.delete(c);
        return "redirect:/admin/danh-muc";
    }

    @PostMapping("/danh-muc/{id}/sua")
    String renameItem(@PathVariable Long id, @RequestParam String name, Principal principal) {
        CatalogItem c = catalog.findById(id).orElseThrow(Core::notFound);
        String value = Core.text(name, 80);
        if (value.equals(c.getName())) return "redirect:/admin/danh-muc";
        Core.require(!value.isEmpty() && !value.contains(","), "Tên không được trống hoặc chứa dấu phẩy.");
        Core.require(!exists(c.getType(), value), "Mục này đã có (có thể đang bị ẩn).");
        uses(c, value);
        core.audit(principal, "Đổi tên danh mục " + c.getName() + " thành " + value);
        c.setName(value);
        return "redirect:/admin/danh-muc";
    }

    @PostMapping("/danh-muc/{id}/an")
    String hideItem(@PathVariable Long id, @RequestParam boolean hidden, Principal principal) {
        CatalogItem c = catalog.findById(id).orElseThrow(Core::notFound);
        c.setHidden(hidden);
        core.audit(principal, (hidden ? "Ẩn" : "Hiện") + " danh mục " + c.getName());
        return "redirect:/admin/danh-muc";
    }

    private boolean exists(CatalogType type, String name) {
        return catalog.findByTypeOrderById(type).stream().anyMatch(c -> c.getName().equalsIgnoreCase(name));
    }

    /** Đếm hồ sơ, yêu cầu đang dùng mục này; có tên mới thì đổi luôn ở những nơi đó (buổi học cũ giữ nguyên). */
    private int uses(CatalogItem c, String rename) {
        String old = c.getName();
        int count = 0;
        for (TutorProfile t : tutors.findAll()) {
            switch (c.getType()) {
                case SUBJECT -> { if (Matching.contains(t.getSubjects(), old)) { count++; if (rename != null) t.setSubjects(swap(t.getSubjects(), old, rename)); } }
                case GRADE -> { if (Matching.contains(t.getGrades(), old)) { count++; if (rename != null) t.setGrades(swap(t.getGrades(), old, rename)); } }
                case AREA -> { if (old.equals(t.getArea())) { count++; if (rename != null) t.setArea(rename); } }
                default -> { }
            }
        }
        for (ParentProfile p : parents.findAll()) {
            if (c.getType() == CatalogType.GRADE && old.equals(p.getGrade())) { count++; if (rename != null) p.setGrade(rename); }
            if (c.getType() == CatalogType.AREA && old.equals(p.getArea())) { count++; if (rename != null) p.setArea(rename); }
        }
        for (TutorRequest q : requests.findAll()) {
            String value = switch (c.getType()) {
                case SUBJECT -> q.getSubject();
                case GRADE -> q.getGrade();
                case AREA -> q.getArea();
                case PROGRAM -> q.getProgram();
                case BUILDING -> q.getBuilding();
            };
            if (!old.equals(value)) continue;
            count++;
            if (rename == null) continue;
            switch (c.getType()) {
                case SUBJECT -> q.setSubject(rename);
                case GRADE -> q.setGrade(rename);
                case AREA -> q.setArea(rename);
                case PROGRAM -> q.setProgram(rename);
                case BUILDING -> q.setBuilding(rename);
            }
        }
        return count;
    }

    private static String swap(String list, String old, String next) {
        return Arrays.stream(list.split(",\\s*")).map(x -> x.equalsIgnoreCase(old) ? next : x).collect(Collectors.joining(", "));
    }

    public static final List<String> BROADCAST_KINDS = List.of("Bảo trì hệ thống", "Chính sách mới", "Nhắc nộp báo cáo", "Thông tin chung");

    @GetMapping("/thong-bao")
    String broadcastForm(Model model) {
        model.addAttribute("nParent", job.audience("PARENT").size());
        model.addAttribute("nTutor", job.audience("TUTOR").size());
        model.addAttribute("kinds", BROADCAST_KINDS);
        model.addAttribute("history", broadcasts.findTop20ByOrderByCreatedAtDesc());
        return "admin/broadcast";
    }

    @PostMapping("/thong-bao")
    String broadcast(@RequestParam String group, @RequestParam String body, @RequestParam(defaultValue = "") String title,
                     @RequestParam(defaultValue = "") String kind, @RequestParam(defaultValue = "now") String when,
                     @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE_TIME) LocalDateTime at,
                     Principal principal, RedirectAttributes ra) {
        Core.require(!body.isBlank(), "Nhập nội dung.");
        Core.require(List.of("ALL", "PARENT", "TUTOR").contains(group), "Chọn nhóm nhận thông báo.");
        boolean later = "later".equals(when);
        Core.require(!later || (at != null && at.isAfter(LocalDateTime.now())), "Hãy chọn giờ hẹn trong tương lai.");
        BroadcastLog log = new BroadcastLog();
        log.setSender(core.me(principal)); log.setAudience(group); log.setKind(BROADCAST_KINDS.contains(kind) ? kind : "Thông tin chung");
        log.setTitle(title.isBlank() ? Core.text(body, 60) : Core.text(title, 120)); log.setContent(Core.text(body, 2000));
        if (later) { log.setScheduledAt(at); log.setSent(false); }
        else job.deliver(log);
        broadcasts.save(log);
        core.audit(principal, (later ? "Hẹn giờ gửi thông báo tới " : "Gửi thông báo tới ") + group + ": " + log.getTitle());
        ra.addFlashAttribute("ok", later ? "Đã hẹn giờ gửi thông báo." : "Đã gửi tới " + log.getRecipients() + " người.");
        return "redirect:/admin/thong-bao";
    }

    @GetMapping("/cau-hinh")
    String config(Model model) {
        var v = new java.util.LinkedHashMap<String, String>();
        settings.findAll(Sort.by("id")).forEach(x -> v.put(x.getCode(), x.getContent()));
        model.addAttribute("v", v);
        return "admin/settings";
    }

    /** Quy tắc vận hành dạng số: mã, giá trị nhỏ nhất, lớn nhất. */
    private static final Object[][] RULES = {
            {"INSTANT_WAIT_MINUTES", 1, 1440}, {"SEARCH_RADIUS_KM", 1, 100}, {"CHECKIN_RADIUS_M", 10, 1000},
            {"REPORT_DEADLINE_HOURS", 1, 720}, {"REPORT_EDIT_HOURS", 0, 720}, {"REVIEW_SLA_DAYS", 1, 30},
            {"RESUBMIT_DAYS", 1, 365}, {"MAX_NO_SHOW", 1, 10}, {"QUALITY_WINDOW", 1, 50}, {"QUALITY_VIOLATIONS", 1, 20},
            {"QUALITY_VIOLATION_DAYS", 1, 365}, {"QUALITY_SWITCH_PERCENT", 1, 100}, {"QUALITY_SWITCH_MIN", 1, 50}, {"RANK_GOOD_LESSONS", 0, 9999}, {"RANK_EXCELLENT_LESSONS", 0, 9999}};
    private static final String[] RATING_RULES = {"RANK_GOOD_RATING", "RANK_EXCELLENT_RATING", "QUALITY_MIN_RATING"};
    private static final String[] TEXT_RULES = {"OFFICE_ADDRESS", "MEETING_HOST", "SUPPORT_PHONE", "SUPPORT_ZALO", "SUPPORT_EMAIL"};

    /** Lưu cùng lúc các quy tắc có trong biểu mẫu; giá trị sai thì không lưu gì cả. */
    @PostMapping("/cau-hinh")
    String saveRules(@RequestParam java.util.Map<String, String> form, @RequestParam(defaultValue = "/admin/cau-hinh") String next,
                     Principal principal, RedirectAttributes ra) {
        var changes = new java.util.LinkedHashMap<String, String>();
        for (var r : RULES) {
            String code = (String) r[0], val = form.get(code);
            if (val == null) continue;
            val = val.strip();
            Core.require(val.matches("\\d{1,4}") && Integer.parseInt(val) >= (int) r[1] && Integer.parseInt(val) <= (int) r[2],
                    SETTING_LABELS.get(code) + " phải từ " + r[1] + " đến " + r[2] + ".");
            changes.put(code, val);
        }
        for (String code : RATING_RULES) {
            String val = form.get(code);
            if (val == null) continue;
            Core.require(val.strip().matches("[0-4](\\.\\d)?|5(\\.0)?"), "Điểm đánh giá từ 0 đến 5.");
            changes.put(code, val.strip());
        }
        for (String code : TEXT_RULES) if (form.get(code) != null) changes.put(code, Core.text(form.get(code), code.startsWith("SUPPORT_") ? 120 : 150));
        if (form.get("SOS_ENABLED") != null) changes.put("SOS_ENABLED", "1".equals(form.get("SOS_ENABLED")) ? "1" : "0");
        Core.require(!changes.isEmpty(), "Không có thay đổi nào để lưu.");
        changes.forEach((code, val) -> {
            Setting st = settings.findByCode(code).orElseGet(() -> { Setting n = new Setting(); n.setCode(code); return n; });
            if (!val.equals(st.getContent())) { st.setContent(val); st.setUpdatedAt(LocalDateTime.now()); st.setUpdatedBy(core.me(principal).getFullName()); settings.save(st); }
        });
        core.audit(principal, "Sửa cấu hình vận hành: " + String.join(", ", changes.keySet()));
        ra.addFlashAttribute("ok", "Đã lưu thay đổi. Quy tắc có hiệu lực ngay và được ghi nhật ký.");
        return "redirect:" + (next.startsWith("/admin/") ? next : "/admin/cau-hinh");
    }

    // ----- Nội dung pháp lý -----

    @GetMapping("/phap-ly")
    String legal(Model model) {
        model.addAttribute("docs", settings.findAll(Sort.by("id")).stream().filter(x -> x.getCode().startsWith("LEGAL_")).toList());
        model.addAttribute("labels", SETTING_LABELS);
        return "admin/legal";
    }

    @GetMapping("/phap-ly/{id}")
    String legalEdit(@PathVariable Long id, Model model) {
        Setting s = settings.findById(id).filter(x -> x.getCode().startsWith("LEGAL_")).orElseThrow(Core::notFound);
        model.addAttribute("history", legalDocuments.history(s));
        model.addAttribute("s", s);
        model.addAttribute("label", SETTING_LABELS.get(s.getCode()));
        model.addAttribute("heading", SETTING_LABELS.get(s.getCode()));
        model.addAttribute("back", "/admin/phap-ly");
        return "admin/legal-edit";
    }

    private static final java.util.Map<String, String> SETTING_LABELS = java.util.Map.ofEntries(
            java.util.Map.entry("CHECKIN_RADIUS_M", "Bán kính được điểm danh (mét)"),
            java.util.Map.entry("REPORT_DEADLINE_HOURS", "Hạn nộp báo cáo sau buổi học (giờ)"),
            java.util.Map.entry("REPORT_EDIT_HOURS", "Thời gian được sửa báo cáo (giờ)"),
            java.util.Map.entry("INSTANT_WAIT_MINUTES", "Thời gian chờ ghép Học ngay (phút)"),
            java.util.Map.entry("SEARCH_RADIUS_KM", "Bán kính quét gia sư mặc định (km)"),
            java.util.Map.entry("RANK_GOOD_LESSONS", "Hạng Giỏi: số buổi đã dạy tối thiểu"),
            java.util.Map.entry("RANK_GOOD_RATING", "Hạng Giỏi: điểm đánh giá tối thiểu"),
            java.util.Map.entry("RANK_EXCELLENT_LESSONS", "Hạng Xuất sắc: số buổi đã dạy tối thiểu"),
            java.util.Map.entry("RANK_EXCELLENT_RATING", "Hạng Xuất sắc: điểm đánh giá tối thiểu"),
            java.util.Map.entry("REVIEW_SLA_DAYS", "SLA duyệt hồ sơ (ngày làm việc)"),
            java.util.Map.entry("RESUBMIT_DAYS", "Chờ nộp lại hồ sơ sau khi Không đạt (ngày)"),
            java.util.Map.entry("MAX_NO_SHOW", "Vắng buổi mời gặp tối đa (lần)"),
            java.util.Map.entry("QUALITY_MIN_RATING", "Cảnh báo chất lượng: điểm trung bình dưới"),
            java.util.Map.entry("QUALITY_WINDOW", "Cảnh báo chất lượng: số đánh giá gần nhất"),
            java.util.Map.entry("QUALITY_VIOLATIONS", "Cảnh báo chất lượng: số báo cáo vi phạm"),
            java.util.Map.entry("QUALITY_VIOLATION_DAYS", "Cảnh báo chất lượng: trong số ngày"),
            java.util.Map.entry("QUALITY_SWITCH_PERCENT", "Cảnh báo chất lượng: tỷ lệ đổi gia sư sau học thử (%)"),
            java.util.Map.entry("QUALITY_SWITCH_MIN", "Cảnh báo chất lượng: số buổi học thử tối thiểu"),
            java.util.Map.entry("OFFICE_ADDRESS", "Địa chỉ văn phòng mời gặp"),
            java.util.Map.entry("MEETING_HOST", "Người tiếp ứng viên"),
            java.util.Map.entry("SUPPORT_PHONE", "Số điện thoại chăm sóc khách hàng"),
            java.util.Map.entry("SUPPORT_ZALO", "Zalo chăm sóc khách hàng (số hoặc đường dẫn)"),
            java.util.Map.entry("SUPPORT_EMAIL", "Email chăm sóc khách hàng"),
            java.util.Map.entry("SOS_ENABLED", "Bật nút khẩn cấp SOS (1 = bật, chỉ bật khi có người trực)"),
            java.util.Map.entry("LEGAL_TERMS", "Điều khoản sử dụng"),
            java.util.Map.entry("LEGAL_PRIVACY", "Chính sách bảo mật dữ liệu"),
            java.util.Map.entry("LEGAL_INFO", "Thông tin pháp lý"));

    @PostMapping("/cau-hinh/{id}")
    String saveSetting(@PathVariable Long id, @RequestParam String content,
                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate effectiveDate,
                       @RequestParam(defaultValue = "") String versionLabel,
                       Principal principal, RedirectAttributes ra) {
        Setting s = settings.findById(id).orElseThrow(Core::notFound);
        String value = Core.text(content.replace("\r\n", "\n"), 4000);
        if (s.getCode().startsWith("LEGAL_")) {
            legalDocuments.publish(s, value, effectiveDate, versionLabel, core.me(principal).getFullName());
        } else if (s.getCode().startsWith("SUPPORT_") || s.getCode().equals("OFFICE_ADDRESS") || s.getCode().equals("MEETING_HOST")) {
            value = Core.text(value, 150);
        } else if (s.getCode().endsWith("_RATING")) {
            Core.require(value.matches("[0-4](\\.\\d)?|5(\\.0)?"), "Điểm đánh giá từ 0 đến 5.");
        } else Core.require(value.matches("\\d{1,4}"), "Giá trị phải là số.");
        s.setContent(value);
        s.setUpdatedAt(LocalDateTime.now());
        s.setUpdatedBy(core.me(principal).getFullName());
        core.audit(principal, "Sửa cấu hình " + s.getCode());
        ra.addFlashAttribute("ok", s.getCode().startsWith("LEGAL_") ? "Đã đăng phiên bản v" + s.getVersionNumber() + "." : "Đã lưu.");
        return s.getCode().startsWith("LEGAL_") ? "redirect:/admin/phap-ly" : "redirect:/admin/cau-hinh";
    }

        // ----- Ngân hàng câu hỏi đầu vào -----

    @GetMapping("/cau-hoi")
    String questionList(@RequestParam(defaultValue = "rank") String tab, Model model) {
        model.addAttribute("tab", tab);
        model.addAttribute("v", settings.findAll().stream().collect(Collectors.toMap(Setting::getCode, Setting::getContent, (a, b) -> a)));
        var counts = new java.util.LinkedHashMap<String, Long>();
        var all = questions.findAll();
        core.names(CatalogType.SUBJECT).forEach(n -> counts.put(n, all.stream().filter(x -> n.equals(x.getSubject())).count()));
        model.addAttribute("counts", counts);
        model.addAttribute("perTest", 10);
        model.addAttribute("subjects", core.names(CatalogType.SUBJECT));
        model.addAttribute("questions", questions.findAll(Sort.by("subject", "id")));
        return "admin/questions";
    }

    @PostMapping("/cau-hoi")
    String addQuestion(@RequestParam String subject, @RequestParam String content, @RequestParam String a, @RequestParam String b,
                       @RequestParam String c, @RequestParam String d, @RequestParam int answer, Principal principal) {
        Core.require(core.names(CatalogType.SUBJECT).contains(subject), "Môn không hợp lệ.");
        Core.require(!content.isBlank() && !a.isBlank() && !b.isBlank() && !c.isBlank() && !d.isBlank() && answer >= 1 && answer <= 4,
                "Nhập đủ câu hỏi, 4 lựa chọn và đáp án đúng.");
        Question q = new Question();
        q.setSubject(subject); q.setContent(Core.text(content, 1000)); q.setAnswer(answer);
        q.setOptionA(Core.text(a, 250)); q.setOptionB(Core.text(b, 250)); q.setOptionC(Core.text(c, 250)); q.setOptionD(Core.text(d, 250));
        questions.save(q);
        core.audit(principal, "Thêm câu hỏi môn " + subject);
        return "redirect:/admin/cau-hoi";
    }

    @PostMapping("/cau-hoi/{id}/xoa")
    String removeQuestion(@PathVariable Long id, Principal principal) {
        questions.delete(questions.findById(id).orElseThrow(Core::notFound));
        core.audit(principal, "Xóa câu hỏi #" + id);
        return "redirect:/admin/cau-hoi";
    }

    // ----- Quản trị viên & nhật ký -----

    @GetMapping("/quan-tri-vien")
    String admins(Model model) {
        model.addAttribute("admins", accounts.findByRoleOrderByCreatedAtDesc(Role.ADMIN));
        model.addAttribute("roles", AdminRole.values());
        return "admin/admins";
    }

    @PostMapping("/quan-tri-vien")
    String addAdmin(@RequestParam String username, @RequestParam String fullName, @RequestParam String password,
                    @RequestParam AdminRole adminRole, Principal principal) {
        username = username.strip();
        Core.require(username.matches("[a-zA-Z0-9_.+@-]{4,100}") && accounts.findByUsername(username).isEmpty(),
                "Tên đăng nhập không hợp lệ hoặc đã tồn tại.");
        Core.require(password.length() >= 8, "Mật khẩu quản trị tối thiểu 8 ký tự.");
        Account a = new Account();
        a.setUsername(username); a.setFullName(Core.text(fullName, 80)); a.setPassword(encoder.encode(password));
        a.setRole(Role.ADMIN); a.setAdminRole(adminRole);
        accounts.save(a);
        core.audit(principal, "Tạo quản trị viên " + username + " (" + adminRole.getLabel() + ")");
        return "redirect:/admin/quan-tri-vien";
    }

    @PostMapping("/quan-tri-vien/{id}")
    String editAdmin(@PathVariable Long id, @RequestParam AdminRole adminRole, @RequestParam(defaultValue = "false") boolean locked,
                     Principal principal) {
        Account a = accounts.findById(id).filter(x -> x.getRole() == Role.ADMIN).orElseThrow(Core::notFound);
        Core.require(!a.getId().equals(core.me(principal).getId()), "Không tự đổi quyền của chính mình.");
        a.setAdminRole(adminRole); a.setLocked(locked); a.setLockedUntil(null);
        core.audit(principal, "Sửa quản trị viên " + a.getUsername() + ": " + adminRole.getLabel() + (locked ? ", khóa" : ""));
        return "redirect:/admin/quan-tri-vien";
    }

    @PostMapping("/quan-tri-vien/{id}/tat-2-lop")
    String resetTotp(@PathVariable Long id, Principal principal, RedirectAttributes ra) {
        Account a = accounts.findById(id).filter(x -> x.getRole() == Role.ADMIN).orElseThrow(Core::notFound);
        a.setTotpSecret(null);
        core.audit(principal, "Tắt xác thực 2 lớp của " + a.getUsername());
        ra.addFlashAttribute("ok", "Đã tắt xác thực 2 lớp.");
        return "redirect:/admin/quan-tri-vien";
    }

    @GetMapping("/nhat-ky")
    String log(@RequestParam(defaultValue = "ALL") String cat, @RequestParam(defaultValue = "") String q,
               @RequestParam(defaultValue = "0") long admin, @RequestParam(defaultValue = "0") int days, Model model) {
        var list = filterLogs(cat, q, admin, days);
        model.addAttribute("logs", list.stream().limit(300).toList());
        model.addAttribute("cat", cat); model.addAttribute("q", q); model.addAttribute("admin", admin); model.addAttribute("days", days);
        model.addAttribute("admins", accounts.findByRoleOrderByCreatedAtDesc(Role.ADMIN));
        return "admin/audit";
    }

    private List<AuditLog> filterLogs(String cat, String q, long admin, int days) {
        var needle = q.strip().toLowerCase();
        var since = days > 0 ? LocalDateTime.now().minusDays(days) : null;
        return audits.findAll(Sort.by(Sort.Direction.DESC, "createdAt", "id")).stream()
                .filter(l -> "ALL".equals(cat) || cat.equals(l.getCategory()))
                .filter(l -> needle.isEmpty() || l.getAction().toLowerCase().contains(needle) || l.getAdmin().getFullName().toLowerCase().contains(needle)
                        || (l.getCode() != null && l.getCode().toLowerCase().contains(needle)))
                .filter(l -> admin == 0 || l.getAdmin().getId() == admin)
                .filter(l -> since == null || l.getCreatedAt().isAfter(since)).toList();
    }

    @GetMapping("/nhat-ky/xuat")
    ResponseEntity<byte[]> exportLog(@RequestParam(defaultValue = "ALL") String cat, @RequestParam(defaultValue = "") String q,
                                     @RequestParam(defaultValue = "0") long admin, @RequestParam(defaultValue = "0") int days, Principal principal) {
        var out = new StringBuilder("﻿Thời gian,Người thao tác,Hành động,Mã chức năng\n");
        filterLogs(cat, q, admin, days).forEach(l -> out.append(l.getCreatedAt().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"))).append(',')
                .append(csv(l.getAdmin().getFullName())).append(',').append(csv(l.getAction())).append(',').append(csv(l.getCode() == null ? "" : l.getCode())).append('\n'));
        core.audit(principal, "Xuất nhật ký thao tác");
        return ResponseEntity.ok().header("Content-Type", "text/csv; charset=UTF-8")
                .header("Content-Disposition", "attachment; filename=nhat-ky.csv").body(out.toString().getBytes(StandardCharsets.UTF_8));
    }
}
