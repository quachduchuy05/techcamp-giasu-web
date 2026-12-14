package techcamp.giasu.config;

import java.time.LocalDateTime;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import techcamp.giasu.model.LoginFailure;
import techcamp.giasu.repo.Repos.LoginFailures;

/**
 * Chặn dò mật khẩu: sai 5 lần cho một tài khoản, hoặc 20 lần cho mọi tài khoản từ cùng một máy,
 * thì khóa 15 phút. Đếm theo máy để người ngoài không cố tình khóa được tài khoản của người khác.
 * Lưu trong cơ sở dữ liệu để nhiều máy chủ dùng chung và không mất khi khởi động lại.
 */
@Component
public class LoginGuard {
    static final int PER_ACCOUNT = 5;
    static final int PER_ADDRESS = 20;
    private static final int MINUTES = 15;

    private final LoginFailures failures;

    public LoginGuard(LoginFailures failures) { this.failures = failures; }

    private static String limit(String key) { return key.length() > 200 ? key.substring(0, 200) : key; }

    private static String account(String username, String address) {
        return limit(address + "|" + (username == null ? "" : username.replaceAll("\\s", "").toLowerCase()));
    }

    public boolean blocked(String username, String address) {
        return count(account(username, address)) >= PER_ACCOUNT || count(limit(address)) >= PER_ADDRESS;
    }

    public void failed(String username, String address) {
        add(account(username, address));
        add(limit(address));
    }

    public void succeeded(String username, String address) {
        failures.findByAttemptKey(account(username, address)).ifPresent(failures::delete);
    }

    private int count(String key) {
        return failures.findByAttemptKey(key).filter(f -> f.getExpires().isAfter(LocalDateTime.now()))
                .map(LoginFailure::getAttempts).orElse(0);
    }

    private void add(String key) {
        LocalDateTime now = LocalDateTime.now();
        LoginFailure f = failures.findByAttemptKey(key).orElseGet(() -> {
            LoginFailure fresh = new LoginFailure();
            fresh.setAttemptKey(key);
            return fresh;
        });
        if (f.getExpires() == null || f.getExpires().isBefore(now)) {
            f.setAttempts(0);
            f.setExpires(now.plusMinutes(MINUTES));
        }
        f.setAttempts(f.getAttempts() + 1);
        try {
            failures.save(f);
        } catch (DataIntegrityViolationException concurrent) {
            // hai lần sai cùng lúc: bản ghi kia đã được tạo, bỏ qua lần đếm này
        }
    }
}
