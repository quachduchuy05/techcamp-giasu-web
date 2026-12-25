package techcamp.giasu.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.Normalizer;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import techcamp.giasu.model.*;
import techcamp.giasu.model.Types.*;
import techcamp.giasu.repo.Repos.*;

/** Kiểm tra tự động giấy tờ và bằng cấp: định dạng, khớp thông tin, trùng lặp. Chỉ cảnh báo, người duyệt quyết định. */
@Service
public class IdentityChecks {
    public enum Level { OK, WARN, FAIL }

    /** Một dòng kết quả kiểm tra hiển thị cho người duyệt. */
    public record Check(Level level, String label, String detail) {
        public boolean fail() { return level == Level.FAIL; }
    }

    /** Mã tỉnh, thành phố trên CCCD. Mã lạ chỉ cảnh báo vì danh sách có thể thay đổi theo sáp nhập. */
    private static final Set<String> PROVINCES = new HashSet<>(Arrays.asList(
            "001", "002", "004", "006", "008", "010", "011", "012", "014", "015", "017", "019", "020", "022", "024", "025", "026", "027",
            "030", "031", "033", "034", "035", "036", "037", "038", "040", "042", "044", "045", "046", "048", "049", "051", "052", "054",
            "056", "058", "060", "062", "064", "066", "067", "068", "070", "072", "074", "075", "077", "079", "080", "082", "083", "084",
            "086", "087", "089", "091", "092", "093", "094", "095", "096"));

    private final Tutors tutors;
    private final Certificates certificates;
    private final ServerSecrets secrets;

    public IdentityChecks(Tutors tutors, Certificates certificates, ServerSecrets secrets) {
        this.tutors = tutors; this.certificates = certificates; this.secrets = secrets;
    }

    // ----- Chuẩn hóa và băm -----

