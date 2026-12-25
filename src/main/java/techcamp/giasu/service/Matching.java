package techcamp.giasu.service;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import techcamp.giasu.model.*;
import techcamp.giasu.model.Types.*;
import techcamp.giasu.repo.Repos.*;

@Service
@Transactional
public class Matching {
    private final Requests requests;
    private final Invitations invitations;
    private final Lessons lessons;
    private final Parents parents;
    private final Tutors tutors;
    private final Core core;

    public Matching(Requests requests, Invitations invitations, Lessons lessons, Parents parents, Tutors tutors, Core core) {
        this.requests = requests; this.invitations = invitations; this.lessons = lessons;
        this.parents = parents; this.tutors = tutors; this.core = core;
    }

    public void invite(TutorRequest r, TutorProfile t, boolean fromTutor) {
        Core.require(r.getStatus() == RequestStatus.OPEN, "Yêu cầu này không còn mở.");
        Core.require(!t.isSuspended(), "Gia sư đang tạm đình chỉ, chưa nhận lớp mới.");
        Core.require(t.isListed(), "Hồ sơ gia sư chưa được duyệt.");
        Core.require(invitations.findByRequestAndTutor(r, t).isEmpty(), "Đã có lời mời/đề nghị cho yêu cầu này.");
        if (fromTutor) Core.require(parents.findByAccount(r.getParent()).map(ParentProfile::isAcceptingInvites).orElse(true),
                "Phụ huynh đang tạm dừng nhận lời mời.");
        Invitation i = new Invitation();
        i.setRequest(r); i.setTutor(t); i.setFromTutor(fromTutor);
        invitations.save(i);
        if (fromTutor) core.notify(r.getParent(), "Gia sư " + t.getAccount().getFullName() + " đề nghị dạy " + r.getSubject(), "/ph/yeu-cau/" + r.getId());
        else core.notify(t.getAccount(), "Bạn được mời dạy " + r.getSubject() + " " + r.getGrade(), "/gs");
    }

    /** Gia sư không thể có hai buổi chồng giờ. Bỏ qua chính buổi đang đổi lịch (except). */
    public void requireFree(TutorProfile t, LocalDateTime from, int minutes, Long except) {
        LocalDateTime to = from.plusMinutes(minutes);
        Core.require(lessons.findByTutorOrderByStartAtDesc(t).stream()
                .filter(l -> l.getStatus() == LessonStatus.UPCOMING || l.getStatus() == LessonStatus.ONGOING)
                .filter(l -> !l.getId().equals(except))
                .noneMatch(l -> l.getStartAt().isBefore(to) && l.getStartAt().plusMinutes(l.getMinutes()).isAfter(from)),
                "Gia sư đã có buổi học khác trùng khung giờ này.");
    }

    /** Chốt ghép: cập nhật yêu cầu, từ chối các lời mời khác và tạo buổi học đầu tiên. */
    public void match(TutorRequest r, TutorProfile t) {
        Core.require(r.getStatus() == RequestStatus.OPEN, "Yêu cầu này đã được ghép hoặc đã hủy.");
        LocalDateTime start = r.getStartAt() != null ? r.getStartAt() : LocalDateTime.now().plusHours(1);
        Core.require(!t.isSuspended(), "Gia sư đang tạm đình chỉ, chưa nhận lớp mới.");
        Core.require(t.isListed(), "Gia sư chưa được duyệt hoặc tài khoản bị khóa.");
        int minutes = r.getDuration();
        requireFree(t, start, minutes, null);
        r.setStatus(RequestStatus.MATCHED);
        requests.save(r);
        Invitation chosen = invitations.findByRequestAndTutor(r, t).orElseGet(() -> {
            Invitation i = new Invitation();
            i.setRequest(r); i.setTutor(t); i.setFromTutor(true);
            return i;
        });
        chosen.setStatus(InviteStatus.ACCEPTED);
        invitations.save(chosen);
        invitations.findByRequest(r).stream()
                .filter(i -> i.getStatus() == InviteStatus.PENDING && !i.getTutor().getId().equals(t.getId()))
                .forEach(i -> i.setStatus(InviteStatus.DECLINED));
        Lesson l = new Lesson();
        l.setTutor(t); l.setParent(r.getParent());
        l.setLearner(r.getLearner());
        l.setStudentName(r.getLearner() != null ? r.getLearner().getName() : parents.findByAccount(r.getParent()).map(ParentProfile::getStudentName).orElse(""));
        l.setSubject(r.getSubject() + " - " + r.getGrade());
        l.setType(r.getType() == RequestType.INSTANT ? LessonType.INSTANT : r.isTrial() ? LessonType.TRIAL : LessonType.ROUTE);
        l.setStartAt(start);
        l.setMinutes(minutes);
        l.setFee(r.getFee() > 0 ? r.getFee() : t.getFee());
        l.setLocation(r.isOnline() ? "Học online" : r.getAddress());
        if (!r.isOnline()) { l.setLat(r.getLat()); l.setLng(r.getLng()); }
        lessons.save(l);
        core.notify(r.getParent(), "Đã ghép gia sư " + t.getAccount().getFullName() + " cho yêu cầu " + r.getSubject(), "/buoi-hoc/" + l.getId());
        core.notify(t.getAccount(), "Bạn đã được ghép lớp " + r.getSubject(), "/buoi-hoc/" + l.getId());
    }

