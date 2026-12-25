package techcamp.giasu.service;

import java.time.LocalDateTime;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import techcamp.giasu.model.*;
import techcamp.giasu.model.Types.*;
import techcamp.giasu.repo.Repos.*;

/**
 * Xác minh đa tầng của gia sư. Mỗi tầng tự suy ra từ dữ liệu sẵn có (CCCD, bằng cấp, bài kiểm tra, buổi gặp, hợp đồng),
 * riêng văn bằng và chuyên môn còn có phiếu đối soát thủ công ghi rõ nguồn, người kiểm và bằng chứng.
 */
@Service @Transactional
public class Verification {
    public static final List<String> SOURCES = List.of("Cơ sở đào tạo cấp bằng", "Cổng tra cứu văn bằng chính thức",
            "Gọi điện xác nhận với đơn vị cấp", "Bộ phận chuyên môn của trung tâm", "Nguồn khác");

    public record Layer(VerifyLayer type, LayerState state, String detail, LocalDateTime at) {
        public boolean done() { return state == LayerState.DONE; }
    }

    private final Certificates certificates;
    private final TestResults results;
    private final MeetingSlots meetings;
    private final VerificationChecks checks;
    private final Core core;

    public Verification(Certificates certificates, TestResults results, MeetingSlots meetings, VerificationChecks checks, Core core) {
        this.certificates = certificates; this.results = results; this.meetings = meetings; this.checks = checks; this.core = core;
    }

