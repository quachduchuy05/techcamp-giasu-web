package techcamp.giasu.controller;

import java.security.Principal;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.core.io.Resource;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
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
import techcamp.giasu.service.PushService;

/** Chức năng dùng chung cho phụ huynh và gia sư: buổi học, tin nhắn, hỗ trợ, thông báo, tài khoản. */
@Controller
@Transactional
public class SharedController {
    private final Lessons lessons;
    private final Requests requests;
    private final Parents parents;
    private final Messages messages;
    private final Accounts accounts;
    private final Tutors tutors;
    private final Invitations invitations;
    private final Tickets tickets;
    private final Notifications notifications;
    private final Certificates certificates;
    private final Core core;
    private final Matching matching;
    private final techcamp.giasu.service.LessonRules rules;
    private final techcamp.giasu.config.LoginGuard guard;
    private final PushService push;
    private final PasswordEncoder encoder;
    private final ErasureRequests erasures;

    public SharedController(Matching matching, PushService push, Requests requests, Parents parents, Lessons lessons, Messages messages, Accounts accounts, Tutors tutors, Invitations invitations,
                            Tickets tickets, Notifications notifications, Certificates certificates, Core core,
                            PasswordEncoder encoder, techcamp.giasu.service.LessonRules rules,
                            techcamp.giasu.config.LoginGuard guard, ErasureRequests erasures) {
        this.guard = guard; this.erasures = erasures;
        this.rules = rules; this.matching = matching; this.push = push; this.requests = requests; this.parents = parents; this.lessons = lessons; this.messages = messages; this.accounts = accounts; this.tutors = tutors;
        this.invitations = invitations; this.tickets = tickets; this.notifications = notifications;
        this.certificates = certificates; this.core = core; this.encoder = encoder;
    }

    // ----- Buổi học -----

    @GetMapping("/buoi-hoc")
    String list(Principal principal, @RequestParam(required = false) LessonType type,
                @RequestParam(required = false) LessonStatus status, Model model) {
        Account me = core.me(principal);
        if (me.getRole() == Role.TUTOR) return "redirect:/gs/lich-day";
        rules.autoConfirm();
        List<Lesson> all = lessons.findByParentOrderByStartAtDesc(me);
        model.addAttribute("lessons", all.stream()
                .filter(l -> type == null || l.getType() == type)
                .filter(l -> status == null || l.getStatus() == status).toList());
        model.addAttribute("type", type);
        model.addAttribute("status", status);
        model.addAttribute("types", LessonType.values());
        model.addAttribute("statuses", LessonStatus.values());
        return "lessons";
    }

    private Lesson mine(Long id, Account me) {
        Lesson l = lessons.findById(id).orElseThrow(Core::notFound);
        Core.own(isTutor(l, me) || isParent(l, me));
        return l;
    }

    private static boolean isTutor(Lesson l, Account a) { return l.getTutor().getAccount().getId().equals(a.getId()); }

    private static boolean isParent(Lesson l, Account a) { return l.getParent() != null && l.getParent().getId().equals(a.getId()); }

    private void tellOther(Lesson l, Account me, String body) {
        Account other = isTutor(l, me) ? l.getParent() : l.getTutor().getAccount();
        if (other != null) core.notify(other, body, "/buoi-hoc/" + l.getId());
    }

    @GetMapping("/buoi-hoc/{id}")
    String detail(@PathVariable Long id, Principal principal, Model model) {
        rules.autoConfirm();
        Account me = core.me(principal);
        Lesson l = mine(id, me);
        model.addAttribute("l", l);
        model.addAttribute("isTutor", isTutor(l, me));
        model.addAttribute("canReport", isTutor(l, me) && canReport(l));
        model.addAttribute("reportHours", core.number("REPORT_DEADLINE_HOURS", 24));
        if (!isTutor(l, me)) return "lesson";
        model.addAttribute("number", lessons.findByTutorOrderByStartAtDesc(l.getTutor()).stream()
                .filter(x -> x.getStatus() != LessonStatus.CANCELLED && java.util.Objects.equals(x.getStudentName(), l.getStudentName())
                        && !x.getStartAt().isAfter(l.getStartAt())).count());
        model.addAttribute("radius", core.number("CHECKIN_RADIUS_M", 100));
        model.addAttribute("heading", l.getStatus() == LessonStatus.DONE ? "Báo cáo buổi học" : "Chi tiết buổi học");
        model.addAttribute("back", "/gs/lich-day");
        return "gs/lesson";
    }

