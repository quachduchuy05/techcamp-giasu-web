package techcamp.giasu;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;
import techcamp.giasu.model.*;
import techcamp.giasu.model.Types.*;
import techcamp.giasu.repo.Repos.*;
import techcamp.giasu.service.*;

@SpringBootTest(properties = {"spring.datasource.url=jdbc:h2:mem:interface-functions;DB_CLOSE_DELAY=-1",
        "app.upload-dir=target/interface-uploads", "app.push.key-file=target/interface-vapid.txt",
        "app.push.allowed-hosts=localhost", "logging.level.root=ERROR", "logging.level.org=ERROR"})
@AutoConfigureMockMvc @Transactional
class InterfaceFunctionsTests {
    @Autowired MockMvc mvc;
    @Autowired Accounts accounts;
    @Autowired Parents parents;
    @Autowired Learners learners;
    @Autowired Tutors tutors;
    @Autowired Requests requests;
    @Autowired Lessons lessons;
    @Autowired Tickets tickets;
    @Autowired Messages messages;
    @Autowired Settings settings;
    @Autowired MeetingSlots meetings;
    @Autowired LearnerService learnerService;
    @Autowired Matching matching;
    @Autowired AccountErasure erasure;
    @Autowired LegalDocuments documents;
    @Autowired Reviews reviews;
    @Autowired Certificates certificates;
    @Autowired VerificationChecks verificationChecks;

    final RequestPostProcessor parent = user("0900000001").roles("PARENT");
    final RequestPostProcessor admin = user("admin").authorities(new SimpleGrantedAuthority("ROLE_ADMIN"), new SimpleGrantedAuthority("ADM_SUPER"));
    Account parentAccount() { return accounts.findByUsername("0900000001").orElseThrow(); }
    TutorProfile tutor() { return tutors.findByAccount(accounts.findByUsername("0900000002").orElseThrow()).orElseThrow(); }

