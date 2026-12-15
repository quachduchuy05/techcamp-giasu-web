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

    public Advice(Accounts accounts, Notifications notifications, Messages messages, Settings settings) {
        this.accounts = accounts; this.notifications = notifications; this.messages = messages; this.settings = settings;
    }

    @ModelAttribute
    void common(Principal principal, HttpServletRequest request, org.springframework.ui.Model model) {
        model.addAttribute("path", request.getRequestURI().substring(request.getContextPath().length()));
        if (principal == null) return;
        Account me = accounts.findByUsername(principal.getName()).orElse(null);
        if (me == null) return;
        model.addAttribute("me", me);
        model.addAttribute("sosOn", settings.findByCode("SOS_ENABLED").map(x -> "1".equals(x.getContent())).orElse(false));
        model.addAttribute("newNotes", notifications.countByAccountAndSeenFalse(me));
        model.addAttribute("newMessages", messages.countByReceiverAndSeenFalse(me));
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