    private boolean canReport(Lesson l) {
        if (l.getStatus() != LessonStatus.DONE || l.getCheckOutAt() == null || l.isParentConfirmed()) return false;
        // Quá hạn vẫn nộp được (ghi nhận là trễ), để buổi học không bị thiếu báo cáo
        return l.getReportedAt() == null
                || LocalDateTime.now().isBefore(l.getReportedAt().plusHours(core.number("REPORT_EDIT_HOURS", 2)));
    }

    @PostMapping("/buoi-hoc/{id}/xac-nhan")
    String confirmTrial(@PathVariable Long id, @RequestParam boolean accept,
                        @RequestParam(defaultValue = "false") boolean commit, Principal principal) {
        Account me = core.me(principal);
        Lesson l = mine(id, me);
        // Bên nhận đề xuất mới được trả lời: gia sư với lịch phụ huynh đặt, phụ huynh với lịch gia sư đề xuất
        boolean byTutor = l.getProposedBy() != null && l.getProposedBy().getId().equals(l.getTutor().getAccount().getId());
        Core.own(byTutor ? isParent(l, me) : isTutor(l, me));
        Core.require(l.getStatus() == LessonStatus.REQUESTED, "Buổi này không chờ xác nhận.");
        if (accept) {
            if (!byTutor) {
                Core.require(commit, "Bạn cần tích cam kết trước khi nhận lớp.");
                l.getTutor().setCommittedAt(LocalDateTime.now());
            }
            matching.requireFree(l.getTutor(), l.getStartAt(), l.getMinutes(), l.getId());
            if (byTutor) reveal(l);
        }
        l.setStatus(accept ? LessonStatus.UPCOMING : LessonStatus.CANCELLED);
        l.setProposedBy(null);
        String who = byTutor ? "Phụ huynh" : "Gia sư";
        tellOther(l, me, who + (accept ? " đã đồng ý lịch học thử." : " đã từ chối lịch học thử."));
        return "redirect:/buoi-hoc/" + id;
    }

        /** Địa chỉ nhà chỉ gắn vào buổi học sau khi phụ huynh đồng ý. */
    private void reveal(Lesson l) {
        requests.findByParentOrderByCreatedAtDesc(l.getParent()).stream()
                .filter(r -> l.getSubject().equals(r.getSubject() + " - " + r.getGrade())).findFirst().ifPresent(r -> {
                    if (r.isOnline()) return;
                    l.setLocation(r.getAddress()); l.setLat(r.getLat()); l.setLng(r.getLng());
                });
    }

    @PostMapping("/buoi-hoc/{id}/huy")
    String cancel(@PathVariable Long id, @RequestParam String reason, Principal principal) {
        Account me = core.me(principal);
        Lesson l = mine(id, me);
        Core.require(l.getStatus() == LessonStatus.UPCOMING || l.getStatus() == LessonStatus.REQUESTED, "Không hủy được buổi này.");
        Core.require(!reason.isBlank(), "Vui lòng nhập lý do.");
        l.setStatus(LessonStatus.CANCELLED);
        l.setAdminNote(Core.text(me.getFullName() + " hủy: " + reason, 250));
        tellOther(l, me, me.getFullName() + " đã hủy buổi học: " + reason);
        return "redirect:/buoi-hoc/" + id;
    }

    @PostMapping("/buoi-hoc/{id}/doi-lich")
    String propose(@PathVariable Long id, @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime time,
                   Principal principal) {
        Account me = core.me(principal);
        Lesson l = mine(id, me);
        Core.require(l.getStatus() == LessonStatus.UPCOMING && l.getParent() != null, "Không đổi lịch được buổi này.");
        Core.require(time.isAfter(LocalDateTime.now()), "Giờ mới phải ở tương lai.");
        Core.require(l.getProposedAt() == null, "Đang có một đề nghị đổi lịch chờ phản hồi.");
        matching.requireFree(l.getTutor(), time, l.getMinutes(), l.getId());
        l.setProposedAt(time); l.setProposedBy(me);
        tellOther(l, me, me.getFullName() + " đề nghị đổi lịch học.");
        return "redirect:/buoi-hoc/" + id;
    }

