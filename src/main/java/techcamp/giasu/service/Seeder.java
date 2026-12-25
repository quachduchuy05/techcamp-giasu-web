package techcamp.giasu.service;

import java.time.LocalDateTime;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import techcamp.giasu.model.*;
import techcamp.giasu.model.Types.*;
import techcamp.giasu.repo.Repos.*;

@Component
public class Seeder implements CommandLineRunner {
    private final Accounts accounts;
    private final Parents parents;
    private final Tutors tutors;
    private final Catalog catalog;
    private final Settings settings;
    private final Requests requests;
    private final PasswordEncoder encoder;
    private final boolean demo;
    private final String adminPassword;

    public Seeder(Accounts accounts, Parents parents, Tutors tutors, Catalog catalog, Settings settings, Requests requests,
                  PasswordEncoder encoder, @Value("${app.demo-data}") boolean demo,
                  @Value("${app.admin-password}") String adminPassword) {
        this.accounts = accounts; this.parents = parents; this.tutors = tutors; this.catalog = catalog;
        this.settings = settings; this.requests = requests; this.encoder = encoder;
        this.demo = demo; this.adminPassword = adminPassword;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (settings.findByCode("CHECKIN_RADIUS_M").isEmpty()) setting("CHECKIN_RADIUS_M", "100");
        for (var rank : new String[][]{{"RANK_GOOD_LESSONS", "20"}, {"RANK_GOOD_RATING", "4.0"},
                {"RANK_EXCELLENT_LESSONS", "50"}, {"RANK_EXCELLENT_RATING", "4.5"}})
            if (settings.findByCode(rank[0]).isEmpty()) setting(rank[0], rank[1]);
        for (var rule : new String[][]{{"REVIEW_SLA_DAYS", "3"}, {"RESUBMIT_DAYS", "30"}, {"MAX_NO_SHOW", "2"},
                {"OFFICE_ADDRESS", "Tòa S2, Vinhomes Smart City"}, {"MEETING_HOST", "Quản trị viên duyệt hồ sơ"},
                {"QUALITY_MIN_RATING", "3.0"}, {"QUALITY_WINDOW", "5"}, {"QUALITY_VIOLATIONS", "2"}, {"QUALITY_VIOLATION_DAYS", "30"},
                {"QUALITY_SWITCH_PERCENT", "40"}, {"QUALITY_SWITCH_MIN", "3"}})
            if (settings.findByCode(rule[0]).isEmpty()) setting(rule[0], rule[1]);
        for (var extra : new String[][]{{"SUPPORT_PHONE", ""}, {"SUPPORT_ZALO", ""}, {"SUPPORT_EMAIL", ""}, {"SOS_ENABLED", "0"}})
            if (extra[1] != null && settings.findByCode(extra[0]).isEmpty()) setting(extra[0], extra[1]);
        if (accounts.count() > 0) return;
        if (!demo && adminPassword.length() < 10)
            throw new IllegalStateException("Đặt ADMIN_PASSWORD từ 10 ký tự trở lên trước khi chạy thật.");
        Account admin = account("admin", "Quản trị viên", Role.ADMIN, adminPassword);
        admin.setAdminRole(AdminRole.SUPER);
        for (String s : "Toán,Tiếng Việt,Ngữ văn,Tiếng Anh,Vật lý,Hóa học,Sinh học,Tin học".split(",")) item(CatalogType.SUBJECT, s);
        for (String s : "Mầm non,Tiểu học,THCS,THPT,Luyện thi đại học".split(",")) item(CatalogType.GRADE, s);
        for (String s : "Cầu Giấy,Đống Đa,Hai Bà Trưng,Thanh Xuân,Hà Đông,Nam Từ Liêm".split(",")) item(CatalogType.AREA, s);
        setting("REPORT_DEADLINE_HOURS", "24");
        setting("REPORT_EDIT_HOURS", "2");
        setting("INSTANT_WAIT_MINUTES", "30");
        setting("SEARCH_RADIUS_KM", "15");
        setting("LEGAL_TERMS", "(Bản nháp – cần bộ phận pháp lý duyệt)\nNgười dùng cung cấp thông tin chính xác, không quấy rối, không gian lận. Nền tảng có quyền khóa tài khoản vi phạm.");
        setting("LEGAL_PRIVACY", "(Bản nháp – cần bộ phận pháp lý duyệt)\nChúng tôi chỉ dùng dữ liệu để ghép gia sư và quản lý buổi học. Ảnh CCCD và bằng cấp chỉ người duyệt hồ sơ được xem. Bạn có thể yêu cầu xóa tài khoản trong mục Hỗ trợ.");
        setting("LEGAL_INFO", "(Điền tên đơn vị vận hành, địa chỉ, mã số thuế, email liên hệ)");
        if (!demo) return;

        Account ph = account("0900000001", "Nguyễn Thị Hoa", Role.PARENT, "123456");
        ParentProfile p = new ParentProfile();
        p.setAccount(ph); p.setConsentAt(LocalDateTime.now()); p.setStudentName("Minh An"); p.setGrade("THCS"); p.setArea("Cầu Giấy");
        p.setAddress("Ngõ 1 Trần Thái Tông, Cầu Giấy"); p.setGoal("Củng cố môn Toán");
        parents.save(p);
        tutor("0900000002", "Trần Minh Đức", "Toán, Vật lý", "THCS, THPT", "Cầu Giấy", 200000, 3, 21.0362, 105.7906, true);
        tutor("0900000003", "Lê Thu Trang", "Tiếng Anh", "Tiểu học, THCS", "Đống Đa", 250000, 5, 21.0181, 105.8292, true);
        tutor("0900000004", "Phạm Quốc Bảo", "Hóa học, Sinh học", "THPT", "Thanh Xuân", 180000, 1, 20.9936, 105.8099, false);

        TutorRequest r = new TutorRequest();
        r.setParent(ph); r.setType(RequestType.ROUTE); r.setSubject("Toán"); r.setGrade("THCS");
        r.setSchedule("Tối T3, T5"); r.setStartAt(LocalDateTime.now().plusDays(2).withHour(19).withMinute(0).withSecond(0).withNano(0));
        r.setArea("Cầu Giấy"); r.setAddress(p.getAddress()); r.setLat(21.0310); r.setLng(105.7880);
        r.setFee(200000); r.setTrial(true);
        requests.save(r);
    }

