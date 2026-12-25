package techcamp.giasu.controller;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.qrcode.QRCodeWriter;
import java.io.ByteArrayOutputStream;
import java.security.Principal;
import java.util.Comparator;
import java.util.Map;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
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
import techcamp.giasu.service.Core;
import techcamp.giasu.service.Matching;
import techcamp.giasu.service.PublicUrl;
import techcamp.giasu.service.TutorSearch;
import techcamp.giasu.service.LearnerService;

@Controller
public class PublicController {
    private final Accounts accounts;
    private final Parents parents;
    private final Tutors tutors;
    private final Certificates certificates;
    private final Reviews reviews;
    private final Requests requests;
    private final Core core;
    private final PublicUrl links;
    private final Tickets tickets;
    private final PasswordEncoder encoder;

    private final Settings settings;
    private final TutorSearch search;
    private final LearnerService learnerService;
    private final techcamp.giasu.service.LegalDocuments legalDocuments;
    private final techcamp.giasu.service.Verification verification;

    private final Lessons lessons;

    public PublicController(PublicUrl links, Tickets tickets, Accounts accounts, Parents parents, Tutors tutors, Certificates certificates,
                            Reviews reviews, Requests requests, Core core, PasswordEncoder encoder, Settings settings, TutorSearch search, LearnerService learnerService,
                            techcamp.giasu.service.LegalDocuments legalDocuments, techcamp.giasu.service.Verification verification, Lessons lessons) {
        this.lessons = lessons;
        this.verification = verification; this.legalDocuments = legalDocuments;
        this.search = search; this.learnerService = learnerService;
        this.links = links; this.tickets = tickets; this.accounts = accounts; this.parents = parents; this.tutors = tutors; this.certificates = certificates;
        this.settings = settings; this.reviews = reviews; this.requests = requests; this.core = core; this.encoder = encoder;
    }

        private static String initials(String name) {
        String[] words = name.strip().split("\\s+");
        String last = words[words.length - 1], first = words.length > 1 ? words[words.length - 2] : "";
        return ((first.isEmpty() ? "" : first.substring(0, 1)) + last.substring(0, 1)).toUpperCase();
    }

    @GetMapping("/")
    String home(Principal principal, Model model) {
                if (principal == null) {
            model.addAttribute("landing", true);
            var verified = tutors.findAll().stream().filter(t -> t.isListed() && t.isVerified()).toList();
            model.addAttribute("verified", verified.size());
            // bong bóng trên radar: chữ cái đầu tên gia sư thật, thiếu thì dùng biểu tượng
            var bubbles = new java.util.ArrayList<String>(verified.stream().limit(6).map(t -> initials(t.getAccount().getFullName())).toList());
            while (bubbles.size() < 6) bubbles.add("🎓");
            model.addAttribute("bubbles", bubbles);
            return "home";
        }
        return switch (core.me(principal).getRole()) {
            case PARENT -> "redirect:/ph";
            case TUTOR -> "redirect:/gs";
            case ADMIN -> "redirect:/admin";
        };
    }

