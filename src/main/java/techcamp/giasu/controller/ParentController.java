package techcamp.giasu.controller;

import java.security.Principal;
import java.time.LocalDateTime;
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
import techcamp.giasu.service.Core;
import techcamp.giasu.service.Matching;
import techcamp.giasu.service.LearnerService;
import techcamp.giasu.service.TutorSearch;

@Controller
@RequestMapping("/ph")
@Transactional
public class ParentController {
    private final Requests requests;
    private final Invitations invitations;
    private final Lessons lessons;
    private final Tutors tutors;
    private final Reviews reviews;
    private final Receipts receipts;
    private final Core core;
    private final Matching matching;
    private final LearnerService learnerService;
    private final TutorSearch search;

    public ParentController(Requests requests, Invitations invitations, Lessons lessons, Tutors tutors,
                            Reviews reviews, Receipts receipts, Core core, Matching matching, LearnerService learnerService, TutorSearch search) {
        this.search = search;
        this.learnerService = learnerService;
        this.requests = requests; this.invitations = invitations; this.lessons = lessons; this.tutors = tutors;
        this.reviews = reviews; this.receipts = receipts; this.core = core; this.matching = matching;
    }

    @GetMapping
    String home(Principal principal, Model model) {
        Account me = core.me(principal);
        model.addAttribute("p", core.parent(principal));
        model.addAttribute("open", requests.findByParentOrderByCreatedAtDesc(me).stream()
                .filter(r -> r.getStatus() == RequestStatus.OPEN).toList());
        model.addAttribute("upcoming", lessons.findByParentOrderByStartAtDesc(me).stream()
                .filter(l -> l.getStatus() == LessonStatus.UPCOMING || l.getStatus() == LessonStatus.ONGOING).toList().reversed());
        model.addAttribute("receipts", receipts.findByParentOrderByCreatedAtDesc(me));
        return "ph/home";
    }

    @GetMapping("/ho-so")
    String profile(Principal principal, @RequestParam(defaultValue = "false") boolean edit, Model model) {
        model.addAttribute("learners", learnerService.list(core.me(principal)));
        model.addAttribute("edit", edit);
        model.addAttribute("p", core.parent(principal));
        model.addAttribute("grades", core.names(CatalogType.GRADE));
        model.addAttribute("areas", core.names(CatalogType.AREA));
        return "ph/profile";
    }

