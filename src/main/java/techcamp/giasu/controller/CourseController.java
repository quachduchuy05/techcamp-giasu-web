package techcamp.giasu.controller;

import java.security.Principal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import techcamp.giasu.model.*;
import techcamp.giasu.model.Types.*;
import techcamp.giasu.repo.Repos.*;
import techcamp.giasu.service.Core;
import techcamp.giasu.service.Courses;
import techcamp.giasu.service.Courses.Row;

/** Giáo trình chuẩn, cam kết của gia sư và tiến độ học tập theo chuyên đề (FR-AD-41, FR-GS-40, FR-PH-33, FR-PH-34, FR-GS-41, FR-AD-43). */
@Controller
@Transactional
public class CourseController {
    private final Curricula curricula;
    private final CourseAssignments assignments;
    private final Lessons lessons;
    private final Courses courses;
    private final Core core;

    public CourseController(Curricula curricula, CourseAssignments assignments, Lessons lessons, Courses courses, Core core) {
        this.curricula = curricula; this.assignments = assignments; this.lessons = lessons; this.courses = courses; this.core = core;
    }

    public record CurRow(Curriculum c, int versions, long classes) {}
    public record Assigned(CourseAssignment a, int percent, boolean outdated, long review) {}
    public record Card(CourseAssignment a, List<Row> rows, int percent, List<Row> review, List<Lesson> reports) {}

    // ----- Admin: quản lý giáo trình -----

    @GetMapping("/admin/giao-trinh")
    String list(Model model) {
        Map<String, Curriculum> latest = new LinkedHashMap<>();
        Map<String, Integer> versions = new LinkedHashMap<>();
        for (Curriculum c : curricula.findAllByOrderByTitleAscVersionDesc()) {
            latest.putIfAbsent(c.getCode(), c);
            versions.merge(c.getCode(), 1, Integer::sum);
        }
        model.addAttribute("rows", latest.values().stream().map(c -> new CurRow(c, versions.get(c.getCode()),
                assignments.findByCurriculumCodeAndActiveTrueOrderByAssignedAtDesc(c.getCode()).size())).toList());
        addCatalog(model);
        return "admin/curricula";
    }

    private void addCatalog(Model model) {
        model.addAttribute("subjects", core.names(CatalogType.SUBJECT));
        model.addAttribute("grades", core.names(CatalogType.GRADE));
    }

    private static String clean(String topics) {
        return String.join("\n", java.util.Arrays.stream(topics.split("\\R")).map(String::strip).filter(s -> !s.isEmpty()).distinct().toList());
    }

    @PostMapping("/admin/giao-trinh")
    String create(@RequestParam String title, @RequestParam String subject, @RequestParam String grade, @RequestParam String topics,
                  Principal principal, RedirectAttributes ra) {
        String list = clean(topics);
        Core.require(!title.isBlank() && !subject.isBlank() && !grade.isBlank(), "Nhập đủ tên, môn và cấp lớp.");
        Core.require(!list.isEmpty(), "Nhập ít nhất một chuyên đề, mỗi chuyên đề một dòng.");
        Curriculum c = new Curriculum();
        c.setCode("GT" + System.currentTimeMillis() % 100000000L);
        c.setTitle(Core.text(title, 150)); c.setSubject(subject); c.setGrade(grade); c.setTopics(list);
        curricula.save(c);
        core.audit(principal, "Tạo giáo trình " + c.getTitle() + " phiên bản 1");
        ra.addFlashAttribute("ok", "Đã tạo giáo trình.");
        return "redirect:/admin/giao-trinh/" + c.getId();
    }

    @GetMapping("/admin/giao-trinh/{id}")
    String detail(@PathVariable Long id, Model model) {
        Curriculum c = curricula.findById(id).orElseThrow(Core::notFound);
        List<Curriculum> versions = curricula.findByCodeOrderByVersionDesc(c.getCode());
        Curriculum current = versions.get(0);
        var assigned = assignments.findByCurriculumCodeAndActiveTrueOrderByAssignedAtDesc(c.getCode()).stream().map(a -> {
            var rows = courses.rows(a);
            return new Assigned(a, Courses.percent(rows), a.getCurriculum().getVersion() != current.getVersion(),
                    rows.stream().filter(Row::needReview).count());
        }).toList();
        model.addAttribute("c", current);
        model.addAttribute("versions", versions);
        model.addAttribute("assigned", assigned);
        model.addAttribute("classes", courses.classes());
        addCatalog(model);
        return "admin/curriculum";
    }

