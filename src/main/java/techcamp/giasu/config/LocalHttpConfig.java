package techcamp.giasu.config;

import jakarta.servlet.Filter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.net.InetAddress;
import org.apache.catalina.connector.Connector;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.tomcat.servlet.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

/**
 * Khi chạy HTTPS để thử GPS trên điện thoại, mở thêm một cổng HTTP chỉ dành cho chính máy này.
 * Chỉ bật khi có cấu hình app.local-http-port (script chay-https.ps1 đặt).
 */
@Configuration
@ConditionalOnProperty("app.local-http-port")
public class LocalHttpConfig {

    @Bean
    WebServerFactoryCustomizer<TomcatServletWebServerFactory> localHttpConnector(@Value("${app.local-http-port}") int port) {
        return factory -> {
            Connector connector = new Connector("org.apache.coyote.http11.Http11NioProtocol");
            connector.setPort(port);
            // HTTP không mã hóa nên không mở ra mạng
            connector.setProperty("address", InetAddress.getLoopbackAddress().getHostAddress());
            factory.addAdditionalConnectors(connector);
        };
    }

    /**
     * Mở https://localhost thì chuyển sang http://localhost. Cookie "Secure" tạo qua HTTPS sẽ chặn
     * cổng HTTP cùng tên máy ghi phiên đăng nhập, nên trên máy này chỉ dùng một kiểu địa chỉ.
     */
    @Bean
    FilterRegistrationBean<Filter> localhostUsesHttp(@Value("${app.local-http-port}") int port) {
        Filter filter = (request, response, chain) -> {
            HttpServletRequest req = (HttpServletRequest) request;
            if (req.isSecure() && "localhost".equals(req.getServerName()) && "GET".equals(req.getMethod())) {
                String query = req.getQueryString() == null ? "" : "?" + req.getQueryString();
                ((HttpServletResponse) response).sendRedirect("http://localhost:" + port + req.getRequestURI() + query);
                return;
            }
            chain.doFilter(request, response);
        };
        FilterRegistrationBean<Filter> bean = new FilterRegistrationBean<>(filter);
        bean.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return bean;
    }
}
