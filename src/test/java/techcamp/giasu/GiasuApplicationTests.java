package techcamp.giasu;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import techcamp.giasu.model.Types.*;
import techcamp.giasu.repo.Repos.*;

@SpringBootTest(properties = {"spring.datasource.url=jdbc:h2:mem:test;DB_CLOSE_DELAY=-1", "app.upload-dir=target/test-uploads",
		"app.public-url=https://vidu.test/",
		"app.push.allowed-hosts=localhost", "app.push.key-file=target/test-data/vapid.txt"})
@AutoConfigureMockMvc
class GiasuApplicationTests {
	@Autowired MockMvc mvc;
	@Autowired Accounts accounts;
	@Autowired Tutors tutors;
	@Autowired Requests requests;
	@Autowired Invitations invitations;
	@Autowired Lessons lessons;
	@Autowired Tickets tickets;
	@Autowired VerificationChecks verificationChecks;
	@Autowired techcamp.giasu.service.Verification verification;
	@Autowired Certificates certificates;
	@Autowired Receipts receipts;
	@Autowired PushDevices pushDevices;
	@Autowired Catalog catalog;
	@Autowired Notifications notifications;
	@Autowired Questions questions;
	@Autowired TestResults results;
	@Autowired Settings settings;
	@Autowired MeetingSlots meetingSlots;
	@Autowired ProfileChanges profileChanges;
	@Autowired ErasureRequests erasures;
	@Autowired CourseAssignments courseAssignments;
	@Autowired Reviews reviews;
	@Autowired techcamp.giasu.service.IdentityChecks identityChecks;

