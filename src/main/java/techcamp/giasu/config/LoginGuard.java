package techcamp.giasu.config;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * Chặn dò mật khẩu: sai 5 lần cho một tài khoản, hoặc 20 lần cho mọi tài khoản từ cùng một máy,
 * thì khóa 15 phút. Đếm theo máy để người ngoài không cố tình khóa được tài khoản của người khác.
 * Lưu trong bộ nhớ; chạy nhiều máy chủ thì cần kho chung.
 */
@Component
public class LoginGuard {
    static final int PER_ACCOUNT = 5;
    static final int PER_ADDRESS = 20;
    private static final Duration WINDOW = Duration.ofMinutes(15);

    private record Failures(int count, Instant until) {}

    private final Map<String, Failures> failures = new ConcurrentHashMap<>();

    private static String account(String username, String address) {
        return address + "|" + (username == null ? "" : username.replaceAll("\\s", "").toLowerCase());
    }

    public boolean blocked(String username, String address) {
        return count(account(username, address)) >= PER_ACCOUNT || count(address) >= PER_ADDRESS;
    }

    public void failed(String username, String address) {
        add(account(username, address));
        add(address);
    }

    public void succeeded(String username, String address) {
        failures.remove(account(username, address));
    }

    private int count(String key) {
        Failures f = failures.get(key);
        return f == null || f.until().isBefore(Instant.now()) ? 0 : f.count();
    }

    private void add(String key) {
        Instant now = Instant.now();
        if (failures.size() > 10_000) failures.values().removeIf(f -> f.until().isBefore(now));
        failures.merge(key, new Failures(1, now.plus(WINDOW)), (old, first) ->
                old.until().isBefore(now) ? first : new Failures(old.count() + 1, first.until()));
    }
}
