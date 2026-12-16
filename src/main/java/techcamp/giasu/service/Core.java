package techcamp.giasu.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.Principal;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import techcamp.giasu.model.*;
import techcamp.giasu.model.Types.*;
import techcamp.giasu.repo.Repos.*;

@Service
public class Core {
    private final Accounts accounts;
    private final Tutors tutors;
    private final Parents parents;
    private final Notifications notifications;
    private final AuditLogs audits;
    private final Settings settings;
    private final Catalog catalog;
    private final Path uploadRoot;
    private final StoredFiles files;
    private final boolean inDatabase;
    private final PushService push;

    public java.util.List<techcamp.giasu.model.Notification> notes(techcamp.giasu.model.Account a) {
        return notifications.findTop50ByAccountOrderByCreatedAtDesc(a);
    }

    public Core(StoredFiles files, @Value("${app.storage}") String storage, PushService push, Accounts accounts, Tutors tutors, Parents parents, Notifications notifications,
                AuditLogs audits, Settings settings, Catalog catalog, @Value("${app.upload-dir}") String dir) {
        this.files = files; this.inDatabase = "db".equals(storage); this.push = push; this.accounts = accounts; this.tutors = tutors; this.parents = parents;
        this.notifications = notifications; this.audits = audits; this.settings = settings;
        this.catalog = catalog; this.uploadRoot = Path.of(dir).toAbsolutePath().normalize();
    }

    public Account me(Principal p) {
        return accounts.findByUsername(p.getName()).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    }

    public TutorProfile tutor(Principal p) {
        return tutors.findByAccount(me(p)).orElseThrow(Core::notFound);
    }

    public ParentProfile parent(Principal p) {
        return parents.findByAccount(me(p)).orElseThrow(Core::notFound);
    }