    @PostMapping("/buoi-hoc/{id}/doi-lich/tra-loi")
    String answerProposal(@PathVariable Long id, @RequestParam boolean accept, Principal principal) {
        Account me = core.me(principal);
        Lesson l = mine(id, me);
        Core.require(l.getProposedAt() != null && l.getStatus() == LessonStatus.UPCOMING, "Không có đề nghị đổi lịch.");
        Core.own(!l.getProposedBy().getId().equals(me.getId()));
        if (accept) {
            matching.requireFree(l.getTutor(), l.getProposedAt(), l.getMinutes(), l.getId());
            l.setStartAt(l.getProposedAt());
        }
        l.setProposedAt(null); l.setProposedBy(null);
        tellOther(l, me, accept ? "Đề nghị đổi lịch đã được đồng ý." : "Đề nghị đổi lịch bị từ chối, giữ lịch cũ.");
        return "redirect:/buoi-hoc/" + id;
    }

    /** Bấm lần 1 là check-in, lần 2 là check-out. */
    @PostMapping("/buoi-hoc/{id}/diem-danh")
    String checkIn(@PathVariable Long id, @RequestParam Double lat, @RequestParam Double lng, Principal principal) {
        Account me = core.me(principal);
        Lesson l = mine(id, me);
        Core.own(isTutor(l, me));
        Core.require(Math.abs(lat) <= 90 && Math.abs(lng) <= 180, "Vị trí không hợp lệ.");
        requireInZone(l, lat, lng);
        if (l.getStatus() == LessonStatus.UPCOMING) {
            Core.require(LocalDateTime.now().isAfter(l.getStartAt().minusHours(1)), "Chỉ điểm danh được từ 1 giờ trước giờ học.");
            l.setStatus(LessonStatus.ONGOING); l.setCheckInAt(LocalDateTime.now()); l.setCheckInLat(lat); l.setCheckInLng(lng);
            l.setProposedAt(null); l.setProposedBy(null);
            tellOther(l, me, "Gia sư đã đến và bắt đầu buổi học.");
        } else {
            Core.require(l.getStatus() == LessonStatus.ONGOING, "Buổi học này không điểm danh được.");
            l.setStatus(LessonStatus.DONE); l.setCheckOutAt(LocalDateTime.now()); l.setCheckOutLat(lat); l.setCheckOutLng(lng);
            tellOther(l, me, "Buổi học đã kết thúc.");
        }
        return "redirect:/buoi-hoc/" + id;
    }

    /** Buổi học tại nhà có toạ độ thì chỉ điểm danh được trong bán kính cho phép. */
    private void requireInZone(Lesson l, double lat, double lng) {
        Double km = Matching.km(l.getLat(), l.getLng(), lat, lng);
        if (km == null) return; // học online hoặc phụ huynh chưa gắn vị trí
        int radius = core.number("CHECKIN_RADIUS_M", 100);
        long meters = Math.round(km * 1000);
        Core.require(meters <= radius, "Bạn đang cách nơi học " + (meters < 1000 ? meters + " m" : Math.round(meters / 100.0) / 10.0 + " km")
                + ", chỉ điểm danh được trong bán kính " + radius + " m. Nếu GPS bị lệch, hãy gửi khiếu nại buổi học để quản trị viên xác nhận.");
    }

    @PostMapping("/buoi-hoc/{id}/bao-cao")
    String report(@PathVariable Long id, @RequestParam String content, @RequestParam String comprehension,
                  @RequestParam String homework, @RequestParam String nextPlan,
                  @RequestParam(defaultValue = "") String focus, @RequestParam(required = false) MultipartFile photo,
                  Principal principal) {
        Account me = core.me(principal);
        Lesson l = mine(id, me);
        Core.own(isTutor(l, me));
        Core.require(canReport(l), "Đã hết hạn nộp/sửa báo cáo cho buổi này.");
        Core.require(!content.isBlank(), "Nhập nội dung đã dạy.");
        l.setReportContent(Core.text(content, 2000)); l.setComprehension(Core.text(comprehension, 1000));
        l.setHomework(Core.text(homework, 1000)); l.setNextPlan(Core.text(nextPlan, 1000));
        l.setFocus(Core.text(focus, 50));
        String file = core.saveImage(photo, true);
        if (file != null) l.setReportPhoto(file);
        if (l.getReportedAt() == null) l.setReportedAt(LocalDateTime.now());
        tellOther(l, me, "Gia sư đã gửi báo cáo buổi học.");
        return "redirect:/buoi-hoc/" + id;
    }

