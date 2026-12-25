package techcamp.giasu.config;

import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.security.Principal;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.support.RequestContextUtils;
import techcamp.giasu.model.Account;
import techcamp.giasu.repo.Repos.*;
import techcamp.giasu.service.BizException;

@ControllerAdvice
public class Advice {
    private final Accounts accounts;
    private final Notifications notifications;
    private final Messages messages;
    private final Settings settings;
    private final Tutors tutors;
    private final Certificates certificates;
    private final Requests requests;
    private final Tickets tickets;
    private final ProfileChanges changes;
    private final ErasureRequests erasures;
    private final Parents parents;
    private final techcamp.giasu.service.Core core;

    public Advice(Accounts accounts, Notifications notifications, Messages messages, Settings settings,
                  Tutors tutors, Certificates certificates, Requests requests, Tickets tickets,
                  ProfileChanges changes, ErasureRequests erasures, Parents parents, techcamp.giasu.service.Core core) {
        this.core = core; this.parents = parents; this.changes = changes; this.erasures = erasures;
        this.accounts = accounts; this.notifications = notifications; this.messages = messages; this.settings = settings;
        this.tutors = tutors; this.certificates = certificates; this.requests = requests; this.tickets = tickets;
    }

    /** Tiêu đề và mô tả ngắn của từng trang admin (khung giao diện dùng chung). */
    private static final java.util.LinkedHashMap<String, String[]> ADMIN_TITLES = new java.util.LinkedHashMap<>();
    static {
        ADMIN_TITLES.put("/admin/duyet", new String[]{"Hàng chờ hồ sơ ứng tuyển", "Thẩm định danh tính và chuyên môn gia sư"});
        ADMIN_TITLES.put("/admin/lich-moi-gap", new String[]{"Lịch mời gặp", "Tuần này tại văn phòng CoreLink"});
        ADMIN_TITLES.put("/admin/thay-doi-ho-so", new String[]{"Thay đổi hồ sơ", "Hồ sơ gia sư đã kích hoạt"});
        ADMIN_TITLES.put("/admin/yeu-cau-xoa", new String[]{"Yêu cầu xóa dữ liệu", "Luật 91/2025/QH15"});
        ADMIN_TITLES.put("/admin/yeu-cau", new String[]{"Điều phối ghép lớp", "Yêu cầu của phụ huynh đang chờ ghép"});
        ADMIN_TITLES.put("/admin/lop", new String[]{"Lớp & buổi học", "Theo dõi các lớp đang chạy"});
        ADMIN_TITLES.put("/admin/buoi-hoc", new String[]{"Lớp & buổi học", "Theo dõi các buổi học"});
        ADMIN_TITLES.put("/admin/giao-trinh", new String[]{"Giáo trình & tiến độ", "Giáo trình chuẩn, cam kết của gia sư và tiến độ từng lớp"});
        ADMIN_TITLES.put("/admin/chat-luong", new String[]{"Chất lượng gia sư", "Gia sư chạm ngưỡng cần xem xét"});
        ADMIN_TITLES.put("/admin/phieu", new String[]{"Hỗ trợ", "Khiếu nại · Vi phạm · Phiếu · SOS"});
        ADMIN_TITLES.put("/admin/danh-gia", new String[]{"Kiểm duyệt đánh giá", "Giữ hệ thống đánh giá công bằng"});
        ADMIN_TITLES.put("/admin/nguoi-dung", new String[]{"Tài khoản", "Phụ huynh · Học sinh · Gia sư"});
        ADMIN_TITLES.put("/admin/quan-tri-vien", new String[]{"Quản trị viên", "Tạo, sửa, khóa tài khoản và gán vai trò"});
        ADMIN_TITLES.put("/admin/phap-ly", new String[]{"Nội dung pháp lý", "Có số phiên bản và ngày hiệu lực"});
        ADMIN_TITLES.put("/admin/cau-hinh", new String[]{"Quy tắc vận hành", "Cấu hình không cần sửa code"});
        ADMIN_TITLES.put("/admin/danh-muc", new String[]{"Danh mục", "Dùng chung toàn hệ thống"});
        ADMIN_TITLES.put("/admin/thong-ke", new String[]{"Thống kê", "Chất lượng gia sư và tuyển dụng"});
        ADMIN_TITLES.put("/admin/bao-cao", new String[]{"Báo cáo", "Báo cáo để in hoặc lưu PDF"});
        ADMIN_TITLES.put("/admin/nhat-ky", new String[]{"Nhật ký thao tác", "Truy vết ai đã làm gì"});
        ADMIN_TITLES.put("/admin/thong-bao", new String[]{"Thông báo", "Gửi tới phụ huynh hoặc gia sư"});
        ADMIN_TITLES.put("/admin/cau-hoi", new String[]{"Hạng & bài kiểm tra", "Cơ sở học phí theo hạng"});
        ADMIN_TITLES.put("/admin/them", new String[]{"Thêm", "Các mục quản trị khác"});
        ADMIN_TITLES.put("/tai-khoan", new String[]{"Tài khoản của tôi", "Đổi mật khẩu và bảo mật"});
    }

