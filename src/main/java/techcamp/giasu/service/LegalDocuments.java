package techcamp.giasu.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import techcamp.giasu.model.*;
import techcamp.giasu.repo.Repos.*;

@Service @Transactional
public class LegalDocuments {
    private final LegalRevisions revisions;
    public LegalDocuments(LegalRevisions revisions) { this.revisions = revisions; }
    public List<LegalRevision> history(Setting s) { return revisions.findByCodeOrderByEffectiveDateDescIdDesc(s.getCode()); }
    public record Document(String content, String versionNumber, LocalDate effectiveDate) {}
    public Document effective(Setting s) {
        var history = history(s);
        if (history.isEmpty()) return new Document(s.getContent(), Integer.toString(s.getVersionNumber()), s.getEffectiveDate());
        return history.stream().filter(r -> !r.getEffectiveDate().isAfter(LocalDate.now())).findFirst()
                .map(r -> new Document(r.getContent(), r.getVersionLabel(), r.getEffectiveDate()))
                .orElse(new Document("Chưa có phiên bản có hiệu lực.", "—", null));
    }
    public void publish(Setting s, String content, LocalDate date, String label, String author) {
        Core.require(!content.isBlank(), "Nhập nội dung văn bản.");
        if (date == null) date = LocalDate.now();
        var old = history(s);
        if (old.isEmpty()) {
            revisions.save(revision(s, s.getContent(), s.getEffectiveDate() == null ? LocalDate.of(1970, 1, 1) : s.getEffectiveDate(),
                    Integer.toString(s.getVersionNumber()), s.getVersionNumber(), s.getUpdatedBy()));
        }
        String version = label == null || label.isBlank() ? Integer.toString(s.getVersionNumber() + 1) : label.strip().replaceFirst("^[vV]", "");
        Core.require(version.matches("[0-9]{1,5}(\\.[0-9]{1,5}){0,2}"), "Phiên bản có dạng 2, 2.1 hoặc 2.1.1.");
        Core.require(history(s).stream().noneMatch(r -> r.getVersionLabel().equals(version)), "Số phiên bản đã tồn tại.");
        int number = s.getVersionNumber() + 1;
        revisions.save(revision(s, content, date, version, number, author));
        s.setVersion(number); s.setContent(content); s.setEffectiveDate(date); s.setUpdatedBy(author); s.setUpdatedAt(LocalDateTime.now());
    }
    private LegalRevision revision(Setting s, String content, LocalDate date, String label, int number, String author) {
        LegalRevision r = new LegalRevision(); r.setCode(s.getCode()); r.setContent(content); r.setEffectiveDate(date);
        r.setVersionLabel(label); r.setRevisionNumber(number); r.setPublishedBy(author); return r;
    }
}