    @PostMapping("/buoi-hoc/{id}/xac-nhan-bao-cao")
    String confirmReport(@PathVariable Long id, Principal principal) {
        Account me = core.me(principal);
        Lesson l = mine(id, me);
        Core.own(isParent(l, me));
        Core.require(l.getReportedAt() != null, "Chưa có báo cáo.");
        l.setParentConfirmed(true);
        tellOther(l, me, "Phụ huynh đã xác nhận buổi học.");
        return "redirect:/buoi-hoc/" + id;
    }

    /** Phụ huynh đánh giá buổi học thử và chọn bước tiếp theo. */
    @PostMapping("/buoi-hoc/{id}/hoc-thu")
    String trialResult(@PathVariable Long id, @RequestParam int expertise, @RequestParam int method, @RequestParam int punctual,
                       @RequestParam int attitude, @RequestParam(defaultValue = "") String comment,
                       @RequestParam String decision, Principal principal, RedirectAttributes ra) {
        Account me = core.me(principal);
        Lesson l = mine(id, me);
        Core.own(isParent(l, me));
        Core.require(l.getType() == LessonType.TRIAL && l.getStatus() == LessonStatus.DONE, "Chỉ đánh giá được buổi học thử đã hoàn thành.");
        Core.require(l.getTrialDecision() == null, "Bạn đã gửi kết quả buổi học thử.");
        Core.require(List.of("OFFICIAL", "CHANGE", "STOP").contains(decision), "Hãy chọn bước tiếp theo.");
        for (int v : new int[]{expertise, method, punctual, attitude}) Core.require(v >= 1 && v <= 5, "Điểm từ 1 đến 5 sao.");
        l.setTrialRatings(expertise + "," + method + "," + punctual + "," + attitude);
        l.setTrialComment(Core.text(comment, 1000));
        l.setTrialDecision(decision);
        String text = switch (decision) {
            case "OFFICIAL" -> "Phụ huynh chọn học chính thức sau buổi học thử.";
            case "CHANGE" -> "Phụ huynh muốn đổi gia sư sau buổi học thử.";
            default -> "Phụ huynh dừng sau buổi học thử.";
        };
        tellOther(l, me, text);
        ra.addFlashAttribute("ok", "Đã gửi kết quả buổi học thử.");
        return "redirect:" + ("CHANGE".equals(decision) ? "/ph/yeu-cau/moi" : "/buoi-hoc/" + id);
    }

    /** Ảnh vở ghi: chỉ hai bên của buổi học và bộ phận CSKH. */
    @GetMapping("/buoi-hoc/{id}/anh")
    ResponseEntity<Resource> reportPhoto(@PathVariable Long id, Principal principal) {
        Account me = core.me(principal);
        Lesson l = lessons.findById(id).orElseThrow(Core::notFound);
        Core.own(isTutor(l, me) || isParent(l, me) || me.getAdminRole() == AdminRole.SUPER || me.getAdminRole() == AdminRole.SUPPORT);
        String name = l.getReportPhoto();
        var image = core.load(name, true);
        return ResponseEntity.ok().contentType(name.endsWith("png") ? MediaType.IMAGE_PNG : MediaType.IMAGE_JPEG)
                .header("Cache-Control", "no-store").body(image);
    }

    // ----- Tin nhắn -----

    public record ChatThread(Account other, Message last, boolean unread) {}

    @GetMapping("/tin-nhan")
    String inbox(Principal principal, Model model) {
        model.addAttribute("threads", threadsOf(core.me(principal)));
        return "messages";
    }