    /** Menu "Tìm gia sư" ở trang chủ: mỗi vai trò đi đúng chỗ, không bị lỗi 403. */
    @GetMapping("/quet")
    String scanEntry(Principal principal, jakarta.servlet.http.HttpSession session) {
        if (principal == null) {
            session.setAttribute("QUET_SAU_DANG_NHAP", true);
            return "redirect:/login";
        }
        return switch (core.me(principal).getRole()) {
            case PARENT -> "redirect:/ph/quet";
            case TUTOR -> "redirect:/gs/tim-lop";
            case ADMIN -> core.me(principal).getAdminRole() == AdminRole.REVIEWER ? "redirect:/admin/duyet" : "redirect:/admin/yeu-cau";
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
                     @RequestParam(defaultValue = "false") boolean verified,
                     @RequestParam(defaultValue = "") String program, @RequestParam(defaultValue = "") String building,
                     @RequestParam(defaultValue = "false") boolean trial,
                     @RequestParam(required = false) Double lat, @RequestParam(required = false) Double lng,
                     @RequestParam(defaultValue = "0") int radius, @RequestParam(defaultValue = "distance") String sort,
                     Principal principal, Model model) {
        Matching.requireCoordinates(lat, lng);
        if (lat == null && principal != null) {
            var p = parents.findByAccount(core.me(principal)).orElse(null);
            if (p != null) { lat = p.getLat(); lng = p.getLng(); }
        }
        var found = search.search(new TutorSearch.Filter(q, subject, grade, area, program, building, maxFee, minYears,
                verified, trial, false, lat, lng, radius, sort));
        model.addAttribute("tutors", found.stream().map(TutorSearch.Result::tutor).toList());
        model.addAttribute("results", found);
        model.addAttribute("myArea", principal == null ? null : parents.findByAccount(core.me(principal)).map(p -> p.getArea()).orElse(null));
        model.addAttribute("lat", lat); model.addAttribute("lng", lng); model.addAttribute("radius", radius); model.addAttribute("sort", sort);
        model.addAttribute("subjects", core.names(CatalogType.SUBJECT));
        model.addAttribute("grades", core.names(CatalogType.GRADE));
        model.addAttribute("areas", core.names(CatalogType.AREA));
        model.addAttribute("programs", core.names(CatalogType.PROGRAM));
        model.addAttribute("buildings", core.names(CatalogType.BUILDING));
        model.addAllAttributes(Map.of("program", program, "building", building, "trial", trial));
        var distanceLabels = new java.util.HashMap<Long, String>();
        found.stream().filter(r -> r.distance() != null).forEach(r -> distanceLabels.put(r.tutor().getId(), "khoảng " + Math.round(r.distance() * 10) / 10.0 + " km"));
        model.addAttribute("distances", distanceLabels);
        model.addAllAttributes(Map.of("q", q, "subject", subject, "grade", grade, "area", area,
                "maxFee", maxFee, "minYears", minYears, "verified", verified));
        return "tutors";
    }

        /** Khoảng cách tới từng gia sư, tính từ vị trí gửi lên hoặc yêu cầu gần nhất của phụ huynh có gắn vị trí. */
    private Map<Long, String> distances(Double lat, Double lng, Principal principal) {
        if ((lat == null || lng == null) && principal != null) {
            var last = requests.findByParentOrderByCreatedAtDesc(core.me(principal)).stream().filter(r -> r.getLat() != null).findFirst();
            if (last.isPresent()) { lat = last.get().getLat(); lng = last.get().getLng(); }
        }
        var map = new java.util.HashMap<Long, String>();
        for (TutorProfile t : tutors.findAll()) {
            Double km = t.getLat() == null ? null : Matching.km(lat, lng, Math.round(t.getLat() * 300) / 300.0, Math.round(t.getLng() * 300) / 300.0);
            if (km != null) map.put(t.getId(), km < 1 ? "khoảng " + Math.max(1, Math.round(km * 10)) * 100 + " m" : "khoảng " + Math.round(km * 10) / 10.0 + " km");
        }
        return map;
    }

    @GetMapping("/gia-su/{id}")
    String tutorProfile(@PathVariable Long id, Principal principal, Model model) {
        TutorProfile t = visible(id, principal);
        model.addAttribute("t", t);
        model.addAttribute("certs", certificates.findByTutor(t).stream().filter(c -> c.getStatus() == Approval.APPROVED).toList());
        var list = reviews.findByTutorAndHiddenFalseOrderByCreatedAtDesc(t);
        model.addAttribute("reviews", list);
        var layers = verification.layers(t);
        model.addAttribute("layers", layers);
        model.addAttribute("layerDone", verification.doneCount(layers));
        model.addAttribute("rating", list.stream().mapToInt(Review::getStars).average().orElse(0));
        model.addAttribute("indexable", t.isListed() && t.isPublicOnGoogle());
        model.addAttribute("url", profileUrl(id));
        if (principal != null && core.me(principal).getRole() == Role.PARENT) {
            model.addAttribute("learners", learnerService.list(core.me(principal)));
            model.addAttribute("myRequests", requests.findByParentOrderByCreatedAtDesc(core.me(principal)).stream()
                    .filter(r -> r.getStatus() == RequestStatus.OPEN).toList());
        }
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
            // gia sư đang đình chỉ nhưng còn dạy lớp cũ: phụ huynh của các lớp đó vẫn xem được hồ sơ
            boolean ownClass = t.isSuspended() && t.canKeepTeaching() && me.getRole() == Role.PARENT
                    && lessons.findByParentOrderByStartAtDesc(me).stream().anyMatch(l -> l.getTutor().getId().equals(t.getId()));
            Core.own(me.getRole() == Role.ADMIN || me.getId().equals(t.getAccount().getId()) || ownClass);
        }
        return t;
    }

    private String profileUrl(Long id) {
        return links.of("/gia-su/" + id);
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
        var image = core.load(name, false);
        // tên tệp là mã ngẫu nhiên, ảnh mới luôn có tên mới nên cho trình duyệt và CDN giữ lâu
        return ResponseEntity.ok().contentType(name.endsWith("png") ? MediaType.IMAGE_PNG : MediaType.IMAGE_JPEG)
                .cacheControl(org.springframework.http.CacheControl.maxAge(java.time.Duration.ofDays(30)).cachePublic())
                .body(image);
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
        model.addAttribute("legalTitle", info[0]);
        model.addAttribute("page", page);
        model.addAttribute("office", core.setting("OFFICE_ADDRESS", "Văn phòng CoreLink"));
        model.addAttribute("legalEmail", core.setting("LEGAL_EMAIL", "legal@corelink.vn"));
        var document = settings.findByCode(info[1]).map(legalDocuments::effective).orElse(null);
        model.addAttribute("legalText", document == null ? "Đang cập nhật." : document.content());
        model.addAttribute("legal", document);
        return "legal";
    }

    @GetMapping("/tro-giup")
    String help(Model model) {
        for (String key : new String[]{"PHONE", "ZALO", "EMAIL"}) model.addAttribute("support" + key, core.setting("SUPPORT_" + key, ""));
        return "help";
    }
}