    @ModelAttribute
    void common(Principal principal, HttpServletRequest request, org.springframework.ui.Model model) {
        model.addAttribute("path", request.getRequestURI().substring(request.getContextPath().length()));
        if (principal == null) return;
        Account me = core.find(principal.getName());
        if (me == null) return;
        model.addAttribute("me", me);
        model.addAttribute("sosOn", "1".equals(core.setting("SOS_ENABLED", "0")));
        model.addAttribute("newNotes", notifications.countByAccountAndSeenFalse(me));
        model.addAttribute("newMessages", messages.countByReceiverAndSeenFalse(me));
        if (me.getRole() == techcamp.giasu.model.Types.Role.PARENT) {
            // chip khu vực và số yêu cầu đang mở trên thanh menu
            var profile = techcamp.giasu.service.Core.perRequest("core.parent:" + me.getUsername(), () -> parents.findByAccount(me).orElse(null));
            model.addAttribute("myArea", profile == null ? null : profile.getArea());
            model.addAttribute("openRequests", requests.findByParentOrderByCreatedAtDesc(me).stream()
                    .filter(r -> r.getStatus() == techcamp.giasu.model.Types.RequestStatus.OPEN).count());
        }
        if (me.getRole() == techcamp.giasu.model.Types.Role.TUTOR) {
            // nhãn "Sẵn sàng nhận lớp" trên header đúng ở mọi trang, không phụ thuộc trang có nạp hồ sơ hay không
            tutors.findByAccount(me).ifPresent(t -> {
                model.addAttribute("myTutorId", t.getId());
                model.addAttribute("tutorReady", t.isAvailable());
                model.addAttribute("tutorSuspended", t.isSuspended());
                model.addAttribute("suspendReason", t.getSuspendReason());
                model.addAttribute("suspendKeep", t.canKeepTeaching());
            });
        }
        if (me.getRole() == techcamp.giasu.model.Types.Role.ADMIN) adminShell(me, model, (String) model.getAttribute("path"));
    }

    private void adminShell(Account me, org.springframework.ui.Model model, String path) {
        var pendingCert = certificates.findByStatus(techcamp.giasu.model.Types.Approval.PENDING).stream()
                .map(c -> c.getTutor().getId()).collect(java.util.stream.Collectors.toSet());
        // hàng chờ: hồ sơ đang chờ quản trị viên xử lý (không tính hồ sơ đang chờ gia sư bổ sung)
        long review = tutors.findAll().stream().filter(t -> {
            var st = techcamp.giasu.service.ReviewFlow.stage(t, pendingCert.contains(t.getId()));
            return st != null && st.isOpen() && st != techcamp.giasu.model.Types.ReviewStage.SUPPLEMENT;
        }).count();
        var changeIds = new java.util.HashSet<Long>();
        changes.findByStatusOrderByCreatedAtDesc(techcamp.giasu.model.Types.ChangeStatus.PENDING).forEach(c -> changeIds.add(c.getTutor().getId()));
        pendingCert.forEach(id -> tutors.findById(id).filter(t -> t.getProfileStatus() == techcamp.giasu.model.Types.Approval.APPROVED).ifPresent(t -> changeIds.add(t.getId())));
        tutors.findAll().stream().filter(t -> t.getProfileStatus() == techcamp.giasu.model.Types.Approval.APPROVED
                && t.getIdentityStatus() == techcamp.giasu.model.Types.Approval.PENDING).forEach(t -> changeIds.add(t.getId()));
        model.addAttribute("badgeChanges", (long) changeIds.size());
        model.addAttribute("badgeErasure", erasures.findAllByOrderByCreatedAtDesc().stream().filter(e -> e.getStatus() == techcamp.giasu.model.Types.ErasureStatus.PENDING).count());
        long match = requests.findByStatusOrderByCreatedAtDesc(techcamp.giasu.model.Types.RequestStatus.OPEN).size();
        long support = tickets.findAll().stream().filter(x -> x.getStatus() != techcamp.giasu.model.Types.TicketStatus.DONE).count();
        model.addAttribute("badgeReview", review);
        model.addAttribute("badgeMatch", match);
        model.addAttribute("badgeSupport", support);
        String key = ADMIN_TITLES.keySet().stream().filter(k -> path.equals(k) || path.startsWith(k + "/")).findFirst().orElse(null);
        if (path.equals("/admin")) {
            int h = java.time.LocalTime.now().getHour();
            model.addAttribute("admTitle", "Bảng điều khiển");
            model.addAttribute("admSub", "Chào " + (h < 12 ? "buổi sáng" : h < 18 ? "buổi chiều" : "buổi tối") + " " + me.getFullName()
                    + " · " + java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")));
        } else if (key != null) {
            model.addAttribute("admTitle", ADMIN_TITLES.get(key)[0]);
            model.addAttribute("admSub", ADMIN_TITLES.get(key)[1]);
        } else {
            model.addAttribute("admTitle", "Quản trị CoreLink");
        }
    }

    @ExceptionHandler(BizException.class)
    String business(BizException e, HttpServletRequest req) { return back(req, e.getMessage()); }

    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    String conflict(HttpServletRequest req) { return back(req, "Dữ liệu vừa được người khác cập nhật, vui lòng thử lại."); }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    String tooLarge(HttpServletRequest req) { return back(req, "Ảnh quá lớn (tối đa 5MB mỗi ảnh)."); }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    String badInput(HttpServletRequest req) { return back(req, "Dữ liệu nhập không hợp lệ."); }

    /** Quay lại trang trước (chỉ lấy phần đường dẫn để tránh chuyển hướng ra ngoài). */
    private String back(HttpServletRequest req, String message) {
        RequestContextUtils.getOutputFlashMap(req).put("error", message);
        String path = "/";
        try {
            String ref = req.getHeader("Referer");
            if (ref != null) {
                URI u = URI.create(ref);
                if (u.getRawPath() != null && u.getRawPath().matches("/(?!/).*"))
                    path = u.getRawPath() + (u.getRawQuery() != null ? "?" + u.getRawQuery() : "");
            }
        } catch (IllegalArgumentException ignored) { }
        return "redirect:" + path;
    }
}