    private java.util.Collection<ChatThread> threadsOf(Account me) {
        Map<Long, ChatThread> threads = new LinkedHashMap<>();
        for (Message m : messages.involving(me)) {
            Account other = m.getSender().getId().equals(me.getId()) ? m.getReceiver() : m.getSender();
            boolean unread = m.getReceiver().getId().equals(me.getId()) && !m.isSeen();
            threads.merge(other.getId(), new ChatThread(other, m, unread),
                    (a, b) -> new ChatThread(a.other(), a.last(), a.unread() || b.unread()));
        }
        return threads.values();
    }

    /** Chỉ phụ huynh <-> gia sư; gia sư chỉ nhắn trước khi đã có kết nối với phụ huynh. */
    private Account partner(Account me, Long id) {
        Account other = accounts.findById(id).orElseThrow(Core::notFound);
        if (!messages.between(me, other).isEmpty()) return other;
        if (me.getRole() == Role.PARENT) {
            Core.own(other.getRole() == Role.TUTOR && tutors.findByAccount(other).map(TutorProfile::isListed).orElse(false));
        } else {
            Core.own(me.getRole() == Role.TUTOR && other.getRole() == Role.PARENT);
            TutorProfile t = tutors.findByAccount(me).orElseThrow(Core::notFound);
            boolean openClass = t.isListed() && requests.findByParentOrderByCreatedAtDesc(other).stream()
                    .anyMatch(r -> r.getStatus() == RequestStatus.OPEN)
                    && parents.findByAccount(other).map(ParentProfile::isAcceptingInvites).orElse(true);
            Core.own(openClass || invitations.findByTutorOrderByCreatedAtDesc(t).stream()
                    .anyMatch(i -> i.getRequest().getParent().getId().equals(id))
                    || lessons.findByTutorOrderByStartAtDesc(t).stream().anyMatch(l -> isParent(l, other)));
        }
        return other;
    }

    @GetMapping("/tin-nhan/{id}")
    String chat(@PathVariable Long id, Principal principal, Model model) {
        Account me = core.me(principal);
        Account other = partner(me, id);
        List<Message> list = messages.between(me, other);
        list.stream().filter(m -> m.getReceiver().getId().equals(me.getId())).forEach(m -> m.setSeen(true));
        model.addAttribute("other", other);
        model.addAttribute("threads", threadsOf(me));
        model.addAttribute("messages", list);
        return "chat";
    }

    @PostMapping("/tin-nhan/{id}")
    String send(@PathVariable Long id, @RequestParam String body, Principal principal) {
        Account me = core.me(principal);
        Account other = partner(me, id);
        if (!body.isBlank()) {
            Message m = new Message();
            m.setSender(me); m.setReceiver(other); m.setBody(Core.text(body, 2000));
            messages.save(m);
            push.send(other, "Tin nhắn mới từ " + me.getFullName(), "/tin-nhan/" + me.getId());
        }
        return "redirect:/tin-nhan/" + id;
    }

    // ----- Hỗ trợ, báo cáo vi phạm -----

    @GetMapping("/ho-tro")
    String support(Principal principal, @RequestParam(required = false) Long about,
                   @RequestParam(required = false) Long lesson, Model model) {
        model.addAttribute("tickets", tickets.findByAuthorOrderByCreatedAtDesc(core.me(principal)));
        model.addAttribute("types", TicketType.values());
        model.addAttribute("about", about == null ? null
                : accounts.findById(about).filter(a -> a.getRole() != Role.ADMIN).orElse(null));
        model.addAttribute("lessonId", lesson);
        model.addAttribute("hotline", core.setting("HOTLINE", "1900 xxxx"));
        return "support";
    }