    @PostMapping("/ho-so")
    String saveProfile(Principal principal, @RequestParam String fullName, @RequestParam String studentName,
                       @RequestParam String grade, @RequestParam String school, @RequestParam String area,
                       @RequestParam String address, @RequestParam String goal,
                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) java.time.LocalDate birthDate,
                       @RequestParam(defaultValue = "false") boolean consent, RedirectAttributes ra) {
        ParentProfile p = core.parent(principal);
        Core.require(p.isConsented() || consent, "Bạn cần đồng ý cho xử lý dữ liệu của con để lưu hồ sơ học sinh.");
        if (p.getConsentAt() == null) p.setConsentAt(LocalDateTime.now());
        Core.require(!fullName.isBlank() && !studentName.isBlank(), "Vui lòng nhập tên phụ huynh và học sinh.");
        p.getAccount().setFullName(Core.text(fullName, 80));
        p.setStudentName(Core.text(studentName, 80)); p.setGrade(grade); p.setSchool(Core.text(school, 200));
        p.setArea(area); p.setAddress(Core.text(address, 250)); p.setGoal(Core.text(goal, 1000));
        learnerService.save(p.getAccount(), p.getPrimaryLearner() == null ? null : p.getPrimaryLearner().getId(),
                studentName, birthDate, grade, school, goal, consent || p.isConsented());
        ra.addFlashAttribute("ok", "Đã lưu hồ sơ.");
        return "redirect:/ph/ho-so";
    }

    @PostMapping("/nguoi-hoc")
    String saveLearner(Principal principal, @RequestParam(required = false) Long id, @RequestParam String name,
                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) java.time.LocalDate birthDate,
                       @RequestParam String grade, @RequestParam(defaultValue = "") String school,
                       @RequestParam(defaultValue = "") String goal, @RequestParam(defaultValue = "false") boolean consent,
                       RedirectAttributes ra) {
        learnerService.list(core.me(principal));
        learnerService.save(core.me(principal), id, name, birthDate, grade, school, goal, consent);
        ra.addFlashAttribute("ok", "Đã lưu người học.");
        return "redirect:/ph/ho-so";
    }

    @PostMapping("/nguoi-hoc/{id}/mac-dinh")
    String primaryLearner(@PathVariable Long id, Principal principal) {
        learnerService.primary(core.parent(principal), learnerService.choose(core.me(principal), id));
        return "redirect:/ph/ho-so";
    }

    @PostMapping("/noi-hoc")
    String location(Principal principal, @RequestParam String area, @RequestParam String address,
                    @RequestParam(required = false) Double lat, @RequestParam(required = false) Double lng) {
        Core.require(!address.isBlank(), "Nhập địa chỉ học.");
        Matching.requireCoordinates(lat, lng);
        ParentProfile p = core.parent(principal);
        p.setArea(Core.text(area, 100)); p.setAddress(Core.text(address, 250)); p.setLat(lat); p.setLng(lng);
        return "redirect:/ph/ho-so";
    }

    @PostMapping("/nhan-loi-moi")
    String toggleInvites(Principal principal) {
        ParentProfile p = core.parent(principal);
        p.setAcceptingInvites(!p.isAcceptingInvites());
        return "redirect:/ph/ho-so";
    }

    @GetMapping("/yeu-cau")
    String list(Principal principal, @RequestParam(defaultValue = "all") String tab, Model model) {
        var mineAll = requests.findByParentOrderByCreatedAtDesc(core.me(principal));
        model.addAttribute("requests", mineAll.stream().filter(r -> "all".equals(tab) || r.getType().name().equals(tab)).toList());
        model.addAttribute("tab", tab);
        model.addAttribute("total", mineAll.size());
        model.addAttribute("p", core.parent(principal));
        return "ph/requests";
    }

    @GetMapping("/yeu-cau/moi")
    String form(Principal principal, @RequestParam(defaultValue = "ROUTE") RequestType type, Model model) {
        model.addAttribute("learners", learnerService.list(core.me(principal)));
        model.addAttribute("type", type);
        model.addAttribute("p", core.parent(principal));
        model.addAttribute("subjects", core.names(CatalogType.SUBJECT));
        model.addAttribute("grades", core.names(CatalogType.GRADE));
        model.addAttribute("areas", core.names(CatalogType.AREA));
        model.addAttribute("programs", core.names(CatalogType.PROGRAM));
        model.addAttribute("buildings", core.names(CatalogType.BUILDING));
        model.addAttribute("ranks", TutorRank.values());
        model.addAttribute("weakOptions", Core.WEAK_POINTS);
        model.addAttribute("slots", Core.SLOTS);
        return "ph/request-form";
    }

    @PostMapping("/yeu-cau")
    String create(Principal principal, @RequestParam RequestType type, @RequestParam String subject,
                  @RequestParam String grade, @RequestParam(defaultValue = "") String schedule,
                  @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startAt,
                  @RequestParam(defaultValue = "false") boolean online, @RequestParam String area,
                  @RequestParam(defaultValue = "") String address, @RequestParam(required = false) Double lat,
                  @RequestParam(required = false) Double lng, @RequestParam(defaultValue = "0") long fee,
                  @RequestParam(defaultValue = "false") boolean trial, @RequestParam(defaultValue = "1") int studentCount,
                  @RequestParam(required = false) TutorRank tutorRank, @RequestParam(defaultValue = "") String note,
                  @RequestParam(defaultValue = "") String program, @RequestParam(defaultValue = "") String building,
                  @RequestParam(required = false) List<String> weak,
                  @RequestParam(required = false) List<String> slots,
                  @RequestParam(required = false) Long learnerId, @RequestParam(defaultValue = "90") int dur) {
        requireConsent(core.parent(principal));
        Core.require(program.isEmpty() || core.names(CatalogType.PROGRAM).contains(program), "Chương trình không hợp lệ.");
        Core.require(building.isEmpty() || core.names(CatalogType.BUILDING).contains(building), "Tòa nhà không hợp lệ.");
        Core.require(!subject.isBlank() && !grade.isBlank(), "Vui lòng chọn môn và cấp.");
        Core.require(online || !address.isBlank(), "Vui lòng nhập địa chỉ học.");
        Core.require(fee >= 0 && studentCount >= 1 && studentCount <= 20, "Học phí hoặc số người học không hợp lệ.");
        Core.require(startAt == null || startAt.isAfter(LocalDateTime.now()), "Thời gian bắt đầu phải ở tương lai.");
        TutorRequest r = new TutorRequest();
        Learner learner = learnerService.choose(core.me(principal), learnerId);
        Core.require(learner != null && learner.getConsentAt() != null, "Hoàn tất hồ sơ người học trước khi tạo yêu cầu.");
        Core.require(List.of(30, 60, 90, 120).contains(dur), "Thời lượng không hợp lệ.");
        Matching.requireCoordinates(lat, lng);
        r.setLearner(learner); r.setMinutes(trial ? Core.TRIAL_MINUTES : dur);
        r.setParent(core.me(principal)); r.setType(type); r.setSubject(subject); r.setGrade(grade);
        r.setSchedule(Core.text(schedule, 200)); r.setStartAt(startAt); r.setOnline(online); r.setArea(area);
        r.setAddress(Core.text(address, 250)); r.setLat(lat); r.setLng(lng); r.setFee(fee); r.setTrial(trial);
        r.setStudentCount(studentCount); r.setTutorRank(tutorRank); r.setNote(Core.text(note, 1000));
        r.setProgram(program.isEmpty() ? null : program); r.setBuilding(building.isEmpty() ? null : building);
        if (weak != null) r.setWeakPoints(String.join(", ", weak.stream().filter(Core.WEAK_POINTS::contains).limit(4).toList()));
        if (slots != null) r.setSlots(String.join(", ", slots.stream().filter(Core.SLOTS::contains).toList()));
        requests.save(r);
        if (type == RequestType.INSTANT) announce(r); else suggestToNearby(r);
        return "redirect:/ph/yeu-cau/" + r.getId();
    }

        /**
     * Lớp mới mở thì báo ngay cho gia sư đang sẵn sàng, đúng môn, đúng cấp, ở gần (trong 2 km, hoặc cùng khu vực)
     * và còn rảnh ít nhất một khung giờ phụ huynh muốn. Gia sư đúng thế mạnh được xếp trước.
     */
    private void suggestToNearby(TutorRequest r) {
        tutors.findAll().stream()
                .filter(t -> t.isListed() && t.isAvailable() && Matching.contains(t.getSubjects(), r.getSubject())
                        && Matching.contains(t.getGrades(), r.getGrade()))
                .filter(t -> {
                    Double km = r.isOnline() ? null : Matching.km(t.getLat(), t.getLng(), r.getLat(), r.getLng());
                    return km != null ? km <= 2 : r.getArea() != null && r.getArea().equals(t.getArea());
                })
                .filter(t -> Matching.fitsTime(t, r.getSlots()))
                .sorted(java.util.Comparator.comparing((TutorProfile t) -> !Matching.fitsStrength(t, r)))
                .limit(20)
                .forEach(t -> core.notify(t.getAccount(), "Lớp mới gần bạn: " + r.getSubject() + " " + r.getGrade()
                        + (Matching.fitsStrength(t, r) ? " (đúng thế mạnh của bạn)" : ""), "/gs/lop/" + r.getId()));
    }

    private static void requireConsent(ParentProfile p) {
        Core.require(p.isConsented(), "Vui lòng vào Hồ sơ và đồng ý cho xử lý dữ liệu của con trước.");
    }

    private void announce(TutorRequest r) {
        tutors.findAll().stream()
                .filter(t -> t.isListed() && t.isAvailable() && Matching.contains(t.getSubjects(), r.getSubject()))
                .filter(t -> r.getTutorRank() == null || t.getTutorRank() == r.getTutorRank())
                .forEach(t -> core.notify(t.getAccount(), "Yêu cầu học ngay: " + r.getSubject() + " " + r.getGrade()
                        + " tại " + (r.isOnline() ? "online" : r.getArea()), "/gs"));
    }

    @PostMapping("/yeu-cau/{id}/tim-lai")
    String searchAgain(@PathVariable Long id, Principal principal) {
        TutorRequest r = mine(id, principal);
        Core.require(r.expired(core.number("INSTANT_WAIT_MINUTES", 30)), "Yêu cầu này đang được tìm hoặc đã đóng.");
        r.setSearchAt(LocalDateTime.now());
        announce(r);
        return "redirect:/ph/yeu-cau/" + id;
    }

    private TutorRequest mine(Long id, Principal principal) {
        TutorRequest r = requests.findById(id).orElseThrow(Core::notFound);
        Core.own(r.getParent().getId().equals(core.me(principal).getId()));
        return r;
    }

    @GetMapping("/yeu-cau/{id}")
    String detail(@PathVariable Long id, Principal principal, Model model) {
        TutorRequest r = mine(id, principal);
        model.addAttribute("r", r);
        boolean expired = r.expired(core.number("INSTANT_WAIT_MINUTES", 30));
        model.addAttribute("expired", expired);
        model.addAttribute("cancelGroups", Core.CANCEL_GROUPS);
        model.addAttribute("searching", !expired && r.getType() == RequestType.INSTANT && r.getStatus() == RequestStatus.OPEN && r.getLat() != null);
        model.addAttribute("startedAt", (r.getSearchAt() != null ? r.getSearchAt() : r.getCreatedAt()).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli());
        model.addAttribute("invites", invitations.findByRequest(r));
        model.addAttribute("suggested", r.getStatus() == RequestStatus.OPEN
                ? matching.suggest(r.getSubject(), r.getGrade(), r.getArea(), r.getFee()) : List.of());
        return "ph/request";
    }

    @PostMapping("/yeu-cau/{id}/moi")
    String invite(@PathVariable Long id, @RequestParam Long tutorId, Principal principal, RedirectAttributes ra) {
        matching.invite(mine(id, principal), tutors.findById(tutorId).orElseThrow(Core::notFound), false);
        ra.addFlashAttribute("ok", "Đã gửi lời mời.");
        return "redirect:/ph/yeu-cau/" + id;
    }

    @PostMapping("/yeu-cau/{id}/tra-loi")
    String answer(@PathVariable Long id, @RequestParam Long inviteId, @RequestParam boolean accept, Principal principal) {
        TutorRequest r = mine(id, principal);
        Invitation i = invitations.findById(inviteId).orElseThrow(Core::notFound);
        Core.own(i.getRequest().getId().equals(r.getId()) && i.isFromTutor());
        Core.require(i.getStatus() == InviteStatus.PENDING, "Đề nghị này đã được trả lời.");
        if (accept) matching.match(r, i.getTutor());
        else {
            i.setStatus(InviteStatus.DECLINED);
            core.notify(i.getTutor().getAccount(), "Phụ huynh đã từ chối đề nghị dạy " + r.getSubject(), "/gs");
        }
        return "redirect:/ph/yeu-cau/" + id;
    }

    @PostMapping("/yeu-cau/{id}/huy")
    String cancel(@PathVariable Long id, @RequestParam String group, @RequestParam(defaultValue = "") String reason, Principal principal) {
        TutorRequest r = mine(id, principal);
        Core.require(r.getStatus() == RequestStatus.OPEN, "Chỉ hủy được yêu cầu đang tìm gia sư.");
        Core.require(Core.CANCEL_GROUPS.contains(group), "Vui lòng chọn lý do hủy.");
        Core.require(!"Khác".equals(group) || !reason.isBlank(), "Vui lòng ghi rõ lý do hủy.");
        r.setStatus(RequestStatus.CANCELLED);
        r.setCancelGroup(group);
        r.setCancelReason(Core.text(reason.isBlank() ? group : group + ": " + reason, 250));
        invitations.findByRequest(r).stream().filter(i -> i.getStatus() == InviteStatus.PENDING).forEach(i -> {
            i.setStatus(InviteStatus.DECLINED);
            core.notify(i.getTutor().getAccount(), "Yêu cầu học " + r.getSubject() + " đã bị hủy.", "/gs");
        });
        return "redirect:/ph/yeu-cau/" + id;
    }

    // ----- Radar tìm gia sư -----

    /** Toạ độ đã làm mờ (~350m): không lộ nhà gia sư, kể cả khi đo khoảng cách từ nhiều điểm. */
    public record TutorPin(Long id, String name, String subjects, long fee, boolean verified, Double distance, double lat, double lng) {}

    private static double blur(double v) { return Math.round(v * 300) / 300.0; }

    private List<TutorPin> around(Double lat, Double lng, int radius, String subject) {
        return tutors.findAll().stream()
                .filter(t -> t.isListed() && t.isVerified() && t.isAvailable() && t.getLat() != null && t.getLng() != null)
                .filter(t -> Matching.contains(t.getSubjects(), subject))
                .map(t -> {
                    double tLat = blur(t.getLat()), tLng = blur(t.getLng());
                    Double km = Matching.km(lat, lng, tLat, tLng);
                    return new TutorPin(t.getId(), t.getAccount().getFullName(), t.getSubjects(), t.getFee(), t.isVerified(),
                            km == null ? null : Math.round(km * 10) / 10.0, tLat, tLng);
                })
                .filter(p -> radius <= 0 || (p.distance() != null && p.distance() * 1000 <= radius))
                .sorted(java.util.Comparator.comparing((TutorPin p) -> p.distance() == null ? Double.MAX_VALUE : p.distance()))
                .limit(30).toList();
    }

    @GetMapping("/quet")
    String scan(Principal principal, Model model) {
        model.addAttribute("p", core.parent(principal));
        // thiết kế chọn sẵn 1 km; quản trị đặt bán kính nhỏ hơn thì theo quản trị
        model.addAttribute("radius", Math.min(1000, core.number("SEARCH_RADIUS_KM", 15) * 1000));
        return "ph/scan";
    }

    public record SearchPin(Long id, String name, String subjects, String grades, String programs, long fee, boolean verified,
                            Double distance, Double lat, Double lng, double rating, long reviewCount, boolean trial) {}

    @GetMapping("/quet/gia-su")
    @ResponseBody
    List<SearchPin> scanData(@RequestParam(required = false) Double lat, @RequestParam(required = false) Double lng,
                            @RequestParam(defaultValue = "0") int r, @RequestParam(defaultValue = "") String q,
                            @RequestParam(defaultValue = "") String subject, @RequestParam(defaultValue = "") String grade,
                            @RequestParam(defaultValue = "") String program, @RequestParam(defaultValue = "0") long maxFee,
                            @RequestParam(defaultValue = "false") boolean trial, @RequestParam(defaultValue = "distance") String sort) {
        return search.search(new TutorSearch.Filter(q, subject, grade, "", program, "", maxFee, 0,
                true, trial, true, lat, lng, r, sort)).stream().limit(50).map(x -> {
            TutorProfile t = x.tutor();
            return new SearchPin(t.getId(), t.getAccount().getFullName(), t.getSubjects(), t.getGrades(), t.getPrograms(), t.getFee(),
                    t.isVerified(), x.distance() == null ? null : Math.round(x.distance() * 10) / 10.0,
                    t.getLat() == null ? null : TutorSearch.approximate(t.getLat()), t.getLng() == null ? null : TutorSearch.approximate(t.getLng()),
                    x.rating(), x.reviewCount(), t.isTrialAccepted());
        }).toList();
    }

    public record Waiting(String status, String tutor, List<TutorPin> tutors) {}

    @GetMapping("/yeu-cau/{id}/radar")
    @ResponseBody
    Waiting waiting(@PathVariable Long id, Principal principal) {
        TutorRequest r = mine(id, principal);
        String tutor = invitations.findByRequest(r).stream().filter(i -> i.getStatus() == InviteStatus.ACCEPTED)
                .map(i -> i.getTutor().getAccount().getFullName()).findFirst().orElse("");
        boolean expired = r.expired(core.number("INSTANT_WAIT_MINUTES", 30));
        return new Waiting(expired ? "EXPIRED" : r.getStatus().name(), tutor,
                r.getStatus() == RequestStatus.OPEN && !expired ? around(r.getLat(), r.getLng(), core.number("SEARCH_RADIUS_KM", 15) * 1000, r.getSubject()) : List.of());
    }

    @GetMapping("/goi-y")
    String suggest(Principal principal, @RequestParam(defaultValue = "") String subject,
                   @RequestParam(defaultValue = "0") long budget, Model model) {
        ParentProfile p = core.parent(principal);
        model.addAttribute("subjects", core.names(CatalogType.SUBJECT));
        model.addAttribute("subject", subject);
        model.addAttribute("budget", budget);
        // chưa chọn môn thì lấy môn của yêu cầu gần nhất; chưa có yêu cầu nào thì xếp mọi gia sư theo độ hợp
        TutorRequest latest = requests.findByParentOrderByCreatedAtDesc(core.me(principal)).stream().findFirst().orElse(null);
        String wanted = !subject.isEmpty() ? subject : latest != null ? latest.getSubject() : "";
        List<TutorProfile> found = wanted.isEmpty()
                ? tutors.findAll().stream().filter(TutorProfile::isListed)
                    .sorted(java.util.Comparator.comparingInt((TutorProfile t) -> Matching.score(t, p.getGrade(), p.getArea(), budget)).reversed()).limit(3).toList()
                : matching.suggest(wanted, p.getGrade(), p.getArea(), budget).stream().limit(3).toList();
        String learner = p.getPrimaryLearner() != null ? p.getPrimaryLearner().getName() : p.getStudentName();
        model.addAttribute("child", learner == null || learner.isBlank() ? "con" : learner.strip().substring(learner.strip().lastIndexOf(' ') + 1));
        model.addAttribute("weak", latest == null || latest.getWeakPoints() == null ? "" : latest.getWeakPoints());
        model.addAttribute("tutors", found);
        model.addAttribute("reasons", found.stream().collect(java.util.stream.Collectors.toMap(TutorProfile::getId,
                t -> String.join(" · ", Matching.reasons(t, p.getGrade(), p.getArea(), budget)))));
        model.addAttribute("pct", found.stream().collect(java.util.stream.Collectors.toMap(TutorProfile::getId,
                t -> Math.min(99, Matching.score(t, p.getGrade(), p.getArea(), budget)))));
        model.addAttribute("p", p);
        return "ph/suggest";
    }

    @PostMapping("/hoc-thu")
    String trial(Principal principal, @RequestParam Long tutorId, @RequestParam String subject,
                 @RequestParam(required = false) Long learnerId,
                 @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startAt) {
        TutorProfile t = tutors.findById(tutorId).orElseThrow(Core::notFound);
        ParentProfile p = core.parent(principal);
        requireConsent(p);
        Core.require(t.isListed(), "Hồ sơ gia sư chưa được duyệt.");
        Core.require(startAt.isAfter(LocalDateTime.now()), "Thời gian phải ở tương lai.");
        Core.require(t.isTrialAccepted(), "Gia sư này hiện không nhận dạy học thử.");
        matching.requireFree(t, startAt, Core.TRIAL_MINUTES, null);
        Lesson l = new Lesson();
        Learner learner = learnerService.choose(p.getAccount(), learnerId);
        Core.require(learner != null && learner.getConsentAt() != null, "Hoàn tất hồ sơ người học trước khi đặt lịch.");
        l.setLearner(learner); l.setTutor(t); l.setParent(p.getAccount()); l.setStudentName(learner.getName());
        l.setSubject(Core.text(subject, 100)); l.setType(LessonType.TRIAL); l.setStatus(LessonStatus.REQUESTED);
        l.setStartAt(startAt); l.setMinutes(Core.TRIAL_MINUTES); l.setFee(t.getFee()); l.setLocation(p.getAddress());
        l.setLat(p.getLat()); l.setLng(p.getLng());
        lessons.save(l);
        core.notify(t.getAccount(), p.getAccount().getFullName() + " muốn đặt lịch học thử.", "/buoi-hoc/" + l.getId());
        return "redirect:/buoi-hoc/" + l.getId();
    }

    @PostMapping("/danh-gia")
    String review(Principal principal, @RequestParam Long tutorId, @RequestParam int stars, @RequestParam String comment) {
        Account me = core.me(principal);
        TutorProfile t = tutors.findById(tutorId).orElseThrow(Core::notFound);
        Core.require(lessons.findByParentOrderByStartAtDesc(me).stream()
                        .anyMatch(l -> l.getStatus() == LessonStatus.DONE && l.getTutor().getId().equals(tutorId)),
                "Bạn chỉ đánh giá được gia sư sau khi có buổi học hoàn thành.");
        Core.require(stars >= 1 && stars <= 5, "Số sao từ 1 đến 5.");
        Review r = reviews.findByTutorAndParent(t, me).orElseGet(Review::new);
        r.setTutor(t); r.setParent(me); r.setStars(stars); r.setComment(Core.text(comment, 1000));
        reviews.save(r);
        return "redirect:/gia-su/" + tutorId;
    }
}