    public List<Layer> layers(TutorProfile t) {
        var certs = certificates.findByTutor(t);
        var all = checks.findByTutorOrderByCheckedAtDesc(t);
        var out = new ArrayList<Layer>();

        out.add(new Layer(VerifyLayer.ACCOUNT, LayerState.DONE, "Số điện thoại đã đăng ký", t.getAccount().getCreatedAt()));

        LayerState id = switch (t.getIdentityStatus()) {
            case APPROVED -> Boolean.FALSE.equals(t.getIdMatch()) ? LayerState.FAILED : LayerState.DONE;
            case PENDING -> LayerState.PENDING;
            case REJECTED -> LayerState.FAILED;
            default -> LayerState.TODO;
        };
        out.add(new Layer(VerifyLayer.IDENTITY, id, switch (id) {
            case DONE -> "Đã đối chiếu CCCD với ảnh chân dung"; case PENDING -> "Đang chờ đối chiếu";
            case FAILED -> "Chưa đạt, cần gửi lại"; default -> "Chưa gửi CCCD";
        }, null));

        var approved = certs.stream().filter(c -> c.getStatus() == Approval.APPROVED).toList();
        var degreeChecks = all.stream().filter(c -> c.getLayer() == VerifyLayer.DEGREE && c.getResult() == CheckResult.PASSED).toList();
        LayerState degree = !approved.isEmpty() ? LayerState.DONE
                : certs.stream().anyMatch(c -> c.getStatus() == Approval.PENDING) ? LayerState.PENDING
                : certs.isEmpty() ? LayerState.TODO : LayerState.FAILED;
        String degreeDetail = degree == LayerState.DONE
                ? approved.size() + " bằng cấp đã duyệt" + (approved.stream().anyMatch(c -> c.getSchoolStatus() == SchoolConfirm.CONFIRMED) ? ", trường đã xác nhận" : "") + (degreeChecks.isEmpty() ? " (duyệt trước khi có phiếu đối soát)" : ", đối soát qua: " + degreeChecks.getFirst().getSource())
                : degree == LayerState.PENDING ? "Đang chờ đối soát" : degree == LayerState.TODO ? "Chưa tải bằng cấp" : "Bằng cấp chưa đạt";
        out.add(new Layer(VerifyLayer.DEGREE, degree, degreeDetail, degreeChecks.isEmpty() ? null : degreeChecks.getFirst().getCheckedAt()));

        var manual = all.stream().filter(c -> c.getLayer() == VerifyLayer.EXPERTISE).findFirst().orElse(null);
        int need = core.number("TEST_PASS_PERCENT", 70);
        var best = results.findByTutorOrderByCreatedAtDesc(t).stream().filter(r -> r.getTotal() > 0)
                .max(Comparator.comparingInt(r -> r.getCorrect() * 100 / r.getTotal())).orElse(null);
        boolean testPassed = best != null && best.getCorrect() * 100 / best.getTotal() >= need;
        LayerState exp; String expDetail; LocalDateTime expAt = null;
        if (manual != null && manual.getResult() == CheckResult.PASSED) { exp = LayerState.DONE; expDetail = "Bộ phận chuyên môn đã kiểm chứng"; expAt = manual.getCheckedAt(); }
        else if (testPassed) { exp = LayerState.DONE; expDetail = "Bài kiểm tra đạt " + best.getCorrect() + "/" + best.getTotal() + " câu (" + best.getSubject() + ")"; expAt = best.getCreatedAt(); }
        else if (manual != null) { exp = LayerState.FAILED; expDetail = "Kiểm chứng chuyên môn chưa đạt"; }
        else if (best != null) { exp = LayerState.PENDING; expDetail = "Bài kiểm tra chưa đạt " + need + "%"; }
        else { exp = LayerState.TODO; expDetail = "Chưa làm bài kiểm tra"; }
        out.add(new Layer(VerifyLayer.EXPERTISE, exp, expDetail, expAt));

        var slots = meetings.findByTutorOrderByStartAtDesc(t);
        boolean met = slots.stream().anyMatch(m -> m.getStatus() == SlotStatus.ATTENDED);
        LayerState iv = met || t.getInterviewScore() != null ? LayerState.DONE
                : slots.stream().anyMatch(m -> m.getStatus() == SlotStatus.INVITED || m.getStatus() == SlotStatus.CONFIRMED) ? LayerState.PENDING : LayerState.TODO;
        out.add(new Layer(VerifyLayer.INTERVIEW, iv, iv == LayerState.DONE ? "Đã gặp và phỏng vấn tại văn phòng" : iv == LayerState.PENDING ? "Đã có lịch mời gặp" : "Chưa có buổi gặp", null));

        boolean signed = t.getContractSignedAt() != null;
        out.add(new Layer(VerifyLayer.CONTRACT, signed ? LayerState.DONE : t.getProfileStatus() == Approval.APPROVED ? LayerState.PENDING : LayerState.TODO,
                signed ? "Đã ký hợp đồng" : "Chưa ký hợp đồng", signed ? t.getContractSignedAt().atStartOfDay() : null));
        return out;
    }

    public long doneCount(List<Layer> layers) { return layers.stream().filter(Layer::done).count(); }

    /** Ghi một phiếu đối soát. Bằng chứng (nếu có) lưu riêng tư. */
    public VerificationCheck record(TutorProfile t, Certificate cert, VerifyLayer layer, CheckResult result,
                                    String source, String note, String evidence, Account by) {
        Core.require(layer == VerifyLayer.DEGREE || layer == VerifyLayer.EXPERTISE, "Tầng này tự cập nhật, không ghi phiếu thủ công.");
        Core.require(!source.isBlank(), "Hãy chọn nguồn đối soát.");
        Core.require(SOURCES.contains(source), "Nguồn đối soát không hợp lệ.");
        if (result == CheckResult.FAILED) Core.require(!note.isBlank(), "Kết quả không đạt phải ghi lý do.");
        VerificationCheck c = new VerificationCheck();
        c.setTutor(t); c.setCertificate(cert); c.setLayer(layer); c.setResult(result);
        c.setSource(source); c.setNote(Core.text(note, 500)); c.setEvidence(evidence); c.setCheckedBy(by);
        return checks.save(c);
    }

    public List<VerificationCheck> history(TutorProfile t) { return checks.findByTutorOrderByCheckedAtDesc(t); }
}
