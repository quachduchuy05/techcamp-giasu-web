package techcamp.giasu.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import techcamp.giasu.model.*;
import techcamp.giasu.repo.Repos.*;

@Service @Transactional
public class LearnerService {
    private final Learners learners;
    private final Parents parents;
    public LearnerService(Learners learners, Parents parents) { this.learners = learners; this.parents = parents; }

    public List<Learner> list(Account parent) {
        var all = learners.findByParentOrderById(parent);
        // Chuyển hồ sơ một học sinh cũ sang người học chính, giữ nguyên dữ liệu.
        ParentProfile p = parents.findByAccount(parent).orElseThrow(Core::notFound);
        if (all.isEmpty() && p.getStudentName() != null && !p.getStudentName().isBlank()) {
            Learner l = new Learner(); l.setParent(parent); l.setName(p.getStudentName());
            l.setGrade(p.getGrade()); l.setSchool(p.getSchool()); l.setGoal(p.getGoal()); l.setConsentAt(p.getConsentAt());
            learners.save(l); p.setPrimaryLearner(l); all = List.of(l);
        }
        return all.stream().filter(l -> !l.isArchived()).toList();
    }

    public Learner choose(Account parent, Long id) {
        var all = list(parent);
        ParentProfile p = parents.findByAccount(parent).orElseThrow(Core::notFound);
        if (id == null || id == 0) return p.getPrimaryLearner() != null ? p.getPrimaryLearner() : all.stream().findFirst().orElse(null);
        Learner l = learners.findById(id).orElseThrow(Core::notFound);
        Core.own(l.getParent().getId().equals(parent.getId()) && !l.isArchived());
        return l;
    }

    public Learner save(Account parent, Long id, String name, LocalDate birthDate, String grade, String school, String goal, boolean consent) {
        Core.require(name != null && !name.isBlank(), "Nhập tên người học.");
        Core.require(birthDate == null || !birthDate.isAfter(LocalDate.now()), "Ngày sinh không được ở tương lai.");
        Learner l = id == null || id == 0 ? new Learner() : choose(parent, id);
        Core.require(consent || l.getConsentAt() != null, "Cần đồng ý xử lý dữ liệu của người học.");
        l.setParent(parent); l.setName(Core.text(name, 80)); l.setBirthDate(birthDate);
        l.setGrade(Core.text(grade, 100)); l.setSchool(Core.text(school, 200)); l.setGoal(Core.text(goal, 1000));
        if (l.getConsentAt() == null) l.setConsentAt(LocalDateTime.now());
        learners.save(l);
        ParentProfile p = parents.findByAccount(parent).orElseThrow(Core::notFound);
        if (p.getPrimaryLearner() == null || p.getPrimaryLearner().getId().equals(l.getId())) primary(p, l);
        return l;
    }

    public void primary(ParentProfile p, Learner l) {
        Core.own(l.getParent().getId().equals(p.getAccount().getId()) && !l.isArchived());
        p.setPrimaryLearner(l); p.setStudentName(l.getName()); p.setGrade(l.getGrade());
        p.setSchool(l.getSchool()); p.setGoal(l.getGoal()); p.setConsentAt(l.getConsentAt());
    }
}