	final RequestPostProcessor parent = user("0900000001").roles("PARENT");
	final RequestPostProcessor tutor = user("0900000002").roles("TUTOR");
	final RequestPostProcessor other = user("0900000003").roles("TUTOR");
	final RequestPostProcessor admin = user("admin").authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_ADMIN"),
			new org.springframework.security.core.authority.SimpleGrantedAuthority("ADM_SUPER"));

	private MvcResult call(AbstractMockHttpServletRequestBuilder<?> req, RequestPostProcessor who) throws Exception {
		if (who != null) req.with(who);
		return mvc.perform(req.with(csrf())).andReturn();
	}

	private void page(String url, RequestPostProcessor who) throws Exception {
		var req = get(url);
		if (who != null) req.with(who);
		var res = mvc.perform(req).andReturn().getResponse();
		assertEquals(200, res.getStatus(), url + " -> " + res.getRedirectedUrl());
	}

	/** Gửi form và yêu cầu thành công (chuyển hướng, không có thông báo lỗi). */
	private String ok(AbstractMockHttpServletRequestBuilder<?> req, RequestPostProcessor who) throws Exception {
		var res = call(req, who);
		assertEquals(302, res.getResponse().getStatus(), res.getRequest().getRequestURI());
		assertEquals(null, res.getFlashMap().get("error"), res.getRequest().getRequestURI());
		return res.getResponse().getRedirectedUrl();
	}

		private String html(String url, RequestPostProcessor who) throws Exception {
		var req = get(url);
		if (who != null) req.with(who);
		return mvc.perform(req).andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
	}

	private static String at(LocalDateTime t) { return t.format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm")); }

	/** Mỗi ảnh có nội dung riêng, nếu không sẽ bị coi là ảnh trùng giữa các gia sư. */
	private static MockMultipartFile png(String name) {
		byte[] head = {(byte) 0x89, 'P', 'N', 'G', 13, 10};
		byte[] tail = java.util.UUID.randomUUID().toString().getBytes();
		byte[] all = java.util.Arrays.copyOf(head, head.length + tail.length);
		System.arraycopy(tail, 0, all, head.length, tail.length);
		return new MockMultipartFile(name, name + ".png", "image/png", all);
	}

	/** Khai thông tin CCCD hợp lệ (sinh 10/05/1995, nam). */
	private void idInfo(String fullName, String suffix, RequestPostProcessor who) throws Exception {
		ok(post("/gs/ho-so/cccd/thong-tin").param("idNumber", "001095" + suffix).param("fullName", fullName).param("birthDate", "1995-05-10"), who);
	}

private RequestPostProcessor newTutor(String phone, String name) throws Exception {
		ok(post("/dang-ky").param("fullName", name).param("username", phone).param("password", "12345678").param("role", "TUTOR").param("agree", "true"), null);
		var who = user(phone).roles("TUTOR");
		ok(multipart("/gs/ho-so").file(png("avatar")).param("fullName", name).param("area", "Cầu Giấy").param("bio", "x").param("lat", "").param("lng", "")
				.param("subjects", "Toán").param("grades", "THCS").param("fee", "150000").param("experienceYears", "2").param("slots", "T2 Tối"), who);
		return who;
	}

	@Test
	void identityAndDegreeAreCheckedBeforeApproval() throws Exception {
		var a = newTutor("0955555555", "Gia Sư Năm");
		var b = newTutor("0966666666", "Gia Sư Sáu");
		var ta = tutors.findByAccount(accounts.findByUsername("0955555555").orElseThrow()).orElseThrow();
		var tb = tutors.findByAccount(accounts.findByUsername("0966666666").orElseThrow()).orElseThrow();
		// số CCCD sai định dạng hoặc lệch năm sinh thì không nhận
		for (String bad : new String[]{"12345", "001090123456"})
			assertEquals(true, call(post("/gs/ho-so/cccd/thong-tin").param("idNumber", bad).param("fullName", "Gia Sư Năm").param("birthDate", "1995-05-10"), a).getFlashMap().get("error") != null);
		assertEquals(null, tutors.findById(ta.getId()).orElseThrow().getIdNumberHash());
		idInfo("Gia Sư Năm", "555555", a);
		var saved = tutors.findById(ta.getId()).orElseThrow();
		assertEquals("5555", saved.getIdLast4());
		assertEquals(false, saved.getIdNumberHash().contains("555555"));
		// cùng số CCCD và cùng một ảnh ở hồ sơ khác thì bị đánh dấu trùng, không thể duyệt
		var shared = png("front");
		ok(multipart("/gs/ho-so/cccd").file(new MockMultipartFile("front", "a.png", "image/png", shared.getBytes())), a);
		ok(multipart("/gs/ho-so/cccd").file(new MockMultipartFile("front", "b.png", "image/png", shared.getBytes())), b);
		idInfo("Gia Sư Sáu", "555555", b);
		assertEquals(true, identityChecks.duplicateNumber(tutors.findById(tb.getId()).orElseThrow()));
		assertEquals(true, identityChecks.duplicateImages(tutors.findById(tb.getId()).orElseThrow()));
		assertEquals(false, identityChecks.identityBlockers(tutors.findById(tb.getId()).orElseThrow()).isEmpty());
		String report = html("/admin/duyet/gia-su/" + tb.getId(), admin);
		assertEquals(true, report.contains("Đã gắn với hồ sơ gia sư khác") && report.contains("Có ảnh trùng"));
		// ảnh cầm CCCD kèm mã ngẫu nhiên
		assertEquals(true, html("/gs/ho-so/xac-minh", a).contains(tutors.findById(ta.getId()).orElseThrow().getIdChallenge()));
		ok(multipart("/gs/ho-so/cccd").file(png("selfie")), a);
		assertEquals(true, tutors.findById(ta.getId()).orElseThrow().getIdSelfie() != null);
		// bằng cấp: bắt buộc khai thông tin, năm tốt nghiệp không ở tương lai
		assertEquals(true, call(multipart("/gs/ho-so/bang-cap").file(png("file")).param("title", "Cử nhân Toán"), a).getFlashMap().get("error") != null);
		assertEquals(true, call(multipart("/gs/ho-so/bang-cap").file(png("file")).param("title", "Cử nhân Toán").param("issuer", "ĐH A").param("serialNo", "1")
				.param("holderName", "Gia Sư Năm").param("gradYear", "2999"), a).getFlashMap().get("error") != null);
		ok(multipart("/gs/ho-so/bang-cap").file(png("file")).param("title", "Cử nhân Toán").param("issuer", "Đại học Khoa học Tự nhiên").param("serialNo", "B987654")
				.param("holderName", "Người Khác Hẳn").param("gradYear", "2018"), a);
		ok(multipart("/gs/ho-so/bang-cap").file(png("file")).param("title", "Cử nhân Sư phạm").param("issuer", "Đại học Sư phạm").param("serialNo", "C111")
				.param("holderName", "Gia Sư Năm").param("gradYear", "2018"), a);
		var certs = certificates.findByTutor(tutors.findById(ta.getId()).orElseThrow());
		var wrong = certs.stream().filter(c -> c.getTitle().equals("Cử nhân Toán")).findFirst().orElseThrow();
		var right = certs.stream().filter(c -> c.getTitle().equals("Cử nhân Sư phạm")).findFirst().orElseThrow();
		// tên trên bằng khác họ tên thì không duyệt được dù có nguồn đối soát
		assertEquals(true, call(post("/admin/duyet/bang-cap/" + wrong.getId()).param("approve", "true").param("source", "Cơ sở đào tạo cấp bằng"), admin).getFlashMap().get("error") != null);
		// hỏi trường xác nhận
		String pageUrl = "/admin/duyet/gia-su/" + ta.getId();
		assertEquals(true, call(post("/admin/duyet/bang-cap/" + right.getId() + "/gui-truong").param("email", "khong-hop-le"), admin).getFlashMap().get("error") != null);
		ok(post("/admin/duyet/bang-cap/" + right.getId() + "/gui-truong").param("email", "daotao@truong.edu.vn"), admin);
		assertEquals(SchoolConfirm.REQUESTED, certificates.findById(right.getId()).orElseThrow().getSchoolStatus());
		assertEquals(true, html(pageUrl, admin).contains("mailto:daotao@truong.edu.vn"));
		assertEquals(true, call(post("/admin/duyet/bang-cap/" + right.getId() + "/truong-tra-loi").param("confirmed", "false"), admin).getFlashMap().get("error") != null);
		ok(post("/admin/duyet/bang-cap/" + right.getId() + "/truong-tra-loi").param("confirmed", "true").param("note", "Đúng"), admin);
		var confirmed = certificates.findById(right.getId()).orElseThrow();
		assertEquals(true, confirmed.getSchoolStatus() == SchoolConfirm.CONFIRMED && confirmed.getStatus() == Approval.APPROVED);
		assertEquals(true, verification.layers(tutors.findById(ta.getId()).orElseThrow()).stream().anyMatch(l -> l.type() == VerifyLayer.DEGREE && l.detail().contains("trường đã xác nhận")));
		// trường không xác nhận thì bằng bị từ chối
		ok(post("/admin/duyet/bang-cap/" + wrong.getId() + "/gui-truong").param("email", "daotao@truong.edu.vn"), admin);
		ok(post("/admin/duyet/bang-cap/" + wrong.getId() + "/truong-tra-loi").param("confirmed", "false").param("note", "Không có số hiệu này"), admin);
		assertEquals(Approval.REJECTED, certificates.findById(wrong.getId()).orElseThrow().getStatus());
	}


	@Test
	void fullFlow() throws Exception {
		var t = tutors.findByAccount(accounts.findByUsername("0900000002").orElseThrow()).orElseThrow();
		var request = requests.findAll().getFirst();
		Long parentId = accounts.findByUsername("0900000001").orElseThrow().getId();
		Long tutorAccountId = t.getAccount().getId();

		for (String url : new String[]{"/", "/login", "/dang-ky", "/gia-su", "/gia-su?subject=Toán&verified=true",
				"/gia-su/" + t.getId(), "/gia-su/" + t.getId() + "/danh-thiep", "/qr/ho-so/" + t.getId(), "/tro-giup",
				"/phap-ly/dieu-khoan", "/dang-ky?role=TUTOR", "/quen-mat-khau"})
			page(url, null);

				// Trang chủ mới: có đủ các mục mà menu trên cùng trỏ tới
		String landing = html("/", null);
		for (String part : new String[]{"ngay quanh nhà bạn", "id=\"linko\"", "id=\"quy-trinh\"", "id=\"cam-ket\"", "id=\"hoi-dap\"", "Đang quét bán kính 2 km"})
			assertEquals(true, landing.contains(part), part);
		assertEquals(false, landing.contains("th:text"));
		// Menu "Tìm gia sư": chưa đăng nhập thì sang trang đăng nhập (không báo 403)
		assertEquals("/login", mvc.perform(get("/quet")).andReturn().getResponse().getRedirectedUrl());

		// Link chia sẻ dùng địa chỉ công khai đã cấu hình, không lấy theo localhost
		assertEquals("https://vidu.test/gia-su/" + t.getId(),
				mvc.perform(get("/gia-su/" + t.getId())).andReturn().getModelAndView().getModel().get("url"));

		// Trang pháp lý phải hiện đúng nội dung, không phải mã của trang
		for (var legal : java.util.Map.of("dieu-khoan", "Người dùng cung cấp thông tin chính xác", "bao-mat", "dữ liệu",
				"thong-tin", "đơn vị vận hành").entrySet()) {
			String html = mvc.perform(get("/phap-ly/" + legal.getKey())).andReturn().getResponse()
					.getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
			assertEquals(true, html.contains(legal.getValue()) && !html.contains("th:text"), legal.getKey());
		}

		// Đăng ký
		ok(post("/dang-ky").param("fullName", "Người Mới").param("username", "0911 111 111").param("password", "12345678")
				.param("role", "TUTOR").param("agree", "true"), null);

		// Gia sư đề nghị, phụ huynh chọn
		page("/gs/tim-lop", tutor);
		page("/gs", tutor);
		page("/gs/lop/" + request.getId(), tutor);
		ok(post("/gs/yeu-cau/" + request.getId() + "/de-nghi").param("commit", "true"), tutor);
		page("/ph/yeu-cau/" + request.getId(), parent);
		var invite = invitations.findAll().getFirst();
		ok(post("/ph/yeu-cau/" + request.getId() + "/tra-loi").param("inviteId", invite.getId().toString()).param("accept", "true"), parent);
		var lesson = lessons.findAll().getFirst();
		String base = "/buoi-hoc/" + lesson.getId();

		// Người không liên quan không xem được
		assertEquals(404, call(get(base), other).getResponse().getStatus());
		assertEquals(403, call(get("/admin"), parent).getResponse().getStatus());
		assertEquals(403, call(get("/gs"), parent).getResponse().getStatus());

		// Đổi lịch, điểm danh, báo cáo, xác nhận
		ok(post(base + "/doi-lich").param("time", at(LocalDateTime.now().plusMinutes(10))), parent);
		ok(post(base + "/doi-lich/tra-loi").param("accept", "true"), tutor);
		// ngoài vùng thì bị chặn, buổi học giữ nguyên trạng thái
		var far = call(post(base + "/diem-danh").param("lat", "21.05").param("lng", "105.79"), tutor);
		assertEquals(true, String.valueOf(far.getFlashMap().get("error")).startsWith("Bạn đang cách nơi học"));
		assertEquals(LessonStatus.UPCOMING, lessons.findById(lesson.getId()).orElseThrow().getStatus());
		ok(post(base + "/diem-danh").param("lat", "21.0310").param("lng", "105.7880"), tutor);
		far = call(post(base + "/diem-danh").param("lat", "21.05").param("lng", "105.79"), tutor);
		assertEquals(LessonStatus.ONGOING, lessons.findById(lesson.getId()).orElseThrow().getStatus());
		ok(post(base + "/diem-danh").param("lat", "21.0312").param("lng", "105.7882"), tutor);
		page(base, tutor);
		page(base, tutor);
		// quá 24 giờ vẫn nộp được báo cáo (bị ghi nhận là trễ)
		var overdue = lessons.findById(lesson.getId()).orElseThrow();
		overdue.setCheckOutAt(LocalDateTime.now().minusHours(30));
		lessons.save(overdue);
		assertEquals(true, mvc.perform(get(base).with(tutor)).andReturn().getResponse()
				.getContentAsString(java.nio.charset.StandardCharsets.UTF_8).contains("ghi nhận là nộp trễ"));
		ok(multipart(base + "/bao-cao").file(png("photo")).param("focus", "Tốt").param("content", "Phương trình").param("comprehension", "Tốt")
				.param("homework", "Bài 1").param("nextPlan", "Ôn tập"), tutor);
		ok(post(base + "/xac-nhan-bao-cao"), parent);
		page(base, parent);
		page(base + "/anh", parent);
		page(base + "/anh", tutor);
		assertEquals(404, call(get(base + "/anh"), other).getResponse().getStatus());
		for (String tab : new String[]{"next", "live", "wait", "done", "cancelled"}) page("/gs/lich-day?tab=" + tab + "&type=", tutor);
		ok(post("/ph/danh-gia").param("tutorId", t.getId().toString()).param("stars", "5").param("comment", "Tốt"), parent);

		// Thu nhập & phiếu thu
		page("/gs/thu-nhap", tutor);
		String month = java.time.YearMonth.from(lessons.findById(lesson.getId()).orElseThrow().getStartAt()).toString();
		ok(post("/gs/phieu-thu").param("period", month).param("key", "p:" + parentId + ":Minh An"), tutor);
		assertEquals(200000, receipts.findAll().getFirst().getAmount());

		// Lịch dạy, học sinh tự thêm, học thử, học ngay
		ok(post("/gs/hoc-sinh").param("name", "Bé Na").param("contact", "").param("subject", "Toán").param("fee", "150000"), tutor);
		ok(post("/gs/buoi-hoc").param("who", "p:" + parentId).param("subject", "Toán")
				.param("startAt", at(LocalDateTime.now().plusDays(3))).param("minutes", "90").param("weeks", "2"), tutor);
		ok(post("/ph/hoc-thu").param("tutorId", t.getId().toString()).param("subject", "Toán")
				.param("startAt", at(LocalDateTime.now().plusDays(20))), parent);
		ok(post("/ph/yeu-cau").param("type", "INSTANT").param("subject", "Toán").param("grade", "THCS").param("area", "Cầu Giấy")
				.param("address", "Số 1").param("fee", "200000").param("tutorRank", "").param("lat", "").param("lng", ""), parent);
		page("/gs", tutor);
		var instant = requests.findAll().stream().filter(r -> r.getType() == RequestType.INSTANT).findFirst().orElseThrow();
		// trang quét chọn sẵn 1 km theo thiết kế (quản trị đặt nhỏ hơn thì theo quản trị)
		assertEquals(true, mvc.perform(get("/ph/quet").with(parent)).andReturn().getResponse()
				.getContentAsString().contains("data-radius=\"1000\""));
		page("/ph/quet", parent);
		page("/ph/quet/gia-su?lat=21.03&lng=105.79&r=5000", parent);
		page("/ph/yeu-cau/" + instant.getId() + "/radar", parent);
		assertEquals(200, call(post("/gs/radar").param("lat", "21.03").param("lng", "105.79").param("r", "3000"), tutor).getResponse().getStatus());
		assertEquals(403, call(get("/ph/quet/gia-su"), tutor).getResponse().getStatus());
		// Phụ huynh mới chưa đồng ý dữ liệu trẻ thì chưa gửi được yêu cầu
		ok(post("/dang-ky").param("fullName", "PH Mới").param("username", "0922222222").param("password", "12345678")
				.param("role", "PARENT").param("agree", "true"), null);
		var newParent = user("0922222222").roles("PARENT");
		var profile = post("/ph/ho-so").param("fullName", "PH Mới").param("studentName", "Bé").param("grade", "THCS")
				.param("school", "").param("area", "Cầu Giấy").param("address", "Số 2").param("goal", "");
		assertEquals(true, call(profile, newParent).getFlashMap().get("error") != null);
		var newRequest = post("/ph/yeu-cau").param("type", "ROUTE").param("subject", "Toán").param("grade", "THCS")
				.param("area", "Cầu Giấy").param("address", "Số 2");
		assertEquals(true, call(newRequest, newParent).getFlashMap().get("error") != null);
		page("/ph", newParent);
		page("/ph/ho-so", newParent);

		// CSKH và người duyệt hồ sơ không làm được việc của super admin
		var support = user("cskh").authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_ADMIN"),
				new org.springframework.security.core.authority.SimpleGrantedAuthority("ADM_SUPPORT"));
		var staff = new techcamp.giasu.model.Account();
		staff.setUsername("cskh"); staff.setFullName("CSKH"); staff.setRole(Role.ADMIN); staff.setAdminRole(AdminRole.SUPPORT);
		accounts.save(staff);
		for (var forbidden : java.util.List.of(post("/admin/danh-muc").param("type", "SUBJECT").param("name", "Vẽ"),
				post("/admin/thong-bao").param("group", "ALL").param("body", "x"),
				post("/admin/nguoi-dung/" + parentId + "/khoa").param("locked", "true").param("reason", "x"),
				post("/admin/nguoi-dung/" + tutorAccountId + "/hang").param("tutorRank", "GOOD"),
				get("/admin/nguoi-dung/xuat-csv")))
			assertEquals(403, call(forbidden, support).getResponse().getStatus());
		page("/admin", support);
		page("/admin/danh-muc", support);
		page("/admin/nguoi-dung/" + parentId, support);

		// Gia sư không bị xếp hai buổi trùng giờ: đặt học thử đúng giờ buổi đã có thì bị từ chối
		var taken = lessons.findByTutorOrderByStartAtDesc(t).stream().filter(x -> x.getStatus() == LessonStatus.UPCOMING).findFirst().orElseThrow();
		var clash = post("/ph/hoc-thu").param("tutorId", t.getId().toString()).param("subject", "Toán")
				.param("startAt", at(taken.getStartAt().plusMinutes(30)));
		assertEquals("Gia sư đã có buổi học khác trùng khung giờ này.", call(clash, parent).getFlashMap().get("error"));
		var again = post("/ph/yeu-cau").param("type", "ROUTE").param("subject", "Toán").param("grade", "THCS").param("area", "Cầu Giấy")
				.param("address", "Số 1").param("startAt", at(taken.getStartAt()));
		String created = ok(again, parent);
		Long busyRequest = Long.valueOf(created.substring(created.lastIndexOf('/') + 1));
		ok(post("/gs/yeu-cau/" + busyRequest + "/de-nghi").param("commit", "true"), tutor);
		var offer = invitations.findByRequest(requests.findById(busyRequest).orElseThrow()).getFirst();
		var choose = post("/ph/yeu-cau/" + busyRequest + "/tra-loi").param("inviteId", offer.getId().toString()).param("accept", "true");
		assertEquals("Gia sư đã có buổi học khác trùng khung giờ này.", call(choose, parent).getFlashMap().get("error"));
		assertEquals(RequestStatus.OPEN, requests.findById(busyRequest).orElseThrow().getStatus());

				// Lọc theo học thử và có khoảng cách; hồ sơ lưu được nhãn cư dân, thế mạnh
		ok(multipart("/gs/ho-so").param("fullName", t.getAccount().getFullName()).param("area", t.getArea()).param("bio", "x")
				.param("lat", "21.0300").param("lng", "105.7900").param("subjects", "Toán", "Vật lý").param("grades", "THCS", "THPT")
				.param("fee", "200000").param("experienceYears", "3").param("acceptTrial", "true")
				.param("resident", "true").param("strengths", "Hình học"), tutor);
		String found = html("/gia-su?trial=true&lat=21.031&lng=105.791", null);
		assertEquals(true, found.contains("Cư dân nội khu") && found.contains("Cách khoảng"));
		assertEquals(true, html("/ph/goi-y?subject=Toán", parent).contains("Thế mạnh: Hình học"));
		assertEquals(true, html("/ph/yeu-cau/moi?type=ROUTE", parent).contains("Mất gốc"));

				// Gia sư đề xuất học thử 60 phút, phụ huynh mới là người trả lời
		var trialClass = post("/ph/yeu-cau").param("type", "ROUTE").param("subject", "Toán").param("grade", "THPT").param("area", "Cầu Giấy").param("address", "Số 9");
		String openUrl = ok(trialClass, parent);
		Long openId = Long.valueOf(openUrl.substring(openUrl.lastIndexOf('/') + 1));
		page("/gs/lop/" + openId, tutor);
		String proposed = ok(post("/gs/yeu-cau/" + openId + "/hoc-thu").param("commit", "true").param("startAt", at(LocalDateTime.now().plusDays(40))), tutor);
		var offered = lessons.findById(Long.valueOf(proposed.substring(proposed.lastIndexOf('/') + 1))).orElseThrow();
		assertEquals(60, offered.getMinutes());
		page(proposed, parent);
		page(proposed, tutor);
		assertEquals(404, call(post(proposed + "/xac-nhan").param("accept", "true"), tutor).getResponse().getStatus());
		ok(post(proposed + "/xac-nhan").param("accept", "true"), parent);
		assertEquals("Số 9", lessons.findById(offered.getId()).orElseThrow().getLocation());

		// Báo cáo quá 24 giờ không ai phản đối thì tự xác nhận
		var quiet = lessons.findById(offered.getId()).orElseThrow();
		quiet.setStatus(LessonStatus.DONE); quiet.setCheckOutAt(LocalDateTime.now().minusHours(30)); quiet.setReportedAt(LocalDateTime.now().minusHours(25));
		lessons.save(quiet);
		page("/buoi-hoc", parent);
		assertEquals(true, lessons.findById(offered.getId()).orElseThrow().isSelfConfirmed());
		page("/gs/lich-day?tab=week", tutor);
		ok(post("/gs/lich-ranh").param("slot", "T2-8").param("slot", "T3-10").param("slot", "XX-1"), tutor);
		assertEquals(true, html("/gs/lich-ranh", tutor).contains("2 khung"));
		assertEquals("T2 08:00 · T3 10:00", tutors.findById(t.getId()).orElseThrow().getSchedule());
		for (String sub : new String[]{"xac-minh", "nop", "trang-thai", "lich-gap", "bo-sung", "ket-qua"}) page("/gs/ho-so/" + sub, tutor);
		page("/gs/ho-so/thay-doi", tutor);
		ok(post("/gs/ho-so/thay-doi/huy"), tutor);
		page("/gs/danh-gia", tutor);
		for (String k : new String[]{"all", "match", "time", "report", "center"}) page("/thong-bao?k=" + k, parent);
		page("/ho-tro", parent);
		page("/ph/goi-y?subject=Toán", parent);
		page("/ph/ho-so", parent);
		page("/gia-su/" + t.getId(), parent);
		// Học thử: phụ huynh đánh giá và chọn bước tiếp theo
		var trial = new techcamp.giasu.model.Lesson();
		trial.setTutor(t); trial.setParent(accounts.findByUsername("0900000001").orElseThrow()); trial.setStudentName("Bé Thử");
		trial.setSubject("Toán"); trial.setType(LessonType.TRIAL); trial.setStatus(LessonStatus.DONE);
		trial.setStartAt(java.time.LocalDateTime.now().minusDays(1)); trial.setMinutes(60); trial.setFee(100000);
		lessons.save(trial);
		page("/buoi-hoc/" + trial.getId(), parent);
		ok(post("/buoi-hoc/" + trial.getId() + "/hoc-thu").param("expertise", "5").param("method", "4").param("punctual", "5")
				.param("attitude", "5").param("comment", "Tốt").param("decision", "OFFICIAL"), parent);
		assertEquals("OFFICIAL", lessons.findById(trial.getId()).orElseThrow().getTrialDecision());
		// Giải trình vi phạm
		var viol = new techcamp.giasu.model.Ticket();
		viol.setAuthor(accounts.findByUsername("0900000001").orElseThrow()); viol.setTarget(t.getAccount());
		viol.setType(TicketType.VIOLATION); viol.setSubject("Xin số điện thoại"); viol.setContent("Gia sư xin số");
		tickets.save(viol);
		page("/gs/vi-pham", tutor);
		ok(post("/gs/vi-pham/" + viol.getId()).param("explanation", "Em chỉ nhắn trên nền tảng."), tutor);
		assertEquals(true, tickets.findById(viol.getId()).orElseThrow().getExplainedAt() != null);

				// Hủy yêu cầu phải chọn nhóm lý do
		String cancelUrl = ok(post("/ph/yeu-cau").param("type", "ROUTE").param("subject", "Toán").param("grade", "THCS").param("area", "Cầu Giấy").param("address", "Số 3"), parent);
		assertEquals(true, call(post(cancelUrl + "/huy").param("group", "Khác"), parent).getFlashMap().get("error") != null);
		ok(post(cancelUrl + "/huy").param("group", "Học phí").param("reason", "Cao quá"), parent);
		assertEquals("Học phí: Cao quá", requests.findById(Long.valueOf(cancelUrl.substring(cancelUrl.lastIndexOf('/') + 1))).orElseThrow().getCancelReason());

		// SOS mặc định tắt; bật lên thì tạo một phiếu khẩn duy nhất
		assertEquals(true, call(post("/sos"), parent).getFlashMap().get("error") != null);
		var sosSetting = settings.findByCode("SOS_ENABLED").orElseThrow();
		ok(post("/admin/cau-hinh/" + sosSetting.getId()).param("content", "1"), admin);
		long beforeSos = tickets.count();
		ok(post("/sos").param("lat", "21.03").param("lng", "105.79"), parent);
		ok(post("/sos"), parent);
		assertEquals(beforeSos + 1, tickets.count());
		assertEquals(true, html("/admin/phieu", admin).contains("🆘 SOS"));

		// Giao diện admin mới: khung có thanh bên, tổng quan, hàng chờ, thống kê và trang "Thêm"
		String dash = html("/admin", admin);
		for (String part : new String[]{"adm-side", "adm-tabs", "Cần xử lý ngay", "Tuyển gia sư", "Hàng chờ hồ sơ"})
			assertEquals(true, dash.contains(part), part);
		assertEquals(true, html("/admin/duyet", admin).contains("Cần bổ sung"));
		assertEquals(true, html("/admin/thong-ke", admin).contains("Điểm trung bình"));
		assertEquals(true, html("/admin/them", admin).contains("Đăng xuất"));
		page("/ho-tro", parent);
		var phone = settings.findByCode("SUPPORT_PHONE").orElseThrow();
		ok(post("/admin/cau-hinh/" + phone.getId()).param("content", "0988000111"), admin);
		assertEquals(true, html("/tro-giup", null).contains("tel:0988000111"));
		assertEquals(true, html("/gia-su/" + t.getId() + "/danh-thiep", null).contains("data-card-image"));

				// Báo cáo vận hành: chỉ super admin, tệp Excel đúng định dạng
		var xlsx = mvc.perform(get("/admin/bao-cao/excel").with(admin)).andReturn().getResponse().getContentAsByteArray();
		var parts = new java.util.ArrayList<String>();
		try (var zip = new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(xlsx))) {
			for (var e = zip.getNextEntry(); e != null; e = zip.getNextEntry()) {
				parts.add(e.getName());
				javax.xml.parsers.DocumentBuilderFactory.newInstance().newDocumentBuilder()
						.parse(new java.io.ByteArrayInputStream(zip.readAllBytes()));
			}
		}
		assertEquals(true, parts.contains("xl/worksheets/sheet3.xml"));
		page("/admin/bao-cao", admin);
		page("/admin", admin);
		assertEquals(403, call(get("/admin/bao-cao/excel"), support).getResponse().getStatus());

		// Bài kiểm tra đầu vào: chấm theo đúng đề đã phát, mỗi ngày một lần
		var subject = tutors.findById(t.getId()).orElseThrow().getSubjects().split(",")[0];
		ok(post("/admin/cau-hoi").param("subject", subject).param("content", "1 + 1 = ?").param("a", "1").param("b", "2")
				.param("c", "3").param("d", "4").param("answer", "2"), admin);
		page("/admin/cau-hoi", admin);
				var opened = mvc.perform(get("/gs/kiem-tra").param("subject", subject).with(tutor)).andReturn().getResponse();
		assertEquals(200, opened.getStatus());
		var exam = opened.getCookie("SESSION");
		var question = questions.findAll().getFirst();
		ok(post("/gs/kiem-tra").param("subject", subject).param("q" + question.getId(), "2").cookie(exam), tutor);
		assertEquals(1, results.findAll().getFirst().getCorrect());
		assertEquals(true, call(post("/gs/kiem-tra").param("subject", subject).cookie(exam), tutor).getFlashMap().get("error") != null);
		page("/gs/kiem-tra", tutor);
		page("/admin/duyet/gia-su/" + t.getId(), admin);

		// Xác thực 2 lớp: mã đúng chuẩn RFC 6238; đã bật thì đăng nhập phải nhập mã
		assertEquals("287082", techcamp.giasu.service.Totp.code("GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ", 1));
		var boss = new techcamp.giasu.model.Account();
		boss.setUsername("boss"); boss.setFullName("Boss"); boss.setRole(Role.ADMIN); boss.setAdminRole(AdminRole.SUPER);
		boss.setPassword(new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder().encode("matkhau-dai-123"));
		boss.setTotpSecret(techcamp.giasu.service.Totp.newSecret());
		accounts.save(boss);
		var otp = mvc.perform(post("/login").param("username", "boss").param("password", "matkhau-dai-123").with(csrf())).andReturn()
				.getResponse().getCookie("SESSION");
		assertEquals("/xac-thuc", mvc.perform(get("/admin").cookie(otp)).andReturn().getResponse().getRedirectedUrl());
		var entered = mvc.perform(post("/xac-thuc").param("code", techcamp.giasu.service.Totp.code(boss.getTotpSecret(), System.currentTimeMillis() / 30_000))
				.cookie(otp).with(csrf())).andReturn().getResponse();
		assertEquals("/admin", entered.getRedirectedUrl());
		assertEquals(200, mvc.perform(get("/admin").cookie(otp)).andReturn().getResponse().getStatus());
		page("/tai-khoan", admin);

				// Thẻ gia sư có điểm đánh giá
		assertEquals(true, html("/gia-su", null).contains("★ 5,0 (1 đánh giá)"));
		// Gợi ý lớp chỉ báo gia sư rảnh đúng giờ; đúng thế mạnh thì ghi rõ
		var free = tutors.findById(t.getId()).orElseThrow();
		free.setSchedule("T2 Tối, T4 Tối");
		free.setStrengths("Ôn thi vào 10, hình học");
		free.setAvailable(true);
		tutors.save(free);
		java.util.function.LongSupplier alerts = () -> notifications.findAll().stream()
				.filter(n -> n.getAccount().getId().equals(tutorAccountId) && n.getBody().startsWith("Lớp mới gần bạn")).count();
		var lesson10 = post("/ph/yeu-cau").param("type", "ROUTE").param("subject", "Toán").param("grade", "THCS").param("area", free.getArea())
				.param("address", "Số 5").param("lat", String.valueOf(free.getLat())).param("lng", String.valueOf(free.getLng()));
		long before10 = alerts.getAsLong();
		ok(lesson10.param("slots", "CN Sáng"), parent);
		assertEquals(before10, alerts.getAsLong());
		ok(post("/ph/yeu-cau").param("type", "ROUTE").param("subject", "Toán").param("grade", "THCS").param("area", free.getArea())
				.param("address", "Số 5").param("lat", String.valueOf(free.getLat())).param("lng", String.valueOf(free.getLng()))
				.param("slots", "CN Sáng", "T2 Tối").param("weak", "Ôn thi vào 10"), parent);
		assertEquals(before10 + 1, alerts.getAsLong());
		assertEquals(true, notifications.findAll().stream().anyMatch(n -> n.getBody().endsWith("(đúng thế mạnh của bạn)")));

		// Quá thời gian chờ: radar báo hết hạn, gia sư không nhận được, phụ huynh bấm tìm lại
		instant.setSearchAt(LocalDateTime.now().minusMinutes(31));
		requests.save(instant);
		assertEquals(true, mvc.perform(get("/ph/yeu-cau/" + instant.getId() + "/radar").with(parent)).andReturn()
				.getResponse().getContentAsString().contains("EXPIRED"));
		page("/ph/yeu-cau/" + instant.getId(), parent);
		assertEquals(true, call(post("/gs/yeu-cau/" + instant.getId() + "/nhan-ngay"), tutor).getFlashMap().get("error") != null);
		ok(post("/ph/yeu-cau/" + instant.getId() + "/tim-lai"), parent);
		// không tích cam kết thì không nhận được lớp
		assertEquals(true, call(post("/gs/yeu-cau/" + instant.getId() + "/nhan-ngay"), tutor).getFlashMap().get("error") != null);
		page("/gs/lop/" + instant.getId(), tutor);
		ok(post("/gs/yeu-cau/" + instant.getId() + "/nhan-ngay").param("commit", "true"), tutor);

		// Tin nhắn, hỗ trợ
		ok(post("/tin-nhan/" + tutorAccountId).param("body", "Chào thầy"), parent);
		page("/tin-nhan/" + parentId, tutor);
		page("/tin-nhan", tutor);
		ok(post("/ho-tro").param("type", "DISPUTE").param("subject", "Buổi học").param("content", "Nội dung")
				.param("lessonId", lesson.getId().toString()).param("changeTutor", "true"), parent);
		ok(post("/tai-khoan/mat-khau").param("current", "123456").param("next", "12345678"), parent);

		// Hồ sơ, bằng cấp, CCCD của gia sư mới duyệt
		var bao = user("0900000004").roles("TUTOR");
		ok(multipart("/gs/ho-so").file(png("avatar")).param("fullName", "Phạm Quốc Bảo").param("area", "Thanh Xuân")
				.param("bio", "x").param("lat", "").param("lng", "").param("subjects", "Hóa học").param("grades", "THPT")
				.param("fee", "180000").param("experienceYears", "1").param("slots", "T2 Tối"), bao);
		ok(post("/gs/vi-tri").param("lat", "21.0").param("lng", "105.8"), bao);
		page("/gs", bao);
		ok(multipart("/gs/ho-so/cccd").file(png("front")).file(png("back")).file(png("portrait")), bao);
		idInfo("Phạm Quốc Bảo", "000004", bao);
		ok(multipart("/gs/ho-so/bang-cap").file(png("file")).param("title", "Cử nhân Hóa").param("issuer", "Đại học Sư phạm Hà Nội")
				.param("serialNo", "A123456").param("holderName", "Phạm Quốc Bảo").param("gradYear", "2018"), bao);
		page("/gs/ho-so", bao);
		var t4 = tutors.findByAccount(accounts.findByUsername("0900000004").orElseThrow()).orElseThrow();
		String secret = "/tep/" + t4.getIdFront();
		page(secret, bao);
		page(secret, admin);
		assertEquals(404, call(get(secret), parent).getResponse().getStatus());
		page("/admin/duyet", admin);
		page("/admin/duyet/gia-su/" + t4.getId(), admin);
		ok(post("/admin/duyet/gia-su/" + t4.getId() + "/phong-van").param("score", "9"), admin);
		ok(post("/admin/duyet/gia-su/" + t4.getId()).param("kind", "identity").param("approve", "true"), admin);
		// chưa ghi nhận hợp đồng đã ký thì chưa duyệt được hồ sơ giảng dạy
		var profileOk = post("/admin/duyet/gia-su/" + t4.getId()).param("kind", "profile").param("approve", "true");
		assertEquals(true, call(profileOk, admin).getFlashMap().get("error") != null);
		ok(post("/admin/duyet/gia-su/" + t4.getId() + "/hop-dong").param("date", java.time.LocalDate.now().toString()), admin);
		ok(post("/admin/duyet/gia-su/" + t4.getId()).param("kind", "profile").param("approve", "true"), admin);
		assertEquals("Đã xác minh & Ký HĐ", tutors.findById(t4.getId()).orElseThrow().getBadge());
		// duyệt bằng cấp bắt buộc ghi nguồn đối soát; thiếu nguồn thì chặn
		long certId = certificates.findAll().getFirst().getId();
		var certOwner = certificates.findById(certId).orElseThrow().getTutor();
		page("/admin/duyet/gia-su/" + certOwner.getId(), admin);
		assertEquals(true, call(post("/admin/duyet/bang-cap/" + certId).param("approve", "true"), admin).getFlashMap().get("error") != null);
		ok(post("/admin/duyet/bang-cap/" + certId).param("approve", "true").param("source", "Cơ sở đào tạo cấp bằng"), admin);
		var degreeCheck = verificationChecks.findAll().stream().filter(c -> c.getCertificate() != null && c.getCertificate().getId() == certId).findFirst().orElseThrow();
		assertEquals(CheckResult.PASSED, degreeCheck.getResult());
		assertEquals("Cơ sở đào tạo cấp bằng", degreeCheck.getSource());
		// sáu tầng: văn bằng, danh tính, hợp đồng đã xong; chuyên môn chỉ xong khi có phiếu hoặc bài test đạt
		var t4now = tutors.findById(t4.getId()).orElseThrow();
		var layerMap = verification.layers(t4now).stream().collect(java.util.stream.Collectors.toMap(l -> l.type(), l -> l.state()));
		assertEquals(LayerState.DONE, layerMap.get(VerifyLayer.DEGREE));
		assertEquals(LayerState.DONE, layerMap.get(VerifyLayer.CONTRACT));
		assertEquals(LayerState.DONE, layerMap.get(VerifyLayer.ACCOUNT));
		assertEquals(true, layerMap.get(VerifyLayer.EXPERTISE) != LayerState.DONE);
		call(post("/admin/duyet/gia-su/" + t4.getId() + "/chuyen-mon").param("result", "FAILED").param("source", "Bộ phận chuyên môn của trung tâm"), admin);
		assertEquals(true, verificationChecks.findAll().stream().noneMatch(c -> c.getLayer() == VerifyLayer.EXPERTISE), "không đạt phải ghi lý do");
		ok(post("/admin/duyet/gia-su/" + t4.getId() + "/chuyen-mon").param("result", "PASSED").param("source", "Bộ phận chuyên môn của trung tâm").param("note", "Dạy thử đạt"), admin);
		assertEquals(LayerState.DONE, verification.layers(tutors.findById(t4.getId()).orElseThrow()).stream().filter(l -> l.type() == VerifyLayer.EXPERTISE).findFirst().orElseThrow().state());
		assertEquals(true, html("/gia-su/" + t4.getId(), null).contains("tầng xác minh"));
		page("/admin/duyet/gia-su/" + t4.getId(), admin);

		var t5 = tutors.findByAccount(accounts.findByUsername("0911111111").orElseThrow()).orElseThrow();
		var fresh = user("0911111111").roles("TUTOR");
		ok(multipart("/gs/ho-so/cccd").file(png("front")).file(png("back")).file(png("portrait")), fresh);
		idInfo("Nguyễn Văn Tươi", "000005", fresh);
		ok(post("/admin/duyet/gia-su/" + t5.getId() + "/bo-sung").param("reason", "Ảnh mờ"), admin);
		ok(multipart("/gs/ho-so/cccd").file(png("front")).file(png("back")).file(png("portrait")), fresh);
		// chưa phỏng vấn thì không duyệt được
		assertEquals(true, call(post("/admin/duyet/gia-su/" + t5.getId() + "/phe-duyet"), admin).getFlashMap().get("error") != null);
		page("/admin/duyet/gia-su/" + t5.getId(), admin);
		ok(post("/admin/duyet/gia-su/" + t5.getId() + "/phong-van").param("score", "8"), admin);
		ok(post("/admin/duyet/gia-su/" + t5.getId() + "/phe-duyet"), admin);
		assertEquals(true, tutors.findById(t5.getId()).orElseThrow().isVerified());

		// ===== Quy trình duyệt hồ sơ mới =====
		ok(post("/dang-ky").param("fullName", "Gia Sư Thử").param("username", "0933333333").param("password", "12345678")
				.param("role", "TUTOR").param("agree", "true"), null);
		var gt = user("0933333333").roles("TUTOR");
		ok(multipart("/gs/ho-so").file(png("avatar")).param("fullName", "Gia Sư Thử").param("area", "Cầu Giấy").param("bio", "x")
				.param("lat", "").param("lng", "").param("subjects", "Toán").param("grades", "THCS").param("fee", "150000")
				.param("experienceYears", "2").param("slots", "T2 Tối"), gt);
		ok(multipart("/gs/ho-so/cccd").file(png("front")).file(png("back")).file(png("portrait")), gt);
		assertEquals(true, call(post("/gs/ho-so/gui-duyet").param("commit", "true"), gt).getFlashMap().get("error") != null); // chưa khai số CCCD
		idInfo("Gia Sư Thử", "000006", gt);
		ok(post("/gs/ho-so/gui-duyet").param("commit", "true"), gt);
		var t6 = tutors.findByAccount(accounts.findByUsername("0933333333").orElseThrow()).orElseThrow();
		assertEquals(ReviewStage.SUBMITTED, t6.getStage());
		// mở hồ sơ thì chuyển sang "Đang xét" và gán cho người mở
		page("/admin/duyet/gia-su/" + t6.getId(), admin);
		assertEquals(ReviewStage.REVIEWING, tutors.findById(t6.getId()).orElseThrow().getStage());
		for (String url : new String[]{"/admin/duyet?tab=REVIEWING", "/admin/duyet?tab=done&q=Thử", "/admin/duyet?late=true",
				"/admin/duyet/gia-su/" + t6.getId() + "/bo-sung", "/admin/duyet/gia-su/" + t6.getId() + "/ket-luan",
				"/admin/lich-moi-gap", "/admin/lich-moi-gap?week=1", "/admin/thay-doi-ho-so", "/admin/thay-doi-ho-so?tab=ok",
				"/admin/yeu-cau-xoa", "/admin/thong-ke", "/admin/them", "/admin/nhat-ky", "/admin/nhat-ky?cat=REVIEW&q=hồ sơ&days=7",
				"/admin/nhat-ky/xuat", "/admin/phap-ly", "/admin/danh-muc?tab=SUBJECT", "/admin/danh-muc?tab=AREA", "/admin/cau-hoi?tab=test",
				"/admin/cau-hoi?tab=rank", "/admin/thong-bao", "/admin/cau-hinh"})
			page(url, admin);
		ok(post("/admin/duyet/gia-su/" + t6.getId() + "/cccd").param("match", "true"), admin);
		assertEquals(true, tutors.findById(t6.getId()).orElseThrow().getIdMatch());
		// yêu cầu bổ sung: gia sư thấy đúng mục được đánh dấu
		ok(post("/admin/duyet/gia-su/" + t6.getId() + "/bo-sung").param("items", "CCCD mặt sau").param("note_CCCD mặt sau", "Ảnh bị lóa"), admin);
		assertEquals(ReviewStage.SUPPLEMENT, tutors.findById(t6.getId()).orElseThrow().getStage());
		assertEquals(true, html("/gs/ho-so", gt).contains("Ảnh bị lóa"));
		ok(multipart("/gs/ho-so/cccd").file(png("front")).file(png("back")).file(png("portrait")), gt);
		assertEquals(ReviewStage.SUBMITTED, tutors.findById(t6.getId()).orElseThrow().getStage());
		// lịch mời gặp: mở khung giờ, mời, gia sư xác nhận
		var later = LocalDateTime.now().plusDays(2).withHour(10).withMinute(0);
		ok(post("/admin/lich-moi-gap/mo-khung").param("startAt", at(later)), admin);
		var slot = meetingSlots.findAll().getFirst();
		ok(post("/admin/lich-moi-gap/moi").param("tutorId", t6.getId().toString()).param("slotId", slot.getId().toString()), admin);
		assertEquals(ReviewStage.INVITED, tutors.findById(t6.getId()).orElseThrow().getStage());
		assertEquals(true, html("/gs/ho-so", gt).contains("Xác nhận sẽ đến"));
		ok(post("/gs/ho-so/lich-gap/xac-nhan"), gt);
		assertEquals(SlotStatus.CONFIRMED, meetingSlots.findById(slot.getId()).orElseThrow().getStatus());
		// chưa tới ngày gặp thì chưa điểm danh được
		assertEquals(true, call(post("/admin/lich-moi-gap/" + slot.getId() + "/vang"), admin).getFlashMap().get("error") != null);
		ok(post("/admin/lich-moi-gap/" + slot.getId() + "/huy"), admin);
		assertEquals(SlotStatus.OPEN, meetingSlots.findById(slot.getId()).orElseThrow().getStatus());
		// vắng 2 lần thì tự chuyển Không đạt, và không nộp lại ngay được
		for (int i = 1; i <= 2; i++) {
			ok(post("/admin/lich-moi-gap/mo-khung").param("startAt", at(LocalDateTime.now().plusMinutes(i + 1))), admin);
			var today = meetingSlots.findAll().getLast();
			ok(post("/admin/lich-moi-gap/moi").param("tutorId", t6.getId().toString()).param("slotId", today.getId().toString()), admin);
			ok(post("/admin/lich-moi-gap/" + today.getId() + "/vang"), admin);
		}
		var failed = tutors.findById(t6.getId()).orElseThrow();
		assertEquals(ReviewStage.FAILED, failed.getStage());
		assertEquals(2, failed.getNoShows());
		assertEquals(true, failed.getResubmitAfter().isAfter(java.time.LocalDate.now()));
		assertEquals(true, call(post("/gs/ho-so/gui-duyet").param("commit", "true"), gt).getFlashMap().get("error") != null);
		// quy tắc vận hành: lưu nhiều giá trị một lần, giá trị sai thì không lưu
		ok(post("/admin/cau-hinh").param("REVIEW_SLA_DAYS", "4").param("MAX_NO_SHOW", "2").param("OFFICE_ADDRESS", "Tòa S3"), admin);
		assertEquals("4", settings.findByCode("REVIEW_SLA_DAYS").orElseThrow().getContent());
		assertEquals(true, call(post("/admin/cau-hinh").param("REVIEW_SLA_DAYS", "400"), admin).getFlashMap().get("error") != null);
		assertEquals("4", settings.findByCode("REVIEW_SLA_DAYS").orElseThrow().getContent());
		ok(post("/admin/cau-hinh").param("REVIEW_SLA_DAYS", "3"), admin);
		// thông báo có loại và tiêu đề, lưu lịch sử
		ok(post("/admin/thong-bao").param("group", "TUTOR").param("kind", "Bảo trì hệ thống").param("title", "Bảo trì 23h").param("body", "Hệ thống tạm dừng 30 phút"), admin);
		ok(post("/admin/thong-bao").param("group", "PARENT").param("title", "Hẹn giờ").param("body", "Gửi sau").param("when", "later").param("at", java.time.LocalDateTime.now().plusDays(1).format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm"))), admin);
		page("/admin/thong-bao", admin);
		page("/admin/tranh-chap", admin);
		page("/admin", admin);
		assertEquals(true, html("/admin/thong-bao", admin).contains("Bảo trì 23h"));
		assertEquals(true, html("/admin/nhat-ky?cat=REVIEW", admin).contains("FR-AD-08"));
		// kết luận Không đạt bắt buộc chọn lý do
		ok(post("/dang-ky").param("fullName", "Gia Sư Hai").param("username", "0944444444").param("password", "12345678")
				.param("role", "TUTOR").param("agree", "true"), null);
		var g2 = user("0944444444").roles("TUTOR");
		ok(multipart("/gs/ho-so").file(png("avatar")).param("fullName", "Gia Sư Hai").param("area", "Cầu Giấy").param("bio", "x")
				.param("lat", "").param("lng", "").param("subjects", "Lý").param("grades", "THPT").param("fee", "150000")
				.param("experienceYears", "2").param("slots", "T2 Tối"), g2);
		idInfo("Gia Sư Hai", "000007", g2);
		ok(post("/gs/ho-so/gui-duyet").param("commit", "true"), g2);
		var t7 = tutors.findByAccount(accounts.findByUsername("0944444444").orElseThrow()).orElseThrow();
		assertEquals(true, call(post("/admin/duyet/gia-su/" + t7.getId() + "/ket-luan").param("result", "fail"), admin).getFlashMap().get("error") != null);
		ok(post("/admin/duyet/gia-su/" + t7.getId() + "/ket-luan").param("result", "fail").param("reason", "Chuyên môn chưa đạt").param("note", "Cảm ơn bạn"), admin);
		assertEquals(ReviewStage.FAILED, tutors.findById(t7.getId()).orElseThrow().getStage());
		// hồ sơ đã duyệt: đổi môn dạy phải chờ duyệt, phụ huynh vẫn thấy môn cũ
		String oldSubjects = tutors.findById(t4.getId()).orElseThrow().getSubjects();
		ok(multipart("/gs/ho-so").file(png("avatar")).param("fullName", "Phạm Quốc Bảo").param("area", "Thanh Xuân")
				.param("bio", "x").param("lat", "").param("lng", "").param("subjects", "Hóa học").param("subjects", "Sinh học").param("grades", "THPT")
				.param("fee", "180000").param("experienceYears", "1").param("slots", "T2 Tối"), bao);
		assertEquals(oldSubjects, tutors.findById(t4.getId()).orElseThrow().getSubjects());
		assertEquals(1, profileChanges.findByTutorAndStatus(t4, ChangeStatus.PENDING).size());
		assertEquals(true, html("/admin/thay-doi-ho-so", admin).contains("Sinh học"));
		assertEquals(true, call(post("/admin/thay-doi-ho-so/" + t4.getId()).param("approve", "false"), admin).getFlashMap().get("error") != null);
		ok(post("/admin/thay-doi-ho-so/" + t4.getId()).param("approve", "true"), admin);
		assertEquals(true, tutors.findById(t4.getId()).orElseThrow().getSubjects().contains("Sinh học"));
		// yêu cầu xóa dữ liệu: xác thực mật khẩu, từ chối cần lý do, thực hiện thì ẩn danh tài khoản
		var erasureParent = user("0944444444").roles("TUTOR");
		assertEquals(true, call(post("/tai-khoan/xoa-du-lieu").param("password", "sai"), erasureParent).getFlashMap().get("error") != null);
		ok(post("/tai-khoan/xoa-du-lieu").param("password", "12345678"), erasureParent);
		var er = erasures.findAll().getFirst();
		assertEquals(true, html("/admin/yeu-cau-xoa", admin).contains("Gia Sư Hai"));
		assertEquals(true, call(post("/admin/yeu-cau-xoa/" + er.getId() + "/tu-choi").param("reason", ""), admin).getFlashMap().get("error") != null);
		ok(post("/admin/yeu-cau-xoa/" + er.getId() + "/thuc-hien"), admin);
		assertEquals(ErasureStatus.DONE, erasures.findById(er.getId()).orElseThrow().getStatus());
		assertEquals(true, accounts.findById(er.getAccount().getId()).orElseThrow().getUsername().startsWith("deleted-"));

		// Mọi trang còn lại
		for (String url : new String[]{"/ph", "/ph/ho-so", "/ph/yeu-cau", "/ph/yeu-cau/moi", "/ph/yeu-cau/moi?type=INSTANT",
				"/ph/goi-y?subject=Toán", "/buoi-hoc", "/buoi-hoc?status=DONE&type=", "/tin-nhan", "/ho-tro", "/thong-bao",
				"/tai-khoan", "/gia-su/" + t.getId()})
			page(url, parent);
		for (String url : new String[]{"/gs", "/gs/tim-lop?r=1000", "/gs/lich-day", "/gs/thu-nhap", "/thong-bao", "/tin-nhan", "/ho-tro", "/tai-khoan"})
			page(url, tutor);
		var ticket = tickets.findAll().stream().filter(x -> x.getType() == TicketType.DISPUTE).findFirst().orElseThrow();
		for (String url : new String[]{"/admin", "/admin/nguoi-dung", "/admin/nguoi-dung?role=TUTOR&locked=",
				"/admin/nguoi-dung/" + parentId, "/admin/nguoi-dung/" + tutorAccountId, "/admin/nguoi-dung/xuat-csv",
				"/admin/yeu-cau", "/admin/yeu-cau/" + request.getId(), "/admin/buoi-hoc", "/admin/buoi-hoc?late=true",
				"/admin/buoi-hoc/" + lesson.getId(), "/admin/phieu", "/admin/phieu/" + ticket.getId() + "?chat=true",
				"/admin/danh-gia", "/admin/danh-muc", "/admin/thong-bao", "/admin/cau-hinh", "/admin/quan-tri-vien",
				"/admin/nhat-ky"})
			page(url, admin);
		for (String url : new String[]{"/admin/duyet?tab=ok", "/admin/duyet?tab=more", "/admin/lop", "/admin/lop?tab=live", "/admin/lop?tab=next",
				"/admin/lop?tab=done", "/admin/phieu?tab=change", "/admin/phieu?tab=done"})
			page(url, admin);
		ok(post("/admin/phieu/" + ticket.getId() + "/nhac"), admin);
		String replacement = ok(post("/admin/phieu/" + ticket.getId() + "/doi-gia-su"), admin);
		page(replacement, admin);
		assertEquals(403, call(get("/admin/lop"), tutor).getResponse().getStatus());
		ok(post("/admin/phieu/" + ticket.getId()).param("status", "DONE").param("reply", "Đã xử lý"), admin);
		ok(post("/admin/thong-bao").param("group", "ALL").param("body", "Bảo trì"), admin);

		// Phân công phiếu: người được giao giữ nguyên dù người khác cập nhật phiếu
		ok(post("/admin/phieu/" + ticket.getId() + "/phan-cong").param("staffId", staff.getId().toString()), admin);
		ok(post("/admin/phieu/" + ticket.getId()).param("status", "PROCESSING").param("reply", "Đang xem"), admin);
		assertEquals(staff.getId(), tickets.findById(ticket.getId()).orElseThrow().getHandler().getId());
		page("/admin/phieu?tab=mine", support);
		page("/admin/phieu/" + ticket.getId(), support);

		// Tra cứu: danh sách lọc theo khu vực, hiện thông tin gia sư và lịch sử yêu cầu của phụ huynh
		assertEquals(true, html("/admin/nguoi-dung?role=TUTOR&area=Cầu Giấy", admin).contains("Xác minh"));
		assertEquals(false, html("/admin/nguoi-dung?role=PARENT&area=Hà Đông", admin).contains("0900000001"));
		assertEquals(true, html("/admin/nguoi-dung/" + parentId, admin).contains("/admin/yeu-cau/" + request.getId()));

		// Điều phối theo khoảng cách: gần nhất xếp trước, lọc được dưới 500 m
		var open = new techcamp.giasu.model.TutorRequest();
		open.setParent(accounts.findById(parentId).orElseThrow()); open.setType(RequestType.ROUTE); open.setSubject("Toán");
		var here = tutors.findById(t.getId()).orElseThrow();
		open.setGrade("THCS"); open.setLat(here.getLat()); open.setLng(here.getLng());
		requests.save(open);
		assertEquals(true, html("/admin/yeu-cau/" + open.getId() + "?within=500", admin).contains("/gia-su/" + t.getId() + "\""));
		open.setLat(10.0); open.setLng(106.0);
		requests.save(open);
		assertEquals(false, html("/admin/yeu-cau/" + open.getId() + "?within=500", admin).contains("/gia-su/" + t.getId() + "\""));
		page("/admin/lop", admin);

		// Xếp hạng theo tiêu chí
		for (var setting : settings.findAll()) if (setting.getCode().startsWith("RANK_GOOD"))
			ok(post("/admin/cau-hinh/" + setting.getId()).param("content", setting.getCode().endsWith("RATING") ? "3.5" : "1"), admin);
		assertEquals(true, html("/admin/nguoi-dung/" + tutorAccountId, admin).contains("Áp dụng hạng đề xuất"));
		ok(post("/admin/nguoi-dung/" + tutorAccountId + "/hang").param("tutorRank", "GOOD"), admin);

		// Trang chi tiết phải hiện được hồ sơ học sinh và hồ sơ gia sư (từng bị biến của khung trang che mất)
		assertEquals(true, html("/admin/nguoi-dung/" + parentId, admin).contains("Học sinh: Minh An"));
		assertEquals(true, html("/admin/nguoi-dung/" + tutorAccountId, admin).contains("Đổi hạng"));

		// Chế tài theo cấp độ, lưu lịch sử; tạm khóa hết hạn thì tự mở
		String sanction = "/admin/nguoi-dung/" + tutorAccountId + "/che-tai";
		assertEquals(403, call(post(sanction).param("level", "WARNING").param("reason", "x"), support).getResponse().getStatus());
		ok(post(sanction).param("level", "DEMOTE").param("reason", "Đến muộn"), admin);
		assertEquals(TutorRank.STANDARD, tutors.findById(t.getId()).orElseThrow().getTutorRank());
		ok(post(sanction).param("level", "TEMP_LOCK").param("days", "3").param("reason", "Tái phạm"), admin);
		var punished = accounts.findById(tutorAccountId).orElseThrow();
		assertEquals(true, punished.isLocked());
		punished.setLockedUntil(LocalDateTime.now().minusMinutes(1));
		accounts.save(punished);
		assertEquals(false, accounts.findById(tutorAccountId).orElseThrow().isLocked());
		assertEquals(true, html("/admin/nguoi-dung/" + tutorAccountId, admin).contains("Tái phạm"));

		// Văn bản pháp lý: sửa thì lên phiên bản và có ngày hiệu lực
		var terms = settings.findByCode("LEGAL_TERMS").orElseThrow();
		ok(post("/admin/cau-hinh/" + terms.getId()).param("content", terms.getContent() + " Bổ sung.")
				.param("effectiveDate", java.time.LocalDate.now().plusDays(10).toString()), admin);
		assertEquals(false, html("/phap-ly/dieu-khoan", parent).contains("Bổ sung."));
		assertEquals(true, html("/admin/phap-ly/" + terms.getId(), admin).contains("Bổ sung."));
		page("/admin/cau-hinh", admin);

		// Xóa dữ liệu chỉ làm được sau khi đã xác minh chủ tài khoản
		var erase = post("/admin/nguoi-dung/" + parentId + "/an-danh");
		assertEquals(true, call(erase, admin).getFlashMap().get("error") != null);
		assertEquals("0900000001", accounts.findById(parentId).orElseThrow().getUsername());
		Long gone = accounts.findByUsername("0922222222").orElseThrow().getId();
		ok(post("/admin/nguoi-dung/" + gone + "/an-danh").param("verified", "true").param("note", "Đã gọi"), admin);
		assertEquals("deleted-" + gone, accounts.findById(gone).orElseThrow().getUsername());

		// Danh mục: sửa tên thì hồ sơ đổi theo, mục đang dùng chỉ ẩn được, loại mới hiện trong form của phụ huynh
		ok(post("/admin/danh-muc").param("type", "BUILDING").param("name", "Tòa S1.01"), admin);
		ok(post("/admin/danh-muc").param("type", "PROGRAM").param("name", "Cambridge"), admin);
		assertEquals(true, html("/ph/yeu-cau/moi?type=ROUTE", parent).contains("Tòa S1.01"));
		var toan = catalog.findByTypeOrderById(CatalogType.SUBJECT).getFirst();
		assertEquals(true, call(post("/admin/danh-muc/" + toan.getId() + "/xoa"), admin).getFlashMap().get("error") != null);
		ok(post("/admin/danh-muc/" + toan.getId() + "/sua").param("name", "Toán học"), admin);
		assertEquals(true, tutors.findById(t.getId()).orElseThrow().getSubjects().contains("Toán học"));
		ok(post("/admin/danh-muc/" + toan.getId() + "/an").param("hidden", "true"), admin);
		assertEquals(false, html("/ph/yeu-cau/moi?type=ROUTE", parent).contains("Toán học"));
		page("/admin/danh-muc", admin);

		// Quên mật khẩu: tạo một phiếu duy nhất, quản trị cấp mật khẩu tạm
		long before = tickets.count();
		ok(post("/quen-mat-khau").param("username", "0900000003"), null);
		ok(post("/quen-mat-khau").param("username", "0900000003"), null);
		ok(post("/quen-mat-khau").param("username", "0999999999"), null);
		assertEquals(before + 1, tickets.count());
		Long third = accounts.findByUsername("0900000003").orElseThrow().getId();
		String oldHash = accounts.findById(third).orElseThrow().getPassword();
		ok(post("/admin/nguoi-dung/" + third + "/mat-khau"), admin);
		assertEquals(false, oldHash.equals(accounts.findById(third).orElseThrow().getPassword()));

		// Sai mật khẩu 5 lần thì tạm khóa, kể cả khi sau đó nhập đúng; máy khác không bị ảnh hưởng
		for (int i = 0; i < 5; i++)
			assertEquals("/login?error", call(post("/login").param("username", "0900000002").param("password", "sai"), null)
					.getResponse().getRedirectedUrl());
		assertEquals("/login?wait", call(post("/login").param("username", "0900 000 002").param("password", "123456"), null)
				.getResponse().getRedirectedUrl());
		page("/login?wait", null);
		assertEquals("/", call(post("/login").param("username", "0900000002").param("password", "123456")
				.with(r -> { r.setRemoteAddr("10.0.0.9"); return r; }), null).getResponse().getRedirectedUrl());

		// Thông báo đẩy: chỉ nhận địa chỉ máy chủ đẩy được phép, và gửi thật khi có tin nhắn
		var received = new java.util.concurrent.LinkedBlockingQueue<String>();
		var fake = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("localhost", 0), 0);
		fake.createContext("/push", x -> {
			received.add(x.getRequestHeaders().getFirst("Content-Encoding") + "|" + x.getRequestHeaders().getFirst("Authorization")
					+ "|" + x.getRequestBody().readAllBytes().length);
			x.sendResponseHeaders(410, -1); // báo thiết bị đã hủy: app phải xóa đăng ký
			x.close();
		});
		fake.start();
		var device = techcamp.giasu.service.WebPush.newKeyPair();
		String p256dh = techcamp.giasu.service.WebPush.encode(techcamp.giasu.service.WebPush.point((java.security.interfaces.ECPublicKey) device.getPublic()));
		String auth = techcamp.giasu.service.WebPush.encode(new byte[16]);
		assertEquals(400, call(post("/push/dang-ky").param("endpoint", "http://169.254.169.254/x").param("p256dh", p256dh).param("auth", auth), tutor)
				.getResponse().getStatus());
		assertEquals(204, call(post("/push/dang-ky").param("endpoint", "http://localhost:" + fake.getAddress().getPort() + "/push")
				.param("p256dh", p256dh).param("auth", auth), tutor).getResponse().getStatus());
		ok(post("/tin-nhan/" + tutorAccountId).param("body", "Thử đẩy"), parent);
		String push = received.poll(10, java.util.concurrent.TimeUnit.SECONDS);
		assertEquals(true, push != null && push.startsWith("aes128gcm|vapid t="));
		for (int i = 0; i < 50 && pushDevices.count() > 0; i++) Thread.sleep(100);
		assertEquals(0, pushDevices.count());
		fake.stop(0);
		page("/sw.js", null);
		page("/manifest.webmanifest", null);
		assertEquals(200, call(get("/push/khoa"), tutor).getResponse().getStatus());

		// Đăng nhập bằng mã QR đã bỏ theo sheet
		assertEquals(404, call(get("/qr-login"), tutor).getResponse().getStatus());

		// Giáo trình chuẩn, cam kết của gia sư và tiến độ theo chuyên đề
		page("/admin/giao-trinh", admin);
		assertEquals(true, call(post("/admin/giao-trinh").param("title", "Toán 9").param("subject", "Toán").param("grade", "THCS").param("topics", "  \n "), admin)
				.getFlashMap().get("error") != null);
		String curUrl = ok(post("/admin/giao-trinh").param("title", "Toán 9 ôn thi").param("subject", "Toán").param("grade", "THCS")
				.param("topics", "Căn bậc hai\nHàm số bậc nhất\nHệ phương trình\nCăn bậc hai"), admin);
		Long curId = Long.valueOf(curUrl.substring(curUrl.lastIndexOf('/') + 1));
		page(curUrl, admin);
		var classLesson = new techcamp.giasu.model.Lesson();
		classLesson.setTutor(t); classLesson.setParent(accounts.findByUsername("0900000001").orElseThrow()); classLesson.setStudentName("Bé Giáo Trình");
		classLesson.setSubject("Toán"); classLesson.setType(LessonType.ROUTE); classLesson.setStatus(LessonStatus.DONE);
		classLesson.setStartAt(java.time.LocalDateTime.now().minusDays(2)); classLesson.setMinutes(90); classLesson.setFee(100000);
		classLesson.setReportContent("Con làm tốt phần căn bậc hai."); classLesson.setReportedAt(java.time.LocalDateTime.now().minusDays(2));
		lessons.save(classLesson);
		assertEquals(true, html(curUrl, admin).contains("Bé Giáo Trình"));
		ok(post("/admin/giao-trinh/" + curId + "/gan").param("lesson", String.valueOf(classLesson.getId())), admin);
		var assignment = courseAssignments.findByTutorAndActiveTrueOrderByAssignedAtDesc(t).getFirst();
		String courseUrl = "/gs/giao-trinh/" + assignment.getId();
		assertEquals(true, html("/gs/giao-trinh", tutor).contains("Bé Giáo Trình"));
		assertEquals(404, call(get(courseUrl), other).getResponse().getStatus());
		// Chưa cam kết thì chưa cập nhật được tiến độ
		assertEquals(true, call(post(courseUrl + "/tien-do").param("status0", "DONE"), tutor).getFlashMap().get("error") != null);
		assertEquals(true, call(post(courseUrl + "/cam-ket"), tutor).getFlashMap().get("error") != null);
		ok(post(courseUrl + "/cam-ket").param("agree", "true"), tutor);
		assertEquals(1, courseAssignments.findById(assignment.getId()).orElseThrow().getPledgedVersion());
		assertEquals(true, call(post(courseUrl + "/tien-do").param("status0", "SAI"), tutor).getFlashMap().get("error") != null);
		assertEquals(true, call(post(courseUrl + "/tien-do").param("status0", "DONE").param("comp0", "9"), tutor).getFlashMap().get("error") != null);
		ok(post(courseUrl + "/tien-do").param("status0", "DONE").param("comp0", "4").param("status1", "LEARNING").param("review1", "1")
				.param("note1", "Hay nhầm dấu"), tutor);
		String learn = html("/ph/giao-trinh", parent);
		assertEquals(true, learn.contains("Căn bậc hai") && learn.contains("Hay nhầm dấu") && learn.contains("Cần ôn") && learn.contains("33%")
				&& learn.contains("Con làm tốt phần căn bậc hai."), learn.length() + " ký tự");
		page("/admin/giao-trinh/lop/" + assignment.getId(), admin);
		// Phát hành phiên bản mới: lớp giữ bản cũ đến khi admin cập nhật, tiến độ trùng chuyên đề được giữ
		assertEquals(true, call(post("/admin/giao-trinh/" + curId + "/phien-ban").param("title", "Toán 9 ôn thi").param("subject", "Toán").param("grade", "THCS")
				.param("topics", "Căn bậc hai\nHàm số bậc nhất\nHệ phương trình"), admin).getFlashMap().get("error") != null);
		String v2 = ok(post("/admin/giao-trinh/" + curId + "/phien-ban").param("title", "Toán 9 ôn thi").param("subject", "Toán").param("grade", "THCS")
				.param("topics", "Căn bậc hai\nHàm số bậc nhất\nHệ phương trình\nĐường tròn"), admin);
		assertEquals(true, html(v2, admin).contains("Cập nhật lên bản mới"));
		ok(post("/admin/giao-trinh/lop/" + assignment.getId() + "/cap-nhat"), admin);
		var moved = courseAssignments.findByTutorAndActiveTrueOrderByAssignedAtDesc(t).getFirst();
		assertEquals(2, moved.getCurriculum().getVersion());
		assertEquals(null, moved.getPledgedAt());
		assertEquals(true, html("/gs/giao-trinh/" + moved.getId(), tutor).contains("Xác nhận cam kết"));
		assertEquals(true, html("/ph/giao-trinh", parent).contains("Hay nhầm dấu"));
		assertEquals(true, call(post("/gs/giao-trinh/" + moved.getId() + "/tien-do").param("status0", "DONE"), tutor).getFlashMap().get("error") != null);

		// Tạm đình chỉ gia sư khi đang xác minh vi phạm
		var parentAcc = accounts.findByUsername("0900000001").orElseThrow();
		var susTicket = new techcamp.giasu.model.Ticket();
		susTicket.setAuthor(parentAcc); susTicket.setTarget(t.getAccount()); susTicket.setType(TicketType.VIOLATION);
		susTicket.setSubject("Nghi giả danh"); susTicket.setContent("Nghi người khác dạy thay");
		tickets.save(susTicket);
		String susUrl = "/admin/phieu/" + susTicket.getId();
		assertEquals(true, html(susUrl, admin).contains("Tạm đình chỉ gia sư"));
		String susPost = "/admin/gia-su/" + t.getId() + "/dinh-chi";
		assertEquals(true, call(post(susPost).param("reason", " ").param("classes", "keep"), admin).getFlashMap().get("error") != null);
		assertEquals(true, call(post(susPost).param("reason", "Nghi giả danh").param("classes", "khac"), admin).getFlashMap().get("error") != null);
		ok(post(susPost).param("reason", "Nghi giả danh").param("classes", "keep").param("ticket", String.valueOf(susTicket.getId())).param("to", susUrl), admin);
		var suspended = tutors.findById(t.getId()).orElseThrow();
		assertEquals(true, suspended.isSuspended() && !suspended.isListed() && !suspended.isAvailable() && suspended.canKeepTeaching());
		assertEquals(false, html("/gia-su", parent).contains("/gia-su/" + t.getId() + "\""));
		page("/gia-su/" + t.getId(), parent); // phụ huynh có lớp cũ vẫn xem được
		assertEquals(404, call(get("/gia-su/" + t.getId()), other).getResponse().getStatus());
		assertEquals(true, html("/gs", tutor).contains("đang tạm đình chỉ"));
		assertEquals(true, call(post("/gs/san-sang"), tutor).getFlashMap().get("error") != null);
		assertEquals(true, call(post(susPost).param("reason", "Lần hai").param("classes", "keep"), admin).getFlashMap().get("error") != null);
		// Kết luận không vi phạm thì tự gỡ đình chỉ
		ok(post(susUrl + "/chot").param("action", "dismiss").param("reply", "Đã xác minh, không vi phạm."), admin);
		assertEquals(true, tickets.findById(susTicket.getId()).orElseThrow().getStatus() == TicketStatus.DONE);
		assertEquals(false, tutors.findById(t.getId()).orElseThrow().isSuspended());
		// Dừng hẳn: hủy buổi chưa diễn ra, gia sư không tạo buổi mới
		var coming = new techcamp.giasu.model.Lesson();
		coming.setTutor(t); coming.setParent(parentAcc); coming.setStudentName("Bé Đình Chỉ");
		coming.setSubject("Toán"); coming.setType(LessonType.ROUTE); coming.setStatus(LessonStatus.UPCOMING);
		coming.setStartAt(java.time.LocalDateTime.now().plusDays(2)); coming.setMinutes(60); coming.setFee(100000);
		lessons.save(coming);
		ok(post(susPost).param("reason", "Báo cáo nghiêm trọng").param("classes", "stop"), admin);
		assertEquals(LessonStatus.CANCELLED, lessons.findById(coming.getId()).orElseThrow().getStatus());
		assertEquals(true, call(post("/gs/buoi-hoc").param("who", "p:" + parentAcc.getId()).param("subject", "Toán")
				.param("startAt", at(java.time.LocalDateTime.now().plusDays(3))).param("minutes", "60"), tutor).getFlashMap().get("error") != null);
		// Gỡ thủ công
		ok(post("/admin/gia-su/" + t.getId() + "/go-dinh-chi").param("why", "Xác minh xong"), admin);
		assertEquals(false, tutors.findById(t.getId()).orElseThrow().isSuspended());
		var restored = tutors.findById(t.getId()).orElseThrow();
		restored.setAvailable(true); tutors.save(restored);
		lessons.delete(lessons.findById(coming.getId()).orElseThrow());

		// Cảnh báo gia sư chất lượng thấp
		var lowReviews = new java.util.ArrayList<techcamp.giasu.model.Review>();
		for (int i = 0; i < 5; i++) {
			var rv = new techcamp.giasu.model.Review();
			rv.setParent(parentAcc); rv.setTutor(t); rv.setStars(2); rv.setComment("Chưa hài lòng " + i);
			lowReviews.add(reviews.save(rv));
		}
		String quality = html("/admin/chat-luong", admin);
		assertEquals(true, quality.contains(t.getAccount().getFullName()) && quality.contains("Điểm trung bình 2.0/5"));
		assertEquals(true, call(post("/admin/chat-luong/" + t.getId() + "/nhac-nho").param("message", " "), admin).getFlashMap().get("error") != null);
		ok(post("/admin/chat-luong/" + t.getId() + "/nhac-nho").param("message", "Hãy chú ý cách truyền đạt."), admin);
		assertEquals(false, html("/admin/chat-luong", admin).contains("Điểm trung bình 2.0/5"));
		// Hai báo cáo vi phạm trong 30 ngày thì cảnh báo lại; báo cáo đã bác bỏ thì không tính
		var reports = new java.util.ArrayList<techcamp.giasu.model.Ticket>();
		for (int i = 0; i < 2; i++) {
			var rp = new techcamp.giasu.model.Ticket();
			rp.setAuthor(parentAcc); rp.setTarget(t.getAccount()); rp.setType(TicketType.VIOLATION); rp.setSubject("Báo cáo " + i); rp.setContent("Nội dung");
			rp.setDismissed(i == 0);
			reports.add(tickets.save(rp));
		}
		assertEquals(false, html("/admin/chat-luong", admin).contains("báo cáo vi phạm trong 30 ngày (ngưỡng"));
		reports.get(0).setDismissed(false); tickets.save(reports.get(0));
		assertEquals(true, html("/admin/chat-luong", admin).contains("2 báo cáo vi phạm trong 30 ngày (ngưỡng"));
		ok(post("/admin/chat-luong/" + t.getId() + "/bo-qua").param("note", "Đã xem, chưa cần xử lý"), admin);
		assertEquals(false, html("/admin/chat-luong", admin).contains("2 báo cáo vi phạm trong 30 ngày (ngưỡng"));
		page("/admin/cau-hinh", admin);
		reviews.deleteAll(lowReviews); tickets.deleteAll(reports);
		var cleared = tutors.findById(t.getId()).orElseThrow(); cleared.setQualityCheckedAt(null); tutors.save(cleared);

		// Khóa tài khoản thì phiên đang mở bị chặn
		ok(post("/admin/nguoi-dung/" + parentId + "/khoa").param("locked", "true").param("reason", "Thử"), admin);
		assertEquals("/login?locked", call(get("/ph"), parent).getResponse().getRedirectedUrl());
	}

}