    /** Màn báo cáo vi phạm riêng: chọn người, loại vi phạm và theo dõi 3 bước. */
    @GetMapping("/ho-tro/vi-pham")
    String violation(Principal principal, @RequestParam(required = false) Long about, Model model) {
        Account me = core.me(principal);
        Map<Long, Account> people = new LinkedHashMap<>();
        if (me.getRole() == Role.PARENT) lessons.findByParentOrderByStartAtDesc(me).forEach(l -> people.put(l.getTutor().getAccount().getId(), l.getTutor().getAccount()));
        else tutors.findByAccount(me).ifPresent(t -> lessons.findByTutorOrderByStartAtDesc(t).stream()
                .filter(l -> l.getParent() != null).forEach(l -> people.put(l.getParent().getId(), l.getParent())));
        messages.involving(me).forEach(m -> {
            Account other = m.getSender().getId().equals(me.getId()) ? m.getReceiver() : m.getSender();
            people.put(other.getId(), other);
        });
        if (about != null) accounts.findById(about).filter(a -> a.getRole() != Role.ADMIN).ifPresent(a -> people.put(a.getId(), a));
        model.addAttribute("people", people.values());
        model.addAttribute("about", about);
        model.addAttribute("kinds", List.of("Nhắn tin ngoài nền tảng", "Thu tiền ngoài quy định", "Đến muộn hoặc bỏ buổi", "Hành vi không phù hợp", "Khác"));
        model.addAttribute("reports", tickets.findByAuthorOrderByCreatedAtDesc(me).stream()
                .filter(x -> x.getType() == TicketType.VIOLATION).limit(3).toList());
        return "violation";
    }

    @PostMapping("/ho-tro")
    String createTicket(Principal principal, @RequestParam(required = false) TicketType type,
                        @RequestParam(defaultValue = "") String subject, @RequestParam(defaultValue = "") String topic,
                        @RequestParam String content, @RequestParam(required = false) Long targetId,
                        @RequestParam(required = false) Long lessonId,
                        @RequestParam(defaultValue = "false") boolean changeTutor, RedirectAttributes ra) {
        // form hỗ trợ chỉ hỏi "Vấn đề": lấy luôn làm tiêu đề, sự cố lớp học là khiếu nại
        if (subject.isBlank()) subject = topic;
        if (type == null) type = topic.equals("Sự cố lớp học") ? TicketType.DISPUTE : TicketType.SUPPORT;
        Core.require(!subject.isBlank() && !content.isBlank(), "Chọn vấn đề và nhập mô tả.");
        Account me = core.me(principal);
        Ticket t = new Ticket();
        t.setAuthor(me); t.setType(type); t.setSubject(Core.text(subject, 200)); t.setContent(Core.text(content, 2000));
        if (targetId != null) t.setTarget(accounts.findById(targetId).filter(a -> a.getRole() != Role.ADMIN).orElseThrow(Core::notFound));
        if (lessonId != null) {
            Lesson l = mine(lessonId, me);
            t.setLesson(l);
            if (t.getTarget() == null) t.setTarget(isTutor(l, me) ? l.getParent() : l.getTutor().getAccount());
        }
        t.setChangeTutor(changeTutor && me.getRole() == Role.PARENT && t.getLesson() != null);
        tickets.save(t);
        ra.addFlashAttribute("ok", "Đã gửi yêu cầu, mã theo dõi #HT-" + t.getId() + ".");
        return "redirect:/ho-tro";
    }

        /** Báo khẩn cấp: tạo phiếu ưu tiên và báo ngay cho mọi người trực. Vị trí có thì kèm, không có vẫn gửi. */
    @PostMapping("/sos")
    String sos(Principal principal, @RequestParam(required = false) Double lat, @RequestParam(required = false) Double lng,
               @RequestParam(required = false) Long lessonId, RedirectAttributes ra) {
        Account me = core.me(principal);
        Core.own(me.getRole() == Role.PARENT || me.getRole() == Role.TUTOR);
        Core.require("1".equals(core.setting("SOS_ENABLED", "0")), "Chức năng SOS đang tắt. Nếu nguy hiểm, hãy gọi 113 hoặc 115.");
        boolean pending = tickets.findByAuthorOrderByCreatedAtDesc(me).stream()
                .anyMatch(x -> x.isUrgent() && x.getStatus() == TicketStatus.NEW);
        Ticket t = new Ticket();
        t.setAuthor(me); t.setType(TicketType.SUPPORT); t.setSos(true); t.setSubject("🆘 SOS khẩn cấp: " + me.getFullName());
        t.setContent("Số đăng nhập: " + me.getUsername() + (lat != null && lng != null && Math.abs(lat) <= 90 && Math.abs(lng) <= 180
                ? ". Vị trí: https://www.google.com/maps?q=" + lat + "," + lng : ". Không lấy được vị trí."));
        if (lessonId != null) t.setLesson(mine(lessonId, me));
        if (!pending) {
            tickets.save(t);
            accounts.findByRoleOrderByCreatedAtDesc(Role.ADMIN).stream()
                    .filter(a -> !a.isLocked() && a.getAdminRole() != AdminRole.REVIEWER)
                    .forEach(a -> core.notify(a, t.getSubject(), "/admin/phieu/" + t.getId()));
        }
        ra.addFlashAttribute("ok", "Đã báo khẩn cấp cho trung tâm. Nếu đang nguy hiểm, hãy gọi ngay 113 hoặc 115.");
        return "redirect:/ho-tro";
    }

