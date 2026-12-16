package techcamp.giasu.service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import techcamp.giasu.model.TutorProfile;
import techcamp.giasu.model.Types.*;

/** Quy tắc chặng duyệt hồ sơ gia sư và hạn xử lý (SLA, tính theo ngày làm việc). */
public final class ReviewFlow {
    private ReviewFlow() {}

    /**
     * Chặng hiện tại của hồ sơ; null nghĩa là gia sư chưa gửi gì để duyệt (hồ sơ nháp).
     * Hồ sơ cũ chưa có chặng được suy ra từ trạng thái đã có.
     */
    public static ReviewStage stage(TutorProfile t, boolean pendingCertificate) {
        if (t.getProfileStatus() == Approval.APPROVED) return ReviewStage.PASSED;
        if (t.getStage() == ReviewStage.FAILED) return ReviewStage.FAILED;
        boolean pending = t.getProfileStatus() == Approval.PENDING || t.getIdentityStatus() == Approval.PENDING || pendingCertificate;
        boolean rejected = t.getProfileStatus() == Approval.REJECTED || t.getIdentityStatus() == Approval.REJECTED;
        if (t.getStage() != null && t.getStage().isOpen()) {
            if (t.getStage() == ReviewStage.SUPPLEMENT && pending) return ReviewStage.SUBMITTED; // đã nộp lại
            if (pending || rejected) return t.getStage();
        }
        if (pending) return ReviewStage.SUBMITTED;
        if (rejected) return ReviewStage.SUPPLEMENT;
        return null;
    }

    public static LocalDateTime submitted(TutorProfile t) {
        return t.getSubmittedAt() != null ? t.getSubmittedAt() : t.getAccount().getCreatedAt();
    }

    /** Ngày làm việc còn lại tới hạn (âm là đã quá hạn). */
    public static long daysLeft(LocalDateTime from, int slaDays, LocalDate today) {
        LocalDate deadline = addBusinessDays(from.toLocalDate(), slaDays);
        return today.isAfter(deadline) ? -businessDays(deadline, today) : businessDays(today, deadline);
    }

    public static LocalDate addBusinessDays(LocalDate d, int n) {
        while (n > 0) { d = d.plusDays(1); if (isWorkday(d)) n--; }
        return d;
    }

    /** Số ngày làm việc trong (a, b]. */
    public static long businessDays(LocalDate a, LocalDate b) {
        long n = 0;
        for (LocalDate d = a.plusDays(1); !d.isAfter(b); d = d.plusDays(1)) if (isWorkday(d)) n++;
        return n;
    }

    private static boolean isWorkday(LocalDate d) {
        return d.getDayOfWeek() != DayOfWeek.SATURDAY && d.getDayOfWeek() != DayOfWeek.SUNDAY;
    }
}