    /** Gợi ý theo điểm phù hợp (môn, cấp, khu vực, học phí, xác minh). */
    public List<TutorProfile> suggest(String subject, String grade, String area, long budget) {
        return tutors.findAll().stream()
                .filter(TutorProfile::isListed)
                .filter(t -> contains(t.getSubjects(), subject))
                .sorted(Comparator.comparingInt((TutorProfile t) -> score(t, grade, area, budget)).reversed())
                .limit(10).toList();
    }

    /** Khoảng cách km giữa hai toạ độ, null nếu thiếu dữ liệu. */
    public static Double km(Double lat1, Double lng1, Double lat2, Double lng2) {
        if (lat1 == null || lng1 == null || lat2 == null || lng2 == null) return null;
        double dLat = Math.toRadians(lat2 - lat1), dLng = Math.toRadians(lng2 - lng1);
        double a = Math.pow(Math.sin(dLat / 2), 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.pow(Math.sin(dLng / 2), 2);
        return 12742 * Math.asin(Math.sqrt(a));
    }

    public static void requireCoordinates(Double lat, Double lng) {
        Core.require((lat == null && lng == null) || (lat != null && lng != null && Double.isFinite(lat)
                && Double.isFinite(lng) && Math.abs(lat) <= 90 && Math.abs(lng) <= 180), "Tọa độ không hợp lệ.");
    }

    public static boolean contains(String csv, String value) {
        if (value == null || value.isBlank()) return true;
        return csv != null && List.of(csv.split(",\\s*")).contains(value);
    }

        /** Một trong hai bên chưa khai khung giờ thì không loại, vì chưa biết là trùng hay không. */
    public static boolean fitsTime(TutorProfile t, String wanted) {
        if (wanted == null || wanted.isBlank() || t.getSchedule() == null || t.getSchedule().isBlank()) return true;
        return List.of(wanted.split(",\\s*")).stream().anyMatch(slot -> contains(t.getSchedule(), slot));
    }

    /** Thế mạnh gia sư khai có nhắc tới điểm yếu, mục tiêu của yêu cầu, hoặc ghi chú của phụ huynh nhắc tới thế mạnh đó. */
    public static boolean fitsStrength(TutorProfile t, techcamp.giasu.model.TutorRequest r) {
        if (t.getStrengths() == null || t.getStrengths().isBlank()) return false;
        String strengths = t.getStrengths().toLowerCase();
        String note = r.getNote() == null ? "" : r.getNote().toLowerCase();
        boolean weak = r.getWeakPoints() != null && java.util.Arrays.stream(r.getWeakPoints().split(",\\s+(?=\\p{Lu})"))
                .anyMatch(w -> strengths.contains(w.toLowerCase()));
        return weak || java.util.Arrays.stream(strengths.split("[,;]")).map(String::strip)
                .anyMatch(s -> s.length() >= 3 && note.contains(s));
    }

    /** Vì sao gia sư này được gợi ý. */
    public static List<String> reasons(TutorProfile t, String grade, String area, long budget) {
        var list = new java.util.ArrayList<String>();
        if (grade != null && !grade.isBlank() && contains(t.getGrades(), grade)) list.add("Dạy đúng cấp " + grade);
        if (area != null && area.equals(t.getArea())) list.add("Cùng khu vực " + area);
        if (budget > 0 && t.getFee() <= budget) list.add("Trong ngân sách");
        if (t.isVerified()) list.add("Đã xác minh");
        if (t.getExperienceYears() > 0) list.add(t.getExperienceYears() + " năm kinh nghiệm");
        if (t.getStrengths() != null && !t.getStrengths().isBlank()) list.add("Thế mạnh: " + t.getStrengths());
        return list;
    }

    public static int score(TutorProfile t, String grade, String area, long budget) {
        int s = 0;
        if (contains(t.getGrades(), grade)) s += 40;
        if (area != null && area.equals(t.getArea())) s += 25;
        if (budget <= 0 || t.getFee() <= budget) s += 20;
        if (t.isVerified()) s += 10;
        return s + Math.min(t.getExperienceYears(), 5);
    }
}
