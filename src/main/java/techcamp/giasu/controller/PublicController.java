package techcamp.giasu.controller;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.qrcode.QRCodeWriter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.ByteArrayOutputStream;
import java.security.Principal;
import java.time.Instant;
import java.util.Comparator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import techcamp.giasu.config.SecurityConfig;
import techcamp.giasu.model.*;
import techcamp.giasu.model.Types.*;
import techcamp.giasu.repo.Repos.*;
import techcamp.giasu.service.Core;
import techcamp.giasu.service.Matching;

@Controller
public class PublicController {
    private final Accounts accounts;
    private final Parents parents;
    private final Tutors tutors;
    private final Certificates certificates;
    private final Reviews reviews;
    private final Requests requests;
    private final Core core;
    private final Tickets tickets;
    private final PasswordEncoder encoder;

    public PublicController(Tickets tickets, Accounts accounts, Parents parents, Tutors tutors, Certificates certificates,
                            Reviews reviews, Requests requests, Core core, PasswordEncoder encoder) {
        this.tickets = tickets; this.accounts = accounts; this.parents = parents; this.tutors = tutors; this.certificates = certificates;
        this.reviews = reviews; this.requests = requests; this.core = core; this.encoder = encoder;
    }

    @GetMapping("/")
    String home(Principal principal, Model model) {
        if (principal == null) {
            model.addAttribute("landing", true);
            return "home";
        }
        return switch (core.me(principal).getRole()) {
            case PARENT -> "redirect:/ph";
            case TUTOR -> "redirect:/gs";
            case ADMIN -> "redirect:/admin";
        };
    }

    @GetMapping("/login")
    String login() { return "login"; }

    @GetMapping("/dang-ky")
    String registerForm() { return "register"; }

    @PostMapping("/dang-ky")
    @Transactional
    String register(@RequestParam String fullName, @RequestParam String username, @RequestParam String password,
                    @RequestParam String role, @RequestParam(defaultValue = "false") boolean agree, RedirectAttributes ra) {
        username = username.replaceAll("\\s", "");
        Core.require(!fullName.isBlank() && fullName.length() <= 80, "Vui lòng nhập họ tên.");
        Core.require(username.matches("0\\d{9}"), "Số điện thoại gồm 10 chữ số, bắt đầu bằng 0.");
        Core.require(password.length() >= 8 && password.length() <= 60, "Mật khẩu từ 8 đến 60 ký tự.");
        Core.require(agree, "Bạn cần đồng ý điều khoản sử dụng.");
        Core.require(accounts.findByUsername(username).isEmpty(), "Số điện thoại đã được đăng ký.");
        Account a = new Account();
        a.setFullName(fullName.strip()); a.setUsername(username); a.setPassword(encoder.encode(password));
        a.setRole("TUTOR".equals(role) ? Role.TUTOR : Role.PARENT);
        accounts.save(a);
        if (a.getRole() == Role.TUTOR) {
            TutorProfile t = new TutorProfile();
            t.setAccount(a);
            tutors.save(t);
        } else {
            ParentProfile p = new ParentProfile();
            p.setAccount(a);
            parents.save(p);
        }
        ra.addFlashAttribute("ok", "Đăng ký thành công, mời bạn đăng nhập.");
        return "redirect:/login";
    }

    // ----- Quên mật khẩu -----

    @GetMapping("/quen-mat-khau")
    String forgotForm() { return "forgot"; }

    /** Tạo phiếu để CSKH xác minh. Luôn trả cùng một câu để không lộ số nào đã đăng ký. */
    @PostMapping("/quen-mat-khau")
    @Transactional
    String forgot(@RequestParam String username, RedirectAttributes ra) {
        accounts.findByUsername(username.replaceAll("\\s", "")).filter(a -> a.getRole() != Role.ADMIN).ifPresent(a -> {
            boolean waiting = tickets.findByAuthorOrderByCreatedAtDesc(a).stream()
                    .anyMatch(x -> RESET.equals(x.getSubject()) && x.getStatus() != TicketStatus.DONE);
            if (waiting) return;
            Ticket x = new Ticket();
            x.setAuthor(a); x.setType(TicketType.SUPPORT); x.setSubject(RESET);
            x.setContent("Gọi số đã đăng ký để xác minh chủ tài khoản trước khi đặt lại mật khẩu.");
            tickets.save(x);
        });
        ra.addFlashAttribute("ok", "Đã nhận yêu cầu. Nếu số này đã đăng ký, nhân viên sẽ liên hệ lại.");
        return "redirect:/quen-mat-khau";
    }