    @PostMapping("/admin/giao-trinh/{id}/phien-ban")
    String newVersion(@PathVariable Long id, @RequestParam String title, @RequestParam String subject, @RequestParam String grade,
                      @RequestParam String topics, Principal principal, RedirectAttributes ra) {
        Curriculum old = curricula.findById(id).orElseThrow(Core::notFound);
        List<Curriculum> all = curricula.findByCodeOrderByVersionDesc(old.getCode());
        Core.require(all.get(0).getId().equals(old.getId()), "Chỉ sửa được từ phiên bản mới nhất.");
        String list = clean(topics);
        Core.require(!title.isBlank() && !list.isEmpty(), "Nhập đủ tên và ít nhất một chuyên đề.");
        Core.require(!list.equals(old.getTopics()) || !title.strip().equals(old.getTitle()) || !subject.equals(old.getSubject()) || !grade.equals(old.getGrade()),
                "Chưa có thay đổi nào so với phiên bản hiện tại.");
        Curriculum next = new Curriculum();
        next.setCode(old.getCode()); next.setVersion(old.getVersion() + 1);
        next.setTitle(Core.text(title, 150)); next.setSubject(subject); next.setGrade(grade); next.setTopics(list); next.setActive(old.isActive());
        curricula.save(next);
        core.audit(principal, "Phát hành giáo trình " + next.getTitle() + " phiên bản " + next.getVersion());
        ra.addFlashAttribute("ok", "Đã phát hành phiên bản " + next.getVersion() + ". Các lớp đang dùng bản cũ vẫn giữ bản đó cho đến khi bạn cập nhật.");
        return "redirect:/admin/giao-trinh/" + next.getId();
    }

    @PostMapping("/admin/giao-trinh/{id}/ngung")
    String toggle(@PathVariable Long id, Principal principal, RedirectAttributes ra) {
        Curriculum c = curricula.findById(id).orElseThrow(Core::notFound);
        Curriculum current = curricula.findByCodeOrderByVersionDesc(c.getCode()).get(0);
        current.setActive(!current.isActive());
        core.audit(principal, (current.isActive() ? "Dùng lại" : "Ngừng sử dụng") + " giáo trình " + current.getTitle());
        ra.addFlashAttribute("ok", current.isActive() ? "Đã dùng lại giáo trình." : "Đã ngừng sử dụng. Các lớp đang dùng vẫn giữ nguyên.");
        return "redirect:/admin/giao-trinh/" + current.getId();
    }

    @PostMapping("/admin/giao-trinh/{id}/gan")
    String assign(@PathVariable Long id, @RequestParam Long lesson, Principal principal, RedirectAttributes ra) {
        Curriculum c = curricula.findById(id).orElseThrow(Core::notFound);
        Curriculum current = curricula.findByCodeOrderByVersionDesc(c.getCode()).get(0);
        Core.require(current.isActive(), "Giáo trình đã ngừng sử dụng, không gán thêm cho lớp mới.");
        Lesson l = lessons.findById(lesson).orElseThrow(Core::notFound);
        CourseAssignment a = courses.assign(current, l.getTutor(), l.getParent(), l.getLearner(), Courses.studentOf(l));
        announce(a, "Trung tâm đã gán giáo trình \"" + current.getTitle() + "\" (phiên bản " + current.getVersion() + ") cho lớp của " + a.getStudentName() + ".");
        core.audit(principal, "Gán giáo trình " + current.getTitle() + " phiên bản " + current.getVersion() + " cho lớp " + a.getStudentName() + " (gia sư #" + a.getTutor().getId() + ")");
        ra.addFlashAttribute("ok", "Đã gán giáo trình. Gia sư cần xác nhận cam kết trước khi dạy.");
        return "redirect:/admin/giao-trinh/" + current.getId();
    }

    @PostMapping("/admin/giao-trinh/lop/{aid}/cap-nhat")
    String upgrade(@PathVariable Long aid, Principal principal, RedirectAttributes ra) {
        CourseAssignment a = assignments.findById(aid).orElseThrow(Core::notFound);
        Core.require(a.isActive(), "Lớp này đã chuyển sang phiên bản khác.");
        Curriculum current = curricula.findByCodeOrderByVersionDesc(a.getCurriculum().getCode()).get(0);
        Core.require(current.getVersion() != a.getCurriculum().getVersion(), "Lớp đã dùng phiên bản mới nhất.");
        CourseAssignment fresh = courses.assign(current, a.getTutor(), a.getParent(), a.getLearner(), a.getStudentName());
        announce(fresh, "Giáo trình \"" + current.getTitle() + "\" của lớp " + fresh.getStudentName() + " đã lên phiên bản " + current.getVersion() + ". Gia sư xác nhận lại cam kết.");
        core.audit(principal, "Chuyển lớp " + fresh.getStudentName() + " sang giáo trình " + current.getTitle() + " phiên bản " + current.getVersion());
        ra.addFlashAttribute("ok", "Đã chuyển lớp sang phiên bản " + current.getVersion() + ".");
        return "redirect:/admin/giao-trinh/" + current.getId();
    }

    @GetMapping("/admin/giao-trinh/lop/{aid}")
    String adminCourse(@PathVariable Long aid, Model model) {
        CourseAssignment a = assignments.findById(aid).orElseThrow(Core::notFound);
        model.addAttribute("card", card(a));
        return "admin/course";
    }