    public static String normalize(String s) {
        if (s == null) return "";
        String d = Normalizer.normalize(s.toLowerCase(java.util.Locale.ROOT).replace('đ', 'd'), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return d.replaceAll("[^a-z0-9 ]", " ").replaceAll("\\s+", " ").strip();
    }

    private static String sha256(byte[] data) {
        try {
            return java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }

    public static String hashFile(MultipartFile file) {
        try { return sha256(file.getBytes()); }
        catch (java.io.IOException e) { throw new BizException("Không đọc được tệp ảnh."); }
    }

    /** Băm số CCCD kèm khóa bí mật của máy chủ, không lưu số thật. */
    public String hashNumber(String number) {
        ServerSecret s = secrets.findByCode("ID_PEPPER").orElseGet(() -> {
            ServerSecret n = new ServerSecret(); n.setCode("ID_PEPPER");
            byte[] b = new byte[24]; new java.security.SecureRandom().nextBytes(b);
            n.setSecret(java.util.Base64.getEncoder().encodeToString(b));
            return secrets.save(n);
        });
        return sha256((s.getSecret() + ":" + number).getBytes(StandardCharsets.UTF_8));
    }

    // ----- Số CCCD -----

    /** Lỗi định dạng khiến không nhận số CCCD. Rỗng nghĩa là hợp lệ. */
    public static List<String> numberProblems(String number, LocalDate birth) {
        List<String> out = new ArrayList<>();
        if (number == null || !number.matches("\\d{12}")) { out.add("Số CCCD phải gồm đúng 12 chữ số."); return out; }
        int century = number.charAt(3) - '0';
        int year = 1900 + (century / 2) * 100 + Integer.parseInt(number.substring(4, 6));
        if (birth != null && birth.getYear() != year) out.add("Số CCCD cho thấy sinh năm " + year + ", không khớp ngày sinh đã khai.");
        return out;
    }

    public static boolean knownProvince(String number) {
        return number != null && number.length() >= 3 && PROVINCES.contains(number.substring(0, 3));
    }

    // ----- Giấy tờ định danh -----

    /** Ghi băm của một ảnh giấy tờ, thay băm cũ cùng loại. */
    public static void rememberImage(TutorProfile t, String kind, String hash) {
        var parts = new java.util.LinkedHashMap<String, String>();
        if (t.getIdImageHashes() != null && !t.getIdImageHashes().isBlank())
            for (String p : t.getIdImageHashes().split(",")) if (p.contains(":")) parts.put(p.substring(0, p.indexOf(':')), p.substring(p.indexOf(':') + 1));
        parts.put(kind, hash);
        t.setIdImageHashes(parts.entrySet().stream().map(e -> e.getKey() + ":" + e.getValue()).collect(java.util.stream.Collectors.joining(",")));
    }

    public static String newChallenge() {
        String chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
        var r = new java.security.SecureRandom();
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 5; i++) b.append(chars.charAt(r.nextInt(chars.length())));
        return b.toString();
    }

    public static Set<String> imageHashes(TutorProfile t) {
        if (t.getIdImageHashes() == null || t.getIdImageHashes().isBlank()) return Set.of();
        Set<String> out = new HashSet<>();
        for (String p : t.getIdImageHashes().split(",")) out.add(p.contains(":") ? p.substring(p.indexOf(':') + 1) : p);
        return out;
    }

    private List<TutorProfile> others(TutorProfile t) {
        return tutors.findAll().stream().filter(x -> !x.getId().equals(t.getId())).toList();
    }

    public boolean duplicateNumber(TutorProfile t) {
        return t.getIdNumberHash() != null && others(t).stream().anyMatch(x -> t.getIdNumberHash().equals(x.getIdNumberHash()));
    }

    public boolean duplicateImages(TutorProfile t) {
        Set<String> mine = imageHashes(t);
        return !mine.isEmpty() && others(t).stream().anyMatch(x -> imageHashes(x).stream().anyMatch(mine::contains));
    }

    public boolean duplicateCertificate(Certificate c) {
        return c.getFileHash() != null && certificates.findAll().stream()
                .anyMatch(x -> !x.getId().equals(c.getId()) && !x.getTutor().getId().equals(c.getTutor().getId()) && c.getFileHash().equals(x.getFileHash()));
    }

    public List<Check> identityReport(TutorProfile t) {
        List<Check> out = new ArrayList<>();
        if (t.getIdNumberHash() == null) {
            out.add(new Check(Level.FAIL, "Thông tin trên CCCD", "Gia sư chưa khai số CCCD, họ tên và ngày sinh."));
        } else {
            out.add(new Check(Level.OK, "Số CCCD hợp lệ về định dạng", "Số kết thúc bằng ****" + t.getIdLast4() + ", ngày sinh khớp năm sinh trong số."));
            out.add(duplicateNumber(t) ? new Check(Level.FAIL, "Số CCCD", "Đã gắn với hồ sơ gia sư khác. Không thể duyệt, hãy liên hệ gia sư.")
                    : new Check(Level.OK, "Số CCCD không trùng tài khoản khác", "Chưa thấy hồ sơ nào dùng cùng số."));
            boolean sameName = normalize(t.getIdFullName()).equals(normalize(t.getAccount().getFullName()));
            out.add(sameName ? new Check(Level.OK, "Họ tên trên CCCD khớp tên tài khoản", t.getIdFullName())
                    : new Check(Level.WARN, "Họ tên trên CCCD khác tên tài khoản", "CCCD: " + t.getIdFullName() + " · Tài khoản: " + t.getAccount().getFullName()));
            if (t.getIdBirthDate() != null && java.time.Period.between(t.getIdBirthDate(), LocalDate.now()).getYears() < 18)
                out.add(new Check(Level.WARN, "Tuổi", "Gia sư dưới 18 tuổi."));
        }
        out.add(duplicateImages(t) ? new Check(Level.FAIL, "Ảnh giấy tờ", "Có ảnh trùng với hồ sơ gia sư khác.")
                : new Check(Level.OK, "Ảnh giấy tờ không trùng tài khoản khác", "So khớp theo mã băm của tệp."));
        out.add(t.getIdSelfie() == null ? new Check(Level.WARN, "Ảnh cầm CCCD kèm mã", "Chưa có. Có thể yêu cầu bổ sung.")
                : new Check(Level.OK, "Ảnh cầm CCCD kèm mã", "Đối chiếu mã " + t.getIdChallenge() + " viết tay trong ảnh."));
        return out;
    }

    /** Các điều chặn việc duyệt danh tính. */
    public List<String> identityBlockers(TutorProfile t) {
        return identityReport(t).stream().filter(Check::fail).map(c -> c.label() + ": " + c.detail()).toList();
    }

    // ----- Bằng cấp -----

    public List<Check> certificateReport(Certificate c) {
        TutorProfile t = c.getTutor();
        List<Check> out = new ArrayList<>();
        out.add(c.getIssuer() == null || c.getSerialNo() == null || c.getGradYear() == null
                ? new Check(Level.WARN, "Thông tin trên bằng", "Chưa khai đủ nơi cấp, số hiệu, năm tốt nghiệp.")
                : new Check(Level.OK, "Đã khai thông tin trên bằng", c.getIssuer() + " · số hiệu " + c.getSerialNo() + " · năm " + c.getGradYear()));
        String owner = t.getIdFullName() != null ? t.getIdFullName() : t.getAccount().getFullName();
        if (c.getHolderName() != null) {
            boolean same = normalize(c.getHolderName()).equals(normalize(owner));
            out.add(same ? new Check(Level.OK, "Tên trên bằng khớp họ tên", c.getHolderName())
                    : new Check(Level.FAIL, "Tên trên bằng khác họ tên", "Bằng: " + c.getHolderName() + " · Hồ sơ: " + owner));
        }
        if (c.getGradYear() != null) {
            int now = LocalDate.now().getYear();
            if (c.getGradYear() > now) out.add(new Check(Level.FAIL, "Năm tốt nghiệp", "Năm " + c.getGradYear() + " ở tương lai."));
            else if (t.getIdBirthDate() != null && c.getGradYear() - t.getIdBirthDate().getYear() < 19)
                out.add(new Check(Level.WARN, "Năm tốt nghiệp", "Tốt nghiệp năm " + c.getGradYear() + " khi mới " + (c.getGradYear() - t.getIdBirthDate().getYear()) + " tuổi, cần hỏi lại."));
            else out.add(new Check(Level.OK, "Năm tốt nghiệp hợp lý so với tuổi", "Năm " + c.getGradYear()));
        }
        out.add(duplicateCertificate(c) ? new Check(Level.FAIL, "Ảnh bằng", "Trùng với ảnh bằng của gia sư khác.")
                : new Check(Level.OK, "Ảnh bằng không trùng tài khoản khác", "So khớp theo mã băm của tệp."));
        out.add(switch (c.getSchoolStatus()) {
            case CONFIRMED -> new Check(Level.OK, "Trường xác nhận", "Trường đã xác nhận đúng.");
            case DENIED -> new Check(Level.FAIL, "Trường xác nhận", "Trường không xác nhận bằng này.");
            case REQUESTED -> new Check(Level.WARN, "Trường xác nhận", "Đã gửi email, đang chờ trả lời.");
            default -> new Check(Level.WARN, "Trường xác nhận", "Chưa hỏi trường. Ảnh chụp không đủ để biết bằng thật hay giả.");
        });
        return out;
    }

    public List<String> certificateBlockers(Certificate c) {
        return certificateReport(c).stream().filter(Check::fail).map(x -> x.label() + ": " + x.detail()).toList();
    }

    /** Thư xin trường xác nhận, soạn sẵn để admin gửi từ email của trung tâm. */
    public String emailBody(Certificate c) {
        TutorProfile t = c.getTutor();
        return "Kính gửi Phòng Đào tạo " + c.getIssuer() + ",\n\n"
                + "Trung tâm gia sư CoreLink xin được xác nhận thông tin văn bằng của một ứng viên gia sư (ứng viên đã đồng ý cho tra cứu):\n"
                + "- Họ tên trên bằng: " + c.getHolderName() + "\n"
                + (t.getIdBirthDate() == null ? "" : "- Ngày sinh: " + t.getIdBirthDate().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")) + "\n")
                + "- Loại bằng: " + c.getTitle() + "\n- Số hiệu: " + c.getSerialNo() + "\n- Năm tốt nghiệp: " + c.getGradYear() + "\n\n"
                + "Xin quý trường cho biết thông tin trên có đúng với hồ sơ lưu trữ của trường không. Trân trọng cảm ơn.";
    }
}
