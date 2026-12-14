package techcamp.giasu;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import techcamp.giasu.service.WebPush;

class WebPushTest {

	/** Ví dụ chuẩn ở mục 5 của RFC 8291: cùng đầu vào phải ra đúng từng byte. */
	@Test
	void encryptsLikeTheStandardExample() throws Exception {
		var server = WebPush.keyPair(WebPush.decode("yfWPiYE-n46HLnH0KqZOF1fJJU3MYrct3AELtAQ-oRw"),
				WebPush.decode("BP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A8"));
		byte[] body = WebPush.encrypt("When I grow up, I want to be a watermelon".getBytes(),
				WebPush.decode("BCVxsr7N_eNgVRqvHtD0zTZsEc6-VV-JvLexhqUzORcxaOzi6-AYWXvTBHm4bjyPjs7Vd8pZGH6SRpkNtoIAiw4"),
				WebPush.decode("BTBZMqHH6r4Tts7J_aSIgg"), server, WebPush.decode("DGv6ra1nlYgDCS1FRnbzlw"));
		assertEquals("DGv6ra1nlYgDCS1FRnbzlwAAEABBBP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A_"
				+ "yl95bQpu6cVPTpK4Mqgkf1CXztLVBSt2Ks3oZwbuwXPXLWyouBWLVWGNWQexSgSxsj_Qulcy4a-fN", WebPush.encode(body));
	}

}
