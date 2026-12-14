package techcamp.giasu.service;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.SecureRandom;
import java.security.interfaces.ECPublicKey;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.Executors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import techcamp.giasu.model.Account;
import techcamp.giasu.model.PushDevice;
import techcamp.giasu.model.ServerSecret;
import techcamp.giasu.repo.Repos.PushDevices;
import techcamp.giasu.repo.Repos.ServerSecrets;
import tools.jackson.databind.ObjectMapper;

/** Gửi thông báo đẩy tới các thiết bị đã đăng ký của một tài khoản. */
@Service
public class PushService {
    private static final Logger log = LoggerFactory.getLogger(PushService.class);

    private final PushDevices devices;
    private final List<String> allowedHosts;
    private final String subject;
    private final KeyPair keys;
    private final boolean wait;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private final ExecutorService background = Executors.newVirtualThreadPerTaskExecutor();
    private final ObjectMapper json = new ObjectMapper();

    public PushService(PushDevices devices, @Value("${app.push.allowed-hosts}") List<String> allowedHosts,
                       @Value("${app.push.subject}") String subject, @Value("${app.push.key-file}") String keyFile,
                       @Value("${app.push.wait:false}") boolean wait, ServerSecrets secrets)
            throws IOException, GeneralSecurityException {
        this.devices = devices;
        this.allowedHosts = allowedHosts;
        this.subject = subject;
        this.wait = wait;
        this.keys = loadKeys(secrets, Path.of(keyFile));
    }

    /**
     * Khóa máy chủ sinh một lần rồi giữ trong cơ sở dữ liệu; đổi khóa thì mọi thiết bị phải đăng ký lại.
     * Tệp khóa của bản cũ (nếu có) được nhập vào để thiết bị đã đăng ký vẫn dùng tiếp.
     */
    private static KeyPair loadKeys(ServerSecrets secrets, Path oldFile) throws IOException, GeneralSecurityException {
        var saved = secrets.findByCode("VAPID");
        if (saved.isEmpty()) {
            List<String> lines;
            if (Files.exists(oldFile)) lines = Files.readAllLines(oldFile);
            else {
                KeyPair pair = WebPush.newKeyPair();
                lines = List.of(WebPush.encode(WebPush.scalar(pair.getPrivate())), WebPush.encode(WebPush.point((ECPublicKey) pair.getPublic())));
            }
            ServerSecret secret = new ServerSecret();
            secret.setCode("VAPID"); secret.setSecret(lines.get(0) + ":" + lines.get(1));
            try { secrets.save(secret); }
            catch (DataIntegrityViolationException other) { /* máy chủ khác vừa tạo, dùng khóa của nó */ }
            saved = secrets.findByCode("VAPID");
        }
        String[] parts = saved.orElseThrow().getSecret().split(":");
        return WebPush.keyPair(WebPush.decode(parts[0]), WebPush.decode(parts[1]));
    }

    public String publicKey() { return WebPush.encode(WebPush.point((ECPublicKey) keys.getPublic())); }

    /**
     * Địa chỉ nhận do trình duyệt gửi lên, nên chỉ chấp nhận máy chủ đẩy của các trình duyệt
     * để không ai lợi dụng app gọi tới địa chỉ tùy ý.
     */
    public boolean allowed(String endpoint) {
        try {
            URI uri = URI.create(endpoint);
            String host = uri.getHost();
            if (host == null || uri.getUserInfo() != null) return false;
            boolean secure = "https".equals(uri.getScheme()) || "localhost".equals(host) && "http".equals(uri.getScheme());
            return secure && allowedHosts.stream().anyMatch(h -> host.equals(h) || h.startsWith(".") && host.endsWith(h));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /** Gửi sau khi giao dịch lưu xong, chạy nền để không làm chậm trang. */
    public void send(Account to, String body, String link) {
        if (to.isLocked()) return;
        List<PushDevice> targets = devices.findByAccount(to);
        if (targets.isEmpty()) return;
        String payload = json.writeValueAsString(Map.of("title", "CoreLink", "body", body, "url", link == null ? "/thong-bao" : link));
        Runnable job = () -> {
            var sending = targets.stream().map(d -> background.submit(() -> deliver(d, payload))).toList();
            if (wait) sending.forEach(PushService::finish);
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() { job.run(); }
            });
        } else job.run();
    }

    private static void finish(Future<?> sending) {
        try { sending.get(5, TimeUnit.SECONDS); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        catch (ExecutionException | TimeoutException ignored) { /* đã ghi log ở deliver */ }
    }

    private void deliver(PushDevice device, String payload) {
        if (!allowed(device.getEndpoint())) return;
        try {
            URI endpoint = URI.create(device.getEndpoint());
            byte[] salt = new byte[16];
            new SecureRandom().nextBytes(salt);
            byte[] body = WebPush.encrypt(payload.getBytes(StandardCharsets.UTF_8), WebPush.decode(device.getP256dh()),
                    WebPush.decode(device.getAuth()), WebPush.newKeyPair(), salt);
            HttpRequest request = HttpRequest.newBuilder(endpoint).timeout(Duration.ofSeconds(15))
                    .header("Authorization", WebPush.authorization(endpoint, keys, subject, Instant.now().plusSeconds(12 * 3600).getEpochSecond()))
                    .header("Content-Encoding", "aes128gcm")
                    .header("Content-Type", "application/octet-stream")
                    .header("TTL", "43200")
                    .header("Urgency", "high")
                    .POST(HttpRequest.BodyPublishers.ofByteArray(body)).build();
            int status = http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
            if (status == 404 || status == 410) devices.delete(device); // thiết bị đã hủy đăng ký
            else if (status >= 300) log.warn("Dịch vụ đẩy {} trả về mã {}", endpoint.getHost(), status);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            log.warn("Không gửi được thông báo đẩy: {}", e.toString());
        }
    }

    /** Kiểm tra khóa của thiết bị trước khi lưu. */
    public static boolean validKeys(String p256dh, String auth) {
        try {
            byte[] point = WebPush.decode(p256dh), secret = WebPush.decode(auth);
            return point.length == 65 && point[0] == 4 && secret.length >= 16 && secret.length <= 32
                    && Arrays.stream(new int[]{p256dh.length(), auth.length()}).allMatch(n -> n < 200);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
