package techcamp.giasu.repo;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import techcamp.giasu.model.*;
import techcamp.giasu.model.Types.*;

public interface Repos {
    interface PushDevices extends JpaRepository<PushDevice, Long> {
        List<PushDevice> findByAccount(Account account);
        void deleteByEndpoint(String endpoint);
    }
    interface StoredFiles extends JpaRepository<StoredFile, Long> {
        Optional<StoredFile> findByNameAndRestricted(String name, boolean restricted);
    }
    interface ServerSecrets extends JpaRepository<ServerSecret, Long> {
        Optional<ServerSecret> findByCode(String code);
    }
    interface LoginFailures extends JpaRepository<LoginFailure, Long> {
        Optional<LoginFailure> findByAttemptKey(String attemptKey);
    }
    interface Accounts extends JpaRepository<Account, Long> {
        Optional<Account> findByUsername(String username);
        List<Account> findByRoleOrderByCreatedAtDesc(Role role);
    }
    interface Parents extends JpaRepository<ParentProfile, Long> {
        Optional<ParentProfile> findByAccount(Account a);
    }
    interface Tutors extends JpaRepository<TutorProfile, Long> {
        Optional<TutorProfile> findByAccount(Account a);
        /** Nạp luôn tài khoản trong một truy vấn, tránh mỗi gia sư một truy vấn riêng. */
        @Override @org.springframework.data.jpa.repository.EntityGraph(attributePaths = "account")
        List<TutorProfile> findAll();
    }
    interface VerificationChecks extends JpaRepository<VerificationCheck, Long> {
        List<VerificationCheck> findByTutorOrderByCheckedAtDesc(TutorProfile t);
    }
    interface Certificates extends JpaRepository<Certificate, Long> {
        List<Certificate> findByTutor(TutorProfile t);
        List<Certificate> findByStatus(Approval s);
    }
    interface Requests extends JpaRepository<TutorRequest, Long> {
        List<TutorRequest> findByParentOrderByCreatedAtDesc(Account parent);
        List<TutorRequest> findByStatusOrderByCreatedAtDesc(RequestStatus s);
    }
        interface Invitations extends JpaRepository<Invitation, Long> {
        List<Invitation> findByRequest(TutorRequest r);
        List<Invitation> findByTutorOrderByCreatedAtDesc(TutorProfile t);
        Optional<Invitation> findByRequestAndTutor(TutorRequest r, TutorProfile t);
    }
    interface Lessons extends JpaRepository<Lesson, Long> {
        List<Lesson> findByParentConfirmedFalseAndReportedAtBefore(java.time.LocalDateTime time);
        List<Lesson> findByParentOrderByStartAtDesc(Account parent);
        List<Lesson> findByTutorOrderByStartAtDesc(TutorProfile t);
        List<Lesson> findAllByOrderByStartAtDesc();
    }
    interface Students extends JpaRepository<Student, Long> {
        List<Student> findByTutor(TutorProfile t);
    }
    interface Learners extends JpaRepository<Learner, Long> {
        List<Learner> findByParentOrderById(Account parent);
    }
    interface Receipts extends JpaRepository<Receipt, Long> {
        List<Receipt> findByTutorOrderByCreatedAtDesc(TutorProfile t);
        List<Receipt> findByParentOrderByCreatedAtDesc(Account parent);
    }
    interface Messages extends JpaRepository<Message, Long> {
        @Query("select m from Message m where m.sender = :a or m.receiver = :a order by m.sentAt desc, m.id desc")
        List<Message> involving(@Param("a") Account a);
        @Query("select m from Message m where (m.sender = :a and m.receiver = :b) or (m.sender = :b and m.receiver = :a) order by m.sentAt, m.id")
        List<Message> between(@Param("a") Account a, @Param("b") Account b);
        long countByReceiverAndSeenFalse(Account receiver);
    }
    interface Tickets extends JpaRepository<Ticket, Long> {
        List<Ticket> findByAuthorOrderByCreatedAtDesc(Account a);
        List<Ticket> findAllByOrderByCreatedAtDesc();
    }
    interface Reviews extends JpaRepository<Review, Long> {
        List<Review> findByTutorAndHiddenFalseOrderByCreatedAtDesc(TutorProfile t);
        Optional<Review> findByTutorAndParent(TutorProfile t, Account parent);
        List<Review> findAllByOrderByCreatedAtDesc();
        /** Mỗi dòng: mã gia sư, điểm trung bình, số đánh giá (chỉ đánh giá đang hiện). */
        @Query("select r.tutor.id, avg(r.stars), count(r) from Review r where r.hidden = false group by r.tutor.id")
        List<Object[]> ratingSummary();
    }
    interface Notifications extends JpaRepository<Notification, Long> {
        List<Notification> findTop50ByAccountOrderByCreatedAtDesc(Account a);
        long countByAccountAndSeenFalse(Account a);
    }
    interface AuditLogs extends JpaRepository<AuditLog, Long> {
        List<AuditLog> findTop200ByOrderByCreatedAtDesc();
    }
        interface Questions extends JpaRepository<Question, Long> {
        List<Question> findBySubjectOrderById(String subject);
    }
    interface TestResults extends JpaRepository<TestResult, Long> {
        List<TestResult> findByTutorOrderByCreatedAtDesc(TutorProfile t);
    }
    interface Violations extends JpaRepository<Violation, Long> {
        List<Violation> findByAccountOrderByCreatedAtDesc(Account a);
    }
    interface Catalog extends JpaRepository<CatalogItem, Long> {
        List<CatalogItem> findByTypeOrderById(CatalogType type);
    }
    interface MeetingSlots extends JpaRepository<MeetingSlot, Long> {
        List<MeetingSlot> findByStartAtBetweenOrderByStartAt(java.time.LocalDateTime from, java.time.LocalDateTime to);
        List<MeetingSlot> findByTutorOrderByStartAtDesc(TutorProfile t);
        List<MeetingSlot> findByStatusOrderByStartAt(SlotStatus s);
    }
    interface ProfileChanges extends JpaRepository<ProfileChange, Long> {
        List<ProfileChange> findByStatusOrderByCreatedAtDesc(ChangeStatus s);
        List<ProfileChange> findByTutorAndStatus(TutorProfile t, ChangeStatus s);
        List<ProfileChange> findAllByOrderByCreatedAtDesc();
    }
    interface ErasureRequests extends JpaRepository<ErasureRequest, Long> {
        List<ErasureRequest> findAllByOrderByCreatedAtDesc();
        List<ErasureRequest> findByAccountAndStatus(Account a, ErasureStatus s);
    }
    interface Broadcasts extends JpaRepository<BroadcastLog, Long> {
        List<BroadcastLog> findTop20ByOrderByCreatedAtDesc();
        List<BroadcastLog> findBySentFalseAndScheduledAtBefore(java.time.LocalDateTime t);
    }
    interface Settings extends JpaRepository<Setting, Long> {
        Optional<Setting> findByCode(String code);
    }
    interface LegalRevisions extends JpaRepository<LegalRevision, Long> {
        List<LegalRevision> findByCodeOrderByEffectiveDateDescIdDesc(String code);
    }
    interface Curricula extends JpaRepository<Curriculum, Long> {
        List<Curriculum> findByCodeOrderByVersionDesc(String code);
        List<Curriculum> findAllByOrderByTitleAscVersionDesc();
    }
    interface CourseAssignments extends JpaRepository<CourseAssignment, Long> {
        List<CourseAssignment> findByTutorAndActiveTrueOrderByAssignedAtDesc(TutorProfile t);
        List<CourseAssignment> findByParentAndActiveTrueOrderByAssignedAtDesc(Account parent);
        List<CourseAssignment> findByCurriculumCodeAndActiveTrueOrderByAssignedAtDesc(String code);
        List<CourseAssignment> findByActiveTrueOrderByAssignedAtDesc();
    }
    interface TopicProgresses extends JpaRepository<TopicProgress, Long> {
        List<TopicProgress> findByAssignment(CourseAssignment a);
    }
}
