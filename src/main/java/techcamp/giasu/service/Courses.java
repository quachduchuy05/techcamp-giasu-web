package techcamp.giasu.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.stereotype.Service;
import techcamp.giasu.model.*;
import techcamp.giasu.model.Types.*;
import techcamp.giasu.repo.Repos.*;

/** Giáo trình gán cho lớp và tiến độ theo chuyên đề. Một lớp là một gia sư dạy một học sinh. */
@Service
public class Courses {
    private final Lessons lessons;
    private final CourseAssignments assignments;
    private final TopicProgresses progress;
    private final Core core;

    public Courses(Lessons lessons, CourseAssignments assignments, TopicProgresses progress, Core core) {
        this.lessons = lessons; this.assignments = assignments; this.progress = progress; this.core = core;
    }

    /** Một dòng tiến độ: chuyên đề cùng trạng thái hiện có. */
    public record Row(int index, String topic, TopicStatus status, Integer comprehension, boolean needReview, String note) {}

    /** Một lớp đang có buổi học, dùng để chọn khi gán giáo trình. */
    public record ClassRef(Lesson lesson, String student) {
        public Long id() { return lesson.getId(); }
    }

    private static String key(TutorProfile t, Account parent, String student) {
        return t.getId() + "|" + (parent == null ? 0 : parent.getId()) + "|" + student;
    }

    public static String studentOf(Lesson l) {
        if (l.getLearner() != null && l.getLearner().getName() != null) return l.getLearner().getName();
        return l.getStudentName() == null ? "Học sinh" : l.getStudentName();
    }

    /** Các lớp có ít nhất một buổi chưa hủy, mỗi lớp lấy buổi mới nhất. */
    public List<ClassRef> classes() {
        Map<String, ClassRef> byKey = new LinkedHashMap<>();
        for (Lesson l : lessons.findAllByOrderByStartAtDesc()) {
            if (l.getStatus() == LessonStatus.CANCELLED) continue;
            byKey.putIfAbsent(key(l.getTutor(), l.getParent(), studentOf(l)), new ClassRef(l, studentOf(l)));
        }
        return new ArrayList<>(byKey.values());
    }

    public boolean sameClass(CourseAssignment a, Lesson l) {
        return a.getTutor().getId().equals(l.getTutor().getId())
                && Objects.equals(a.getParent() == null ? null : a.getParent().getId(), l.getParent() == null ? null : l.getParent().getId())
                && Objects.equals(a.getStudentName(), studentOf(l));
    }

    public List<Row> rows(CourseAssignment a) {
        Map<String, TopicProgress> saved = new LinkedHashMap<>();
        for (TopicProgress p : progress.findByAssignment(a)) saved.put(p.getTopic(), p);
        List<Row> out = new ArrayList<>();
        int i = 0;
        for (String topic : a.getCurriculum().topicList()) {
            TopicProgress p = saved.get(topic);
            out.add(new Row(i++, topic, p == null ? TopicStatus.NOT_STARTED : p.getStatus(),
                    p == null ? null : p.getComprehension(), p != null && p.isNeedReview(), p == null ? "" : p.getNote()));
        }
        return out;
    }

    public static int percent(List<Row> rows) {
        if (rows.isEmpty()) return 0;
        return (int) Math.round(rows.stream().filter(r -> r.status() == TopicStatus.DONE).count() * 100.0 / rows.size());
    }

    public int percent(CourseAssignment a) { return percent(rows(a)); }

    /** Lưu tiến độ một chuyên đề, trả true nếu có thay đổi. */
    public boolean save(CourseAssignment a, String topic, TopicStatus status, Integer comprehension, boolean review, String note) {
        TopicProgress p = progress.findByAssignment(a).stream().filter(x -> topic.equals(x.getTopic())).findFirst().orElse(null);
        if (p == null) {
            if (status == TopicStatus.NOT_STARTED && comprehension == null && !review && note.isEmpty()) return false;
            p = new TopicProgress(); p.setAssignment(a); p.setTopic(topic);
        } else if (p.getStatus() == status && Objects.equals(p.getComprehension(), comprehension) && p.isNeedReview() == review
                && Objects.equals(p.getNote() == null ? "" : p.getNote(), note)) {
            return false;
        }
        p.setStatus(status); p.setComprehension(comprehension); p.setNeedReview(review); p.setNote(note);
        p.setUpdatedAt(java.time.LocalDateTime.now());
        progress.save(p);
        return true;
    }

    /** Gán giáo trình cho lớp, chuyển lớp từ bản cũ sang nếu đã có và mang theo tiến độ trùng tên chuyên đề. */
    public CourseAssignment assign(Curriculum c, TutorProfile tutor, Account parent, Learner learner, String student) {
        CourseAssignment fresh = new CourseAssignment();
        fresh.setCurriculum(c); fresh.setTutor(tutor); fresh.setParent(parent); fresh.setLearner(learner); fresh.setStudentName(student);
        List<CourseAssignment> olds = assignments.findByTutorAndActiveTrueOrderByAssignedAtDesc(tutor).stream()
                .filter(x -> Objects.equals(x.getStudentName(), student)
                        && Objects.equals(x.getParent() == null ? null : x.getParent().getId(), parent == null ? null : parent.getId()))
                .toList();
        assignments.save(fresh);
        var topics = c.topicList();
        for (CourseAssignment old : olds) {
            old.setActive(false);
            for (TopicProgress p : progress.findByAssignment(old)) {
                if (!topics.contains(p.getTopic())) continue;
                if (progress.findByAssignment(fresh).stream().anyMatch(x -> x.getTopic().equals(p.getTopic()))) continue;
                TopicProgress copy = new TopicProgress();
                copy.setAssignment(fresh); copy.setTopic(p.getTopic()); copy.setStatus(p.getStatus());
                copy.setComprehension(p.getComprehension()); copy.setNeedReview(p.isNeedReview()); copy.setNote(p.getNote());
                progress.save(copy);
            }
        }
        return fresh;
    }

    /** Buổi học đã có báo cáo của lớp, mới nhất trước. */
    public List<Lesson> reports(CourseAssignment a, int max) {
        return lessons.findByTutorOrderByStartAtDesc(a.getTutor()).stream()
                .filter(l -> l.getReportedAt() != null && sameClass(a, l))
                .limit(max).toList();
    }
}
