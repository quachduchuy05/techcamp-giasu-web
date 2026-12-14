package techcamp.giasu.service;

import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/** Địa chỉ dùng cho mã QR và link chia sẻ: phải mở được từ điện thoại, không được là localhost. */
@Component
public class PublicUrl {
    private final String configured;

    public PublicUrl(@Value("${app.public-url:}") String configured) {
        this.configured = configured.strip().replaceAll("/+$", "");
    }

    public String of(String path) {
        if (!configured.isEmpty()) return configured + path;
        var url = ServletUriComponentsBuilder.fromCurrentContextPath();
        String host = url.build().getHost();
        if ("localhost".equals(host) || "127.0.0.1".equals(host) || "[::1]".equals(host)) {
            String lan = lanAddress();
            if (lan != null) url.host(lan);
        }
        return url.path(path).toUriString();
    }

    /** IP của card mạng đang đi ra ngoài (chỉ hỏi hệ điều hành, không gửi gói tin nào). */
    private static String lanAddress() {
        try (DatagramSocket socket = new DatagramSocket()) {
            socket.connect(new InetSocketAddress("8.8.8.8", 53));
            InetAddress local = socket.getLocalAddress();
            return local.isAnyLocalAddress() || local.isLoopbackAddress() ? null : local.getHostAddress();
        } catch (Exception e) {
            return null;
        }
    }
}