    // ----- Thông báo, tài khoản, tệp riêng tư -----

    @GetMapping("/thong-bao")
    String notices(Principal principal, @RequestParam(defaultValue = "all") String k, Model model) {
        var list = new java.util.ArrayList<>(notifications.findTop50ByAccountOrderByCreatedAtDesc(core.me(principal)));
        model.addAttribute("k", k);
        model.addAttribute("total", list.size());
        java.util.function.Predicate<String> keep = b -> {
            String s = b.toLowerCase();
            return switch (k) {
                case "match" -> s.contains("yêu cầu") || s.contains("lời mời") || s.contains("nhận lớp") || s.contains("gia sư");
                case "time" -> s.contains("lịch") || s.contains("đổi");
                case "report" -> s.contains("báo cáo");
                case "center" -> s.contains("bảo trì") || s.contains("hệ thống") || s.contains("thông báo") || s.contains("trung tâm") || s.contains("phiếu");
                default -> true;
            };
        };
        list.removeIf(n -> !keep.test(n.getBody()));
        model.addAttribute("fresh", list.stream().filter(n -> !n.isSeen()).map(Notification::getId).toList());
        model.addAttribute("notes", list);
        list.forEach(n -> n.setSeen(true));
        model.addAttribute("newNotes", 0);
        return "notifications";
    }

    @GetMapping("/tai-khoan")
    String account(Principal principal, jakarta.servlet.http.HttpSession session, Model model) {
        Account me = core.me(principal);
        if (me.getRole() == Role.ADMIN && me.getTotpSecret() == null) {
            String secret = (String) session.getAttribute("otp.setup");
            if (secret == null) session.setAttribute("otp.setup", secret = techcamp.giasu.service.Totp.newSecret());
            model.addAttribute("secret", secret);
        }
        model.addAttribute("erasurePending", !erasures.findByAccountAndStatus(me, ErasureStatus.PENDING).isEmpty());
        return "account";
    }

    /** Chủ tài khoản yêu cầu xóa dữ liệu cá nhân (Luật 91/2025/QH15): xác thực bằng mật khẩu, quản trị viên xử lý trong 72 giờ. */
    @PostMapping("/tai-khoan/xoa-du-lieu")
    String eraseRequest(Principal principal, @RequestParam String password, RedirectAttributes ra) {
        Account me = core.me(principal);
        Core.require(me.getRole() != Role.ADMIN, "Tài khoản quản trị không dùng chức năng này.");
        Core.require(encoder.matches(password, me.getPassword()), "Mật khẩu không đúng.");
        Core.require(erasures.findByAccountAndStatus(me, ErasureStatus.PENDING).isEmpty(),
                "Bạn đã gửi yêu cầu, quản trị viên sẽ xử lý trong vòng 72 giờ.");
        ErasureRequest e = new ErasureRequest();
        e.setAccount(me); e.setVerified(true);
        erasures.save(e);
        accounts.findByRoleOrderByCreatedAtDesc(Role.ADMIN).stream()
                .filter(a -> a.getAdminRole() == AdminRole.SUPER || a.getAdminRole() == AdminRole.SUPPORT)
                .forEach(a -> core.notify(a, me.getFullName() + " gửi yêu cầu xóa dữ liệu cá nhân.", "/admin/yeu-cau-xoa"));
        ra.addFlashAttribute("ok", "Đã gửi yêu cầu xóa dữ liệu. Chúng tôi sẽ xử lý trong vòng 72 giờ.");
        return "redirect:/tai-khoan";
    }