    private static final String RESET = "Yêu cầu đặt lại mật khẩu";

    // ----- Danh sách & hồ sơ gia sư -----

    @GetMapping("/gia-su")
    String tutorList(@RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "") String subject,
                     @RequestParam(defaultValue = "") String grade, @RequestParam(defaultValue = "") String area,
                     @RequestParam(defaultValue = "0") long maxFee, @RequestParam(defaultValue = "0") int minYears,
                     @RequestParam(defaultValue = "false") boolean verified, Model model) {
        String key = q.strip().toLowerCase();
        model.addAttribute("tutors", tutors.findAll().stream()
                .filter(TutorProfile::isListed)
                .filter(t -> Matching.contains(t.getSubjects(), subject) && Matching.contains(t.getGrades(), grade))
                .filter(t -> area.isEmpty() || area.equals(t.getArea()))
                .filter(t -> maxFee <= 0 || t.getFee() <= maxFee)
                .filter(t -> t.getExperienceYears() >= minYears)
                .filter(t -> !verified || t.isVerified())
                .filter(t -> key.isEmpty() || (t.getAccount().getFullName() + " " + t.getSubjects() + " " + t.getBio()).toLowerCase().contains(key))
                .sorted(Comparator.comparing((TutorProfile t) -> !t.isVerified()).thenComparing(t -> -t.getExperienceYears()))
                .toList());
        model.addAttribute("subjects", core.names(CatalogType.SUBJECT));
        model.addAttribute("grades", core.names(CatalogType.GRADE));
        model.addAttribute("areas", core.names(CatalogType.AREA));
        model.addAllAttributes(Map.of("q", q, "subject", subject, "grade", grade, "area", area,
                "maxFee", maxFee, "minYears", minYears, "verified", verified));
        return "tutors";
    }

    @GetMapping("/gia-su/{id}")
    String tutorProfile(@PathVariable Long id, Principal principal, Model model) {
        TutorProfile t = visible(id, principal);
        model.addAttribute("t", t);
        model.addAttribute("certs", certificates.findByTutor(t).stream().filter(c -> c.getStatus() == Approval.APPROVED).toList());
        var list = reviews.findByTutorAndHiddenFalseOrderByCreatedAtDesc(t);
        model.addAttribute("reviews", list);
        model.addAttribute("rating", list.stream().mapToInt(Review::getStars).average().orElse(0));
        model.addAttribute("indexable", t.isListed() && t.isPublicOnGoogle());
        model.addAttribute("url", profileUrl(id));
        if (principal != null && core.me(principal).getRole() == Role.PARENT)
            model.addAttribute("myRequests", requests.findByParentOrderByCreatedAtDesc(core.me(principal)).stream()
                    .filter(r -> r.getStatus() == RequestStatus.OPEN).toList());
        return "tutor";
    }

    @GetMapping("/gia-su/{id}/danh-thiep")
    String card(@PathVariable Long id, Principal principal, Model model) {
        model.addAttribute("t", visible(id, principal));
        model.addAttribute("url", profileUrl(id));
        return "card";
    }

    /** Hồ sơ chưa duyệt chỉ chính chủ và quản trị viên xem được. */
    private TutorProfile visible(Long id, Principal principal) {
        TutorProfile t = tutors.findById(id).orElseThrow(Core::notFound);
        if (!t.isListed()) {
            Core.own(principal != null);
            Account me = core.me(principal);
            Core.own(me.getRole() == Role.ADMIN || me.getId().equals(t.getAccount().getId()));
        }
        return t;
    }

    private static String profileUrl(Long id) {
        return ServletUriComponentsBuilder.fromCurrentContextPath().path("/gia-su/" + id).toUriString();
    }

    @GetMapping("/qr/ho-so/{id}")
    ResponseEntity<byte[]> profileQr(@PathVariable Long id) throws Exception {
        return png(profileUrl(id));
    }

    private static ResponseEntity<byte[]> png(String content) throws Exception {
        var out = new ByteArrayOutputStream();
        MatrixToImageWriter.writeToStream(new QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, 260, 260), "PNG", out);
        return ResponseEntity.ok().contentType(MediaType.IMAGE_PNG).body(out.toByteArray());
    }

    @GetMapping("/anh/{name}")
    ResponseEntity<Resource> publicImage(@PathVariable String name) {
        var path = core.file(name, false);
        return ResponseEntity.ok().contentType(name.endsWith("png") ? MediaType.IMAGE_PNG : MediaType.IMAGE_JPEG)
                .body(new FileSystemResource(path));
    }

    // ----- Pháp lý & trợ giúp -----

    @GetMapping("/phap-ly/{page}")
    String legal(@PathVariable String page, Model model) {
        String[] info = switch (page) {
            case "dieu-khoan" -> new String[]{"Điều khoản sử dụng", "LEGAL_TERMS"};
            case "bao-mat" -> new String[]{"Chính sách bảo mật", "LEGAL_PRIVACY"};
            case "thong-tin" -> new String[]{"Thông tin pháp lý", "LEGAL_INFO"};
            default -> throw Core.notFound();
        };
        model.addAttribute("title", info[0]);
        model.addAttribute("content", core.setting(info[1], "Đang cập nhật."));
        return "legal";
    }

    @GetMapping("/tro-giup")
    String help() { return "help"; }

    // ----- Đăng nhập máy tính bằng mã QR -----

    private static final class QrTicket {
        final Instant expires = Instant.now().plusSeconds(120);
        volatile String username;
    }

    private final Map<String, QrTicket> qrTickets = new ConcurrentHashMap<>();

    private QrTicket live(String token) {
        qrTickets.values().removeIf(t -> t.expires.isBefore(Instant.now()));
        return token == null ? null : qrTickets.get(token);
    }

    @GetMapping("/qr-login")
    String qrLogin(HttpSession session) {
        live(null);
        Core.require(qrTickets.size() < 1000, "Hệ thống đang bận, thử lại sau.");
        String token = UUID.randomUUID().toString();
        qrTickets.put(token, new QrTicket());
        session.setAttribute("qrToken", token);
        return "qr-login";
    }

    @GetMapping("/qr-login/anh")
    ResponseEntity<byte[]> qrImage(HttpSession session) throws Exception {
        String token = (String) session.getAttribute("qrToken");
        Core.own(live(token) != null);
        return png(ServletUriComponentsBuilder.fromCurrentContextPath().path("/qr-xac-nhan").queryParam("t", token).toUriString());
    }

    /** Chỉ phiên đã tạo mã mới được đăng nhập sau khi điện thoại xác nhận. */
    @GetMapping("/qr-login/trang-thai")
    @ResponseBody
    Map<String, String> qrStatus(HttpServletRequest req, HttpServletResponse res) {
        HttpSession session = req.getSession();
        String token = (String) session.getAttribute("qrToken");
        QrTicket ticket = live(token);
        if (ticket == null) return Map.of("state", "expired");
        if (ticket.username == null) return Map.of("state", "waiting");
        qrTickets.remove(token);
        Account a = accounts.findByUsername(ticket.username).orElse(null);
        if (a == null || a.isLocked()) return Map.of("state", "expired");
        var context = SecurityContextHolder.createEmptyContext();
        var user = SecurityConfig.toUser(a);
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(user, null, user.getAuthorities()));
        req.changeSessionId();
        new HttpSessionSecurityContextRepository().saveContext(context, req, res);
        return Map.of("state", "ok");
    }

    @GetMapping("/qr-xac-nhan")
    String qrConfirm(@RequestParam("t") String token, Model model) {
        model.addAttribute("token", token);
        model.addAttribute("valid", live(token) != null);
        return "qr-confirm";
    }

    @PostMapping("/qr-xac-nhan")
    String qrApprove(@RequestParam("t") String token, Principal principal, RedirectAttributes ra) {
        QrTicket ticket = live(token);
        Core.require(ticket != null, "Mã QR đã hết hạn.");
        ticket.username = principal.getName();
        ra.addFlashAttribute("ok", "Đã xác nhận đăng nhập trên máy tính.");
        return "redirect:/";
    }
}
