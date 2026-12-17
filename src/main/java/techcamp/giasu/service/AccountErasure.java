package techcamp.giasu.service;

import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import techcamp.giasu.model.*;
import techcamp.giasu.model.Types.*;
import techcamp.giasu.repo.Repos.*;

@Service @Transactional @RequiredArgsConstructor
public class AccountErasure {
    private final Parents parents;
    private final Learners learners;
    private final Tutors tutors;
    private final Students students;
    private final Lessons lessons;
    private final Requests requests;
    private final Invitations invitations;
    private final Messages messages;
    private final Notifications notifications;
    private final PushDevices devices;
    private final Certificates certificates;
    private final ProfileChanges changes;
    private final Tickets tickets;
    private final Reviews reviews;
    private final Receipts receipts;
    private final Core core;

    public void erase(Account u) {
        Core.require(u.getRole() != Role.ADMIN, "Không xóa quản trị viên qua chức năng này.");
        var related = lessons.findAll().stream().filter(l -> same(l.getParent(), u) || same(l.getTutor().getAccount(), u)).toList();
        Core.require(related.stream().noneMatch(l -> l.getStatus() == LessonStatus.UPCOMING || l.getStatus() == LessonStatus.ONGOING
                || l.getStatus() == LessonStatus.REQUESTED), "Hãy xử lý các buổi học đang chờ hoặc đang diễn ra trước khi xóa.");
        devices.findByAccount(u).forEach(devices::delete);
        messages.involving(u).forEach(messages::delete);
        notifications.findAll().stream().filter(n -> same(n.getAccount(), u)).forEach(notifications::delete);
        u.setFullName("Người dùng đã xóa"); u.setUsername("deleted-" + u.getId()); u.setLocked(true); u.setLockedUntil(null);
        u.setPassword("{erased}" + UUID.randomUUID()); u.setTotpSecret(null); u.setLockReason("Đã xóa theo yêu cầu");
        parents.findByAccount(u).ifPresent(p -> {
            p.setStudentName(""); p.setAddress(""); p.setArea(""); p.setGrade(""); p.setSchool(""); p.setGoal("");
            p.setLat(null); p.setLng(null); p.setPrimaryLearner(null); p.setAcceptingInvites(false);
        });
        learners.findByParentOrderById(u).forEach(l -> {
            l.setName("Người học đã xóa"); l.setBirthDate(null); l.setSchool(""); l.setGoal(""); l.setGrade(""); l.setArchived(true);
        });
        requests.findByParentOrderByCreatedAtDesc(u).forEach(r -> {
            r.setAddress(""); r.setLat(null); r.setLng(null); r.setNote(""); r.setBuilding(null); r.setWeakPoints(null); r.setCancelReason(null);
            if (r.getStatus() == RequestStatus.OPEN) r.setStatus(RequestStatus.CANCELLED);
            invitations.findByRequest(r).stream().filter(i -> i.getStatus() == InviteStatus.PENDING).forEach(i -> i.setStatus(InviteStatus.DECLINED));
        });
        related.forEach(l -> {
            if (same(l.getParent(), u)) { l.setStudentName("Người học đã xóa"); l.setLocation(""); l.setLat(null); l.setLng(null); }
            remove(l.getReportPhoto(), true); l.setReportPhoto(null);
            l.setReportContent(null); l.setComprehension(null); l.setHomework(null); l.setNextPlan(null); l.setTrialComment(null); l.setAdminNote(null);
            l.setCheckInLat(null); l.setCheckInLng(null); l.setCheckOutLat(null); l.setCheckOutLng(null);
        });
        tutors.findByAccount(u).ifPresent(t -> {
            Arrays.asList(t.getIdFront(), t.getIdBack(), t.getPortrait()).forEach(f -> remove(f, true)); remove(t.getAvatar(), false);
            certificates.findByTutor(t).forEach(c -> { remove(c.getFile(), true); certificates.delete(c); });
            changes.findAll().stream().filter(c -> c.getTutor().getId().equals(t.getId())).forEach(changes::delete);
            students.findByTutor(t).forEach(s -> { s.setName("Người học đã xóa"); s.setContact(""); });
            invitations.findByTutorOrderByCreatedAtDesc(t).stream().filter(i -> i.getStatus() == InviteStatus.PENDING).forEach(i -> i.setStatus(InviteStatus.DECLINED));
            t.setBio(""); t.setAchievements(""); t.setStrengths(null); t.setSchool(null); t.setBuilding(null); t.setArea(null);
            t.setAvatar(null); t.setIdFront(null); t.setIdBack(null); t.setPortrait(null); t.setLat(null); t.setLng(null);
            t.setAvailable(false); t.setProfileStatus(Approval.NONE); t.setIdentityStatus(Approval.NONE);
        });
        tickets.findAll().stream().filter(t -> same(t.getAuthor(), u) || same(t.getTarget(), u)).forEach(t -> {
            t.setSubject("Phiếu đã ẩn danh"); t.setContent(""); t.setReply(""); t.setExplanation("");
        });
        reviews.findAll().stream().filter(r -> same(r.getParent(), u) || same(r.getTutor().getAccount(), u)).forEach(r -> {
            r.setComment(""); r.setTutorReply(null); r.setReportReason(null);
        });
        receipts.findAll().stream().filter(r -> same(r.getParent(), u) || same(r.getTutor().getAccount(), u)).forEach(r -> {
            r.setStudentName("Người học đã xóa"); r.setNote(null);
        });
    }
    private static boolean same(Account a, Account b) { return a != null && a.getId().equals(b.getId()); }
    private void remove(String name, boolean privateFile) { if (name != null) core.delete(name, privateFile); }
}