    /** Mã QR để thêm vào ứng dụng xác thực. */
    @GetMapping("/tai-khoan/2-lop/qr")
    ResponseEntity<byte[]> totpQr(Principal principal, jakarta.servlet.http.HttpSession session) throws Exception {
        String secret = (String) session.getAttribute("otp.setup");
        Core.require(secret != null, "Hãy mở trang tài khoản trước.");
        var out = new java.io.ByteArrayOutputStream();
        com.google.zxing.client.j2se.MatrixToImageWriter.writeToStream(new com.google.zxing.qrcode.QRCodeWriter().encode(
                "otpauth://totp/CoreLink:" + core.me(principal).getUsername() + "?secret=" + secret + "&issuer=CoreLink",
                com.google.zxing.BarcodeFormat.QR_CODE, 240, 240), "PNG", out);
        return ResponseEntity.ok().contentType(MediaType.IMAGE_PNG).header("Cache-Control", "no-store").body(out.toByteArray());
    }

    @PostMapping("/tai-khoan/2-lop")
    String totp(Principal principal, @RequestParam String code, @RequestParam boolean enable,
                jakarta.servlet.http.HttpSession session, RedirectAttributes ra) {
        Account me = core.me(principal);
        Core.own(me.getRole() == Role.ADMIN);
        String secret = enable ? (String) session.getAttribute("otp.setup") : me.getTotpSecret();
        Core.require(techcamp.giasu.service.Totp.matches(secret, code), "Mã không đúng, hãy kiểm tra giờ trên điện thoại.");
        me.setTotpSecret(enable ? secret : null);
        session.removeAttribute("otp.setup");
        ra.addFlashAttribute("ok", enable ? "Đã bật xác thực 2 lớp." : "Đã tắt xác thực 2 lớp.");
        return "redirect:/tai-khoan";
    }

    @GetMapping("/xac-thuc")
    String otpForm() { return "otp"; }

    @PostMapping("/xac-thuc")
    String otp(Principal principal, @RequestParam String code, jakarta.servlet.http.HttpServletRequest req, RedirectAttributes ra) {
        Account me = core.me(principal);
        String key = "otp:" + me.getUsername();
        if (guard.blocked(key, req.getRemoteAddr())) {
            req.getSession().invalidate();
            return "redirect:/login?wait";
        }
        if (!techcamp.giasu.service.Totp.matches(me.getTotpSecret(), code)) {
            guard.failed(key, req.getRemoteAddr());
            ra.addFlashAttribute("error", "Mã không đúng.");
            return "redirect:/xac-thuc";
        }
        guard.succeeded(key, req.getRemoteAddr());
        req.getSession().removeAttribute(techcamp.giasu.config.SecurityConfig.OTP_PENDING);
        return "redirect:/admin";
    }

    @PostMapping("/tai-khoan/mat-khau")
    String password(Principal principal, @RequestParam String current, @RequestParam String next, RedirectAttributes ra) {
        Account me = core.me(principal);
        Core.require(encoder.matches(current, me.getPassword()), "Mật khẩu hiện tại không đúng.");
        Core.require(next.length() >= 8 && next.length() <= 60, "Mật khẩu mới từ 8 đến 60 ký tự.");
        me.setPassword(encoder.encode(next));
        ra.addFlashAttribute("ok", "Đã đổi mật khẩu.");
        return "redirect:/tai-khoan";
    }

    /** Ảnh CCCD và bằng cấp: chỉ chính gia sư, người duyệt hồ sơ và super admin. */
    @GetMapping("/tep/{name}")
    ResponseEntity<Resource> privateFile(@PathVariable String name, Principal principal) {
        Account me = core.me(principal);
        boolean reviewer = me.getAdminRole() == AdminRole.SUPER || me.getAdminRole() == AdminRole.REVIEWER;
        boolean owner = tutors.findByAccount(me).map(t -> name.equals(t.getIdFront()) || name.equals(t.getIdBack())
                || name.equals(t.getPortrait()) || certificates.findByTutor(t).stream().anyMatch(c -> name.equals(c.getFile()))).orElse(false);
        Core.own(reviewer || owner);
        return ResponseEntity.ok().contentType(name.endsWith("png") ? MediaType.IMAGE_PNG : MediaType.IMAGE_JPEG)
                .header("Cache-Control", "no-store").body(core.load(name, true));
    }
}