    @Test void managesMultipleLearnersAndKeepsTheSelectedLearnerAndDuration() throws Exception {
        mvc.perform(get("/ph/ho-so").with(parent)).andExpect(status().isOk());
        mvc.perform(post("/ph/nguoi-hoc").with(parent).with(csrf()).param("name", "Con thứ hai").param("birthDate", "2016-05-12")
                .param("grade", "Lớp 4").param("school", "Vinschool").param("goal", "Phân số").param("consent", "true"))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeCount(1));
        var child = learners.findByParentOrderById(parentAccount()).getLast();
        assertEquals(LocalDate.of(2016, 5, 12), child.getBirthDate());
        mvc.perform(get("/ph/ho-so").with(parent)).andExpect(content().string(org.hamcrest.Matchers.containsString("Con thứ hai")));
        mvc.perform(post("/ph/yeu-cau").with(parent).with(csrf()).param("type", "INSTANT").param("subject", "Toán")
                .param("grade", "Lớp 4").param("area", "Cầu Giấy").param("address", "Điểm học")
                .param("learnerId", child.getId().toString()).param("dur", "30").param("startAt", LocalDateTime.now().plusDays(20).toString()))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeCount(0));
        var request = requests.findByParentOrderByCreatedAtDesc(parentAccount()).getFirst();
        assertEquals(child.getId(), request.getLearner().getId()); assertEquals(30, request.getDuration());
        matching.match(request, tutor());
        var lesson = lessons.findByTutorOrderByStartAtDesc(tutor()).getFirst();
        assertEquals("Con thứ hai", lesson.getStudentName()); assertEquals(30, lesson.getMinutes());
        assertEquals(child.getId(), lesson.getLearner().getId());
        mvc.perform(get("/admin/nguoi-dung").param("students", "true").with(admin)).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Con thứ hai")));
    }

    @Test void learnerOwnershipAndConsentAreEnforced() throws Exception {
        Account other = new Account(); other.setUsername("other-parent"); other.setFullName("Phụ huynh khác"); other.setRole(Role.PARENT); accounts.save(other);
        Learner child = new Learner(); child.setParent(other); child.setName("Không được sửa"); learners.save(child);
        mvc.perform(post("/ph/nguoi-hoc").with(parent).with(csrf()).param("id", child.getId().toString())
                .param("name", "Bị sửa").param("grade", "Lớp 5").param("consent", "true")).andExpect(status().isNotFound());
        assertEquals("Không được sửa", child.getName());
        mvc.perform(post("/ph/nguoi-hoc").with(parent).with(csrf()).param("name", "Thiếu đồng ý").param("grade", "Lớp 5"))
                .andExpect(flash().attributeExists("error"));
        mvc.perform(post("/ph/nguoi-hoc").with(parent).with(csrf()).param("name", "Ngày sinh sai").param("grade", "Lớp 5")
                .param("birthDate", LocalDate.now().plusDays(1).toString()).param("consent", "true")).andExpect(flash().attributeExists("error"));
    }

    @Test void radarAndDirectoryApplyRealFiltersAndDistance() throws Exception {
        var t = tutor(); t.setLat(21.0); t.setLng(105.8); t.setAvailable(true); t.setPrograms("Vinschool"); t.setGrades("Lớp 4"); t.setFee(180000);
        tutors.saveAndFlush(t);
        mvc.perform(get("/ph/quet/gia-su").with(parent).param("lat", "21.0").param("lng", "105.8").param("r", "2000")
                .param("program", "Vinschool").param("grade", "Lớp 4").param("maxFee", "200000"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(t.getId())).andExpect(jsonPath("$[0].distance").value(0.0));
        mvc.perform(get("/ph/quet/gia-su").with(parent).param("q", "Vinschool").param("maxFee", "100000"))
                .andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/gia-su").param("program", "Vinschool").param("lat", "10.0").param("lng", "106.0").param("radius", "2000"))
                .andExpect(status().isOk()).andExpect(model().attribute("tutors", org.hamcrest.Matchers.empty()));
        mvc.perform(get("/ph/quet").with(parent)).andExpect(content().string(org.hamcrest.Matchers.containsString("Radar quanh nhà bạn")));
    }

    @Test void publicAssetsAndRoleRoutingWork() throws Exception {
        for (String path : new String[]{"/css/app.css", "/css/portal.css", "/css/admin.css", "/css/logo.png", "/css/mascot-base.png", "/js/radar.js"})
            assertTrue(mvc.perform(get(path)).andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray().length > 100, path);
        mvc.perform(get("/quet")).andExpect(redirectedUrl("/login"));
        mvc.perform(get("/quet").with(parent)).andExpect(redirectedUrl("/ph/quet"));
        mvc.perform(get("/quet").with(user("0900000002").roles("TUTOR"))).andExpect(redirectedUrl("/gs/tim-lop"));
    }

    @Test void legalVersionsWaitForTheirEffectiveDateAndKeepHistory() throws Exception {
        var s = settings.findByCode("LEGAL_TERMS").orElseThrow(); String before = s.getContent();
        mvc.perform(post("/admin/cau-hinh/" + s.getId()).with(admin).with(csrf()).param("content", "Phiên bản tương lai")
                .param("versionLabel", "2.2").param("effectiveDate", LocalDate.now().plusDays(10).toString()))
                .andExpect(flash().attributeExists("ok"));
        assertEquals(before, documents.effective(s).content()); assertEquals(2, documents.history(s).size());
        mvc.perform(post("/admin/cau-hinh/" + s.getId()).with(admin).with(csrf()).param("content", "Đang có hiệu lực")
                .param("versionLabel", "2.3").param("effectiveDate", LocalDate.now().toString())).andExpect(flash().attributeExists("ok"));
        mvc.perform(get("/phap-ly/dieu-khoan")).andExpect(content().string(org.hamcrest.Matchers.containsString("v2.3")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Đang có hiệu lực")));
    }

    @Test void disputesShowOnlyTheRequestedDateRangeAndCsvHasFourColumns() throws Exception {
        Ticket t = new Ticket(); t.setAuthor(parentAccount()); t.setTarget(tutor().getAccount()); t.setType(TicketType.DISPUTE);
        t.setSubject("Đi muộn"); tickets.save(t);
        for (int days : new int[]{0, 90}) {
            Message m = new Message(); m.setSender(t.getAuthor()); m.setReceiver(t.getTarget());
            m.setBody(days == 0 ? "Tin liên quan" : "Tin cũ riêng tư"); m.setSentAt(LocalDateTime.now().minusDays(days)); messages.save(m);
        }
        String html = mvc.perform(get("/admin/tranh-chap").with(admin).param("ticket", t.getId().toString()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(html.contains("Tin liên quan")); assertFalse(html.contains("Tin cũ riêng tư"));
        String csv = mvc.perform(get("/admin/nhat-ky/xuat").with(admin)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(csv.contains("\",\"Xem tin nhắn theo phiếu")); assertTrue(csv.contains("\",\"FR-AD-21\""));
    }

    @Test void duplicateAbsenceDoesNotCountTwice() throws Exception {
        var t = tutor(); t.setNoShowCount(0);
        MeetingSlot s = new MeetingSlot(); s.setTutor(t); s.setStartAt(LocalDateTime.now().minusHours(1)); s.setStatus(SlotStatus.CONFIRMED); meetings.save(s);
        mvc.perform(post("/admin/lich-moi-gap/" + s.getId() + "/vang").with(admin).with(csrf())).andExpect(flash().attributeExists("ok"));
        mvc.perform(post("/admin/lich-moi-gap/" + s.getId() + "/vang").with(admin).with(csrf())).andExpect(flash().attributeExists("error"));
        assertEquals(1, t.getNoShows());
    }

    @Test void erasureRemovesMessagesLearnerDetailsAndLocations() {
        Account a = new Account(); a.setUsername("erase-test"); a.setFullName("Tên riêng"); a.setRole(Role.PARENT); accounts.save(a);
        ParentProfile p = new ParentProfile(); p.setAccount(a); p.setAddress("Địa chỉ riêng"); p.setLat(21.0); p.setLng(105.8); parents.save(p);
        Learner l = learnerService.save(a, null, "Con riêng", LocalDate.of(2016, 1, 1), "Lớp 4", "Trường", "Mục tiêu", true);
        Message m = new Message(); m.setSender(a); m.setReceiver(tutor().getAccount()); m.setBody("Nội dung riêng"); messages.save(m);
        erasure.erase(a);
        assertTrue(messages.involving(a).isEmpty()); assertNull(p.getLat()); assertEquals("", p.getAddress());
        assertNull(l.getBirthDate()); assertTrue(l.isArchived()); assertEquals("Người học đã xóa", l.getName()); assertTrue(a.isLocked());
    }

    @Test void adminSearchFiltersAndReviewModerationWork() throws Exception {
        Account a = parentAccount();
        learnerService.list(a);
        Learner child = learnerService.save(a, null, "Người học tìm kiếm", null, "Lớp 4", "Trường riêng", "", true);
        mvc.perform(get("/admin/nguoi-dung").with(admin).param("students", "true").param("q", "Người học tìm kiếm"))
                .andExpect(model().attribute("learnerRows", org.hamcrest.Matchers.hasSize(1)));
        mvc.perform(get("/admin/nguoi-dung").with(admin).param("students", "true").param("q", child.getName()).param("locked", "true"))
                .andExpect(model().attribute("learnerRows", org.hamcrest.Matchers.empty()));
        mvc.perform(get("/admin/nguoi-dung").with(admin).param("students", "true").param("q", child.getName()).param("area", "Không tồn tại"))
                .andExpect(model().attribute("learnerRows", org.hamcrest.Matchers.empty()));
        mvc.perform(get("/admin/buoi-hoc").with(admin).param("q", "Không có buổi học này"))
                .andExpect(status().isOk()).andExpect(model().attribute("lessons", org.hamcrest.Matchers.empty()));
        mvc.perform(get("/admin/yeu-cau").with(admin).param("q", "Không có yêu cầu này"))
                .andExpect(status().isOk()).andExpect(model().attribute("requests", org.hamcrest.Matchers.empty()));
        Review review = new Review(); review.setParent(a); review.setTutor(tutor()); review.setStars(5); review.setComment("Đánh giá phù hợp"); review.setReportReason("Bị báo cáo nhầm"); reviews.save(review);
        mvc.perform(post("/admin/danh-gia/" + review.getId()).with(admin).with(csrf()).param("hidden", "false"))
                .andExpect(status().is3xxRedirection());
        assertNull(review.getReportReason()); assertFalse(review.isHidden()); assertEquals("Đánh giá phù hợp", review.getComment());
        mvc.perform(get("/admin/bao-cao").with(admin)).andExpect(content().string(org.hamcrest.Matchers.containsString("Tuyển dụng")));
    }

    @Test void recurringLessonsKeepTheCorrectLearnerAndRejectUnlinkedLearners() throws Exception {
        Account a = parentAccount(); learnerService.list(a);
        Learner child = learnerService.save(a, null, "Con thứ hai đặt lịch", null, "Lớp 4", "", "", true);
        Lesson previous = new Lesson(); previous.setTutor(tutor()); previous.setParent(a); previous.setLearner(child);
        previous.setStudentName(child.getName()); previous.setSubject("Toán"); previous.setType(LessonType.ROUTE);
        previous.setStatus(LessonStatus.DONE); previous.setStartAt(LocalDateTime.now().minusDays(5)); previous.setFee(123000); lessons.save(previous);
        var who = user("0900000002").roles("TUTOR");
        mvc.perform(post("/gs/buoi-hoc").with(who).with(csrf()).param("who", "l:" + child.getId()).param("subject", "Toán")
                .param("startAt", LocalDateTime.now().plusDays(30).toString()).param("minutes", "60").param("weeks", "2"))
                .andExpect(flash().attributeExists("ok"));
        var upcoming = lessons.findByTutorOrderByStartAtDesc(tutor()).stream()
                .filter(l -> l.getLearner() != null && l.getLearner().getId().equals(child.getId()) && l.getStatus() == LessonStatus.UPCOMING).toList();
        assertEquals(2, upcoming.size());
        upcoming.forEach(l -> { assertEquals(child.getName(), l.getStudentName()); assertEquals(123000, l.getFee()); });
        Learner unlinked = learnerService.save(a, null, "Chưa từng học", null, "Lớp 4", "", "", true);
        mvc.perform(post("/gs/buoi-hoc").with(who).with(csrf()).param("who", "l:" + unlinked.getId()).param("subject", "Toán")
                .param("startAt", LocalDateTime.now().plusDays(40).toString()).param("minutes", "60"))
                .andExpect(status().isNotFound());
    }

    @Test void lessonGpsShowsMeasuredDistanceAndMissingCoordinatesWithoutFakePoints() throws Exception {
        Lesson l = new Lesson(); l.setTutor(tutor()); l.setParent(parentAccount()); l.setSubject("GPS thực tế");
        l.setType(LessonType.ROUTE); l.setStartAt(LocalDateTime.now()); l.setLat(21.0); l.setLng(105.8);
        l.setCheckInAt(LocalDateTime.now()); l.setCheckInLat(21.0001); l.setCheckInLng(105.8);
        l.setCheckOutAt(LocalDateTime.now()); l.setCheckOutLat(21.003); l.setCheckOutLng(105.8); lessons.save(l);
        var view = new Fmt().gps(l, 100);
        assertTrue(view.located()); assertTrue(view.points().getFirst().valid()); assertFalse(view.points().getLast().valid());
        assertEquals(11, view.points().getFirst().meters()); assertEquals(334, view.points().getLast().meters());
        mvc.perform(get("/admin/buoi-hoc/" + l.getId()).with(admin)).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Cách điểm học 334 m · Ngoài bán kính")));
        l.setCheckOutLat(null); l.setCheckOutLng(null);
        assertNull(new Fmt().gps(l, 100).points().getLast().meters());
    }

    @Test void reviewerDashboardOffersOnlyPermittedActions() throws Exception {
        Account reviewer = new Account(); reviewer.setUsername("reviewer-ui"); reviewer.setFullName("Người duyệt");
        reviewer.setRole(Role.ADMIN); reviewer.setAdminRole(AdminRole.REVIEWER); accounts.save(reviewer);
        var who = user("reviewer-ui").authorities(new SimpleGrantedAuthority("ROLE_ADMIN"), new SimpleGrantedAuthority("ADM_REVIEWER"));
        String html = mvc.perform(get("/admin").with(who)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(html.contains("href=\"/admin/duyet\"")); assertFalse(html.contains("href=\"/admin/phieu\""));
        assertFalse(html.contains("href=\"/admin/nguoi-dung\""));
        mvc.perform(get("/quet").with(who)).andExpect(redirectedUrl("/admin/duyet"));
    }

    private org.springframework.mock.web.MockMultipartFile documentImage(String field) {
        return new org.springframework.mock.web.MockMultipartFile(field, "document.png", "image/png", new byte[]{(byte) 0x89, 'P', 'N', 'G', 13, 10});
    }

    @Test void submittedProfileShowsDocumentsAndOnlyTheRejectedSideNeedsReplacing() throws Exception {
        var t = tutor(); t.setProfileStatus(Approval.NONE); t.setIdentityStatus(Approval.NONE); t.setStage(null); t.setSubmittedAt(null);
        var who = user("0900000002").roles("TUTOR");
        mvc.perform(multipart("/gs/ho-so/cccd").file(documentImage("front")).file(documentImage("back")).file(documentImage("portrait")).with(who).with(csrf()))
                .andExpect(redirectedUrl("/gs/ho-so/xac-minh"));
        mvc.perform(post("/gs/ho-so/cccd/thong-tin").with(who).with(csrf()).param("idNumber", "001095000002").param("fullName", "Trần Minh Đức")
                .param("birthDate", "1995-05-10")).andExpect(redirectedUrl("/gs/ho-so/xac-minh")).andExpect(flash().attributeCount(1));
        mvc.perform(post("/gs/ho-so/gui-duyet").with(who).with(csrf()).param("commit", "true"))
                .andExpect(redirectedUrl("/gs/ho-so/xac-minh"));
        mvc.perform(get("/gs/ho-so").with(who)).andExpect(status().isOk()).andExpect(view().name("gs/sub"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Xác minh và bằng cấp")));
        mvc.perform(get("/gs/ho-so").param("edit", "true").with(who)).andExpect(view().name("gs/profile"));
        mvc.perform(post("/admin/duyet/gia-su/" + t.getId() + "/bo-sung").with(admin).with(csrf())
                .param("items", "CCCD mặt sau").param("note_CCCD mặt sau", "Ảnh bị lóa, cần chụp lại"))
                .andExpect(flash().attributeExists("ok"));
        Certificate c = new Certificate(); c.setTutor(t); c.setTitle("Chứng chỉ đang chờ"); certificates.save(c);
        mvc.perform(get("/gs/ho-so").with(who)).andExpect(model().attribute("stage", ReviewStage.SUPPLEMENT))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Ảnh bị lóa, cần chụp lại")));
        String oldFront = t.getIdFront(), oldBack = t.getIdBack(), oldPortrait = t.getPortrait();
        mvc.perform(multipart("/gs/ho-so/cccd").file(documentImage("back")).with(who).with(csrf()))
                .andExpect(redirectedUrl("/gs/ho-so/xac-minh")).andExpect(flash().attributeExists("ok"));
        assertEquals(oldFront, t.getIdFront()); assertEquals(oldPortrait, t.getPortrait()); assertNotEquals(oldBack, t.getIdBack());
        assertNotNull(t.getIdBackUploadedAt()); assertNull(t.getSupplement()); assertEquals(Approval.PENDING, t.getIdentityStatus());
        mvc.perform(multipart("/gs/ho-so/cccd").file(documentImage("back")).with(who).with(csrf())).andExpect(flash().attributeExists("error"));
    }

    @Test void certificateReplacementNeedsFreshApprovalAndCannotReplaceAnotherTutorsDocument() throws Exception {
        var t = tutor(); var who = user("0900000002").roles("TUTOR");
        Certificate c = new Certificate(); c.setTutor(t); c.setTitle("Bằng sư phạm"); c.setFile("old-file.png"); c.setStatus(Approval.APPROVED); certificates.save(c);
        mvc.perform(multipart("/gs/ho-so/bang-cap/" + c.getId() + "/thay").file(documentImage("file"))
                .with(user("0900000003").roles("TUTOR")).with(csrf())).andExpect(status().isNotFound());
        assertEquals(Approval.APPROVED, c.getStatus());
        mvc.perform(multipart("/gs/ho-so/bang-cap/" + c.getId() + "/thay").file(documentImage("file")).with(who).with(csrf()))
                .andExpect(redirectedUrl("/gs/ho-so/xac-minh"));
        assertEquals(Approval.PENDING, c.getStatus()); assertNotEquals("old-file.png", c.getFile()); assertNotNull(c.getUploadedAt());
        t.setIdentityStatus(Approval.APPROVED); t.setContractSignedAt(null);
        mvc.perform(get("/gs/ho-so/xac-minh").with(who)).andExpect(status().isOk()).andExpect(model().attribute("badgeGranted", false));
        t.setContractSignedAt(LocalDate.now());
        mvc.perform(get("/gs/ho-so/xac-minh").with(who)).andExpect(model().attribute("badgeGranted", true));
    }

    @Test void redesignedParentPagesRenderAndSupportFormNeedsOnlyTopicAndDescription() throws Exception {
        for (String url : new String[]{"/gia-su", "/ph/goi-y", "/ph/yeu-cau?tab=INSTANT", "/ph/yeu-cau/moi?type=INSTANT", "/ph/yeu-cau/moi",
                "/buoi-hoc", "/tin-nhan", "/thong-bao", "/ho-tro", "/ho-tro/vi-pham", "/phap-ly/bao-mat", "/ph/ho-so?edit=true"}) {
            mvc.perform(get(url).with(parent)).andExpect(status().isOk());
        }
        mvc.perform(post("/ho-tro").with(parent).with(csrf()).param("topic", "Sự cố lớp học").param("content", "Gia sư không check-in đúng giờ."))
                .andExpect(redirectedUrl("/ho-tro")).andExpect(flash().attributeExists("ok"));
    }

    @Test void degreeApprovalNeedsASourceAndEvidenceStaysWithReviewers() throws Exception {
        var t = tutor(); t.setProfileStatus(Approval.PENDING); t.setStage(ReviewStage.SUBMITTED); t.setSubmittedAt(java.time.LocalDateTime.now());
        Certificate c = new Certificate(); c.setTutor(t); c.setTitle("Cử nhân Sư phạm Toán"); certificates.save(c);
        mvc.perform(get("/admin/duyet/gia-su/" + t.getId()).with(admin)).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Đã đối soát ở đâu?")));
        mvc.perform(post("/admin/duyet/bang-cap/" + c.getId()).with(admin).with(csrf()).param("approve", "true"))
                .andExpect(flash().attributeExists("error"));
        mvc.perform(multipart("/admin/duyet/bang-cap/" + c.getId()).file(documentImage("evidence")).with(admin).with(csrf())
                .param("approve", "true").param("source", "Cổng tra cứu văn bằng chính thức")).andExpect(status().is3xxRedirection());
        var check = verificationChecks.findByTutorOrderByCheckedAtDesc(t).getFirst();
        assertEquals(CheckResult.PASSED, check.getResult());
        assertNotNull(check.getEvidence());
        mvc.perform(get("/tep/" + check.getEvidence()).with(admin)).andExpect(status().isOk());
        mvc.perform(get("/tep/" + check.getEvidence()).with(parent)).andExpect(status().isNotFound());
    }

    @Test void authPagesRenderBothMascotLayers() throws Exception {
        for (String route : new String[]{"/login", "/dang-ky", "/quen-mat-khau"}) {
            mvc.perform(get(route)).andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("linko-figure auth-linko")))
                    .andExpect(content().string(org.hamcrest.Matchers.matchesPattern("(?s).*/css/mascot-arm(-[0-9a-f]+)?\\.png.*")));
        }
    }
}