    public static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND);
    }

    /** Chặn truy cập dữ liệu của người khác: trả 404 để không lộ sự tồn tại. */
    public static void own(boolean allowed) {
        if (!allowed) throw notFound();
    }

    public static void require(boolean ok, String message) {
        if (!ok) throw new BizException(message);
    }

    public static String text(String s, int max) {
        if (s == null) return "";
        s = s.strip();
        return s.length() > max ? s.substring(0, max) : s;
    }

    public void notify(Account to, String body, String link) {
        Notification n = new Notification();
        n.setAccount(to); n.setBody(text(body, 1000)); n.setLink(link);
        notifications.save(n);
        push.send(to, n.getBody(), link);
    }

    public void audit(Principal admin, String action) {
        AuditLog log = new AuditLog();
        log.setAdmin(me(admin)); log.setAction(text(action, 1000));
        String[] tag = tagOf(action);
        log.setCode(tag[0]); log.setCategory(tag[1]);
        audits.save(log);
    }

    /** Phân loại thao tác: [mã chức năng, nhóm]. Nhóm dùng để lọc nhật ký. */
    public static String[] tagOf(String a) {
        String s = a == null ? "" : a.toLowerCase();
        if (s.contains("chat") || s.contains("tin nhắn") || s.contains("đoạn")) return new String[]{"FR-AD-21", "CHAT"};
        if (s.contains("khóa") || s.contains("chế tài") || s.contains("hạ hạng")) return new String[]{"FR-AD-06", "LOCK"};
        if (s.contains("buổi")) return new String[]{"FR-AD-19", "LESSON"};
        if (s.contains("sla")) return new String[]{"FR-AD-29", "OTHER"};
        if (s.contains("hồ sơ") || s.contains("gia sư #") || s.contains("bằng cấp") || s.contains("phỏng vấn") || s.contains("hợp đồng")
                || s.contains("mời gặp") || s.contains("thay đổi")) return new String[]{"FR-AD-08", "REVIEW"};
        if (s.contains("xóa dữ liệu")) return new String[]{"FR-AD-25", "OTHER"};
        return new String[]{null, "OTHER"};
    }

    public String setting(String code, String fallback) {
        return settings.findByCode(code).map(Setting::getContent).orElse(fallback);
    }

    public int number(String code, int fallback) {
        try { return Integer.parseInt(setting(code, "").strip()); }
        catch (NumberFormatException e) { return fallback; }
    }

            public static final java.util.List<String> CANCEL_GROUPS = java.util.List.of("Học phí", "Lịch học", "Thiếu gia sư phù hợp",
            "Đã tìm được ở nơi khác", "Không còn nhu cầu", "Khác");

    /** Buổi học thử thống nhất 60 phút. */
    public static final int TRIAL_MINUTES = 60;

    /** Điểm yếu, mục tiêu chọn nhanh khi tạo yêu cầu. */
    public static final java.util.List<String> WEAK_POINTS = java.util.List.of("Mất gốc", "Hổng kiến thức nền", "Chậm tính toán",
            "Khó tập trung", "Ôn thi vào 10", "Ôn thi học kỳ", "Nâng cao, học sinh giỏi", "Phát âm, giao tiếp");

    public double decimal(String code, double fallback) {
        try { return Double.parseDouble(setting(code, "").strip()); }
        catch (NumberFormatException e) { return fallback; }
    }

    public java.util.List<String> names(CatalogType type) {
        return catalog.findByTypeOrderById(type).stream().filter(CatalogItem::isShown).map(CatalogItem::getName).toList();
    }

    /** Lưu ảnh tải lên; chỉ nhận JPG/PNG (kiểm tra cả nội dung tệp). Trả về tên tệp, null nếu không gửi. */
    public String saveImage(MultipartFile file, boolean isPrivate) {
        if (file == null || file.isEmpty()) return null;
        try {
            byte[] data = file.getBytes();
            String ext = data.length > 4 && (data[0] & 0xff) == 0xff && (data[1] & 0xff) == 0xd8 ? ".jpg"
                    : data.length > 4 && (data[0] & 0xff) == 0x89 && data[1] == 'P' && data[2] == 'N' ? ".png" : null;
            require(ext != null, "Chỉ nhận ảnh JPG hoặc PNG (tối đa 5MB).");
            String name = UUID.randomUUID() + ext;
            if (inDatabase) {
                StoredFile stored = new StoredFile();
                stored.setName(name); stored.setRestricted(isPrivate); stored.setContent(data);
                files.save(stored);
            } else {
                Path folder = uploadRoot.resolve(isPrivate ? "private" : "public");
                Files.createDirectories(folder);
                Files.write(folder.resolve(name), data);
            }
            return name;
        } catch (IOException e) {
            throw new BizException("Không lưu được tệp, vui lòng thử lại.");
        }
    }

    public Resource load(String name, boolean isPrivate) {
        own(validName(name));
        if (inDatabase) return new ByteArrayResource(files.findByNameAndRestricted(name, isPrivate).orElseThrow(Core::notFound).getContent());
        Path p = path(name, isPrivate);
        own(Files.exists(p));
        return new FileSystemResource(p);
    }

    public void delete(String name, boolean isPrivate) {
        if (!validName(name)) return;
        if (inDatabase) {
            files.findByNameAndRestricted(name, isPrivate).ifPresent(files::delete);
            return;
        }
        try { Files.deleteIfExists(path(name, isPrivate)); }
        catch (IOException ignored) { }
    }

    private static boolean validName(String name) {
        return name != null && name.matches("[0-9a-f\\-]{36}\\.(jpg|png)");
    }

    private Path path(String name, boolean isPrivate) {
        return uploadRoot.resolve(isPrivate ? "private" : "public").resolve(name);
    }

    public static final Set<String> SLOTS = slots();

    private static Set<String> slots() {
        var set = new java.util.LinkedHashSet<String>();
        for (String d : new String[]{"T2", "T3", "T4", "T5", "T6", "T7", "CN"})
            for (String s : new String[]{"Sáng", "Chiều", "Tối"}) set.add(d + " " + s);
        return set;
    }
}