    private Account account(String username, String name, Role role, String password) {
        Account a = new Account();
        a.setUsername(username); a.setFullName(name); a.setRole(role); a.setPassword(encoder.encode(password));
        return accounts.save(a);
    }

    private void tutor(String phone, String name, String subjects, String grades, String area, long fee, int years,
                       double lat, double lng, boolean approved) {
        TutorProfile t = new TutorProfile();
        t.setAccount(account(phone, name, Role.TUTOR, "123456"));
        t.setSubjects(subjects); t.setGrades(grades); t.setArea(area); t.setFee(fee); t.setExperienceYears(years);
        t.setLat(lat); t.setLng(lng); t.setSchedule("T3 Tối, T5 Tối, T7 Sáng");
        t.setBio("Gia sư nhiệt tình, dạy theo năng lực của từng học sinh.");
        t.setProfileStatus(approved ? Approval.APPROVED : Approval.PENDING);
        t.setIdentityStatus(approved ? Approval.APPROVED : Approval.NONE);
        t.setAvailable(approved);
        t.setCommittedAt(java.time.LocalDateTime.now());
        if (approved) t.setContractSignedAt(java.time.LocalDate.now());
        tutors.save(t);
    }

    private void item(CatalogType type, String name) {
        CatalogItem c = new CatalogItem();
        c.setType(type); c.setName(name);
        catalog.save(c);
    }

    private void setting(String code, String content) {
        Setting s = new Setting();
        s.setCode(code); s.setContent(content);
        settings.save(s);
    }
}