    private void announce(CourseAssignment a, String text) {
        core.notify(a.getTutor().getAccount(), text, "/gs/giao-trinh/" + a.getId());
        if (a.getParent() != null) core.notify(a.getParent(), text.replace("Gia sư xác nhận lại cam kết.", ""), "/ph/giao-trinh");
    }

    private Card card(CourseAssignment a) {
        var rows = courses.rows(a);
        return new Card(a, rows, Courses.percent(rows), rows.stream().filter(Row::needReview).toList(), courses.reports(a, 5));
    }

    // ----- Gia sư -----

    @GetMapping("/gs/giao-trinh")
    String tutorList(Principal principal, Model model) {
        TutorProfile t = core.tutor(principal);
        model.addAttribute("items", assignments.findByTutorAndActiveTrueOrderByAssignedAtDesc(t).stream().map(this::card).toList());
        model.addAttribute("heading", "Giáo trình & tiến độ");
        return "gs/courses";
    }

    private CourseAssignment mine(Long id, Principal principal) {
        TutorProfile t = core.tutor(principal);
        CourseAssignment a = assignments.findById(id).orElseThrow(Core::notFound);
        Core.own(a.getTutor().getId().equals(t.getId()));
        return a;
    }

    @GetMapping("/gs/giao-trinh/{id}")
    String tutorCourse(@PathVariable Long id, Principal principal, Model model) {
        CourseAssignment a = mine(id, principal);
        model.addAttribute("card", card(a));
        model.addAttribute("pledged", a.getPledgedAt() != null && a.getPledgedVersion() != null && a.getPledgedVersion() == a.getCurriculum().getVersion());
        model.addAttribute("statuses", TopicStatus.values());
        model.addAttribute("heading", "Tiến độ học sinh");
        model.addAttribute("back", "/gs/giao-trinh");
        model.addAttribute("hideTabs", true);
        return "gs/course";
    }

    @PostMapping("/gs/giao-trinh/{id}/cam-ket")
    String pledge(@PathVariable Long id, @RequestParam(defaultValue = "false") boolean agree, Principal principal, RedirectAttributes ra) {
        CourseAssignment a = mine(id, principal);
        Core.require(a.isActive(), "Lớp này đã chuyển sang phiên bản giáo trình khác.");
        Core.require(agree, "Hãy tích xác nhận cam kết dạy đúng giáo trình.");
        a.setPledgedAt(LocalDateTime.now()); a.setPledgedVersion(a.getCurriculum().getVersion());
        ra.addFlashAttribute("ok", "Đã ghi nhận cam kết dạy đúng giáo trình phiên bản " + a.getCurriculum().getVersion() + ".");
        return "redirect:/gs/giao-trinh/" + id;
    }

    @PostMapping("/gs/giao-trinh/{id}/tien-do")
    String saveProgress(@PathVariable Long id, @RequestParam Map<String, String> p, Principal principal, RedirectAttributes ra) {
        CourseAssignment a = mine(id, principal);
        Core.require(a.isActive(), "Lớp này đã chuyển sang phiên bản giáo trình khác.");
        Core.require(a.getPledgedAt() != null && a.getPledgedVersion() == a.getCurriculum().getVersion(), "Hãy xác nhận cam kết giáo trình trước khi cập nhật tiến độ.");
        int changed = 0, i = 0;
        for (String topic : a.getCurriculum().topicList()) {
            TopicStatus status;
            try { status = TopicStatus.valueOf(p.getOrDefault("status" + i, "NOT_STARTED")); }
            catch (IllegalArgumentException e) { throw new techcamp.giasu.service.BizException("Trạng thái chuyên đề không hợp lệ."); }
            String c = p.getOrDefault("comp" + i, "");
            Integer comp = null;
            if (!c.isBlank()) {
                Core.require(c.matches("[1-5]"), "Mức tiếp thu từ 1 đến 5.");
                comp = Integer.valueOf(c);
            }
            if (courses.save(a, topic, status, comp, p.containsKey("review" + i), Core.text(p.getOrDefault("note" + i, ""), 500))) changed++;
            i++;
        }
        if (changed > 0 && a.getParent() != null) {
            core.notify(a.getParent(), "Gia sư vừa cập nhật tiến độ học tập của " + a.getStudentName() + ".", "/ph/giao-trinh");
        }
        ra.addFlashAttribute("ok", changed == 0 ? "Không có thay đổi nào." : "Đã lưu tiến độ " + changed + " chuyên đề.");
        return "redirect:/gs/giao-trinh/" + id;
    }

    // ----- Phụ huynh -----

    @GetMapping("/ph/giao-trinh")
    String parentList(Principal principal, Model model) {
        Account me = core.me(principal);
        model.addAttribute("items", new ArrayList<>(assignments.findByParentAndActiveTrueOrderByAssignedAtDesc(me).stream().map(this::card).toList()));
        model.addAttribute("heading", "Giáo trình & tiến độ");
        return "ph/courses";
    }
}
