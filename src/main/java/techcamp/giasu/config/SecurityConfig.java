package techcamp.giasu.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.springframework.context.annotation.Bean;
import techcamp.giasu.service.Core;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.SavedRequestAwareAuthenticationSuccessHandler;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationFailureHandler;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import techcamp.giasu.model.Account;
import techcamp.giasu.repo.Repos.Accounts;

@Configuration
public class SecurityConfig implements WebMvcConfigurer {
    private final Accounts accounts;
    /** Đã đúng mật khẩu nhưng chưa nhập mã 6 số. */
    public static final String OTP_PENDING = "otp.pending";

    public SecurityConfig(Accounts accounts) { this.accounts = accounts; }

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http, LoginGuard guard) throws Exception {
        var success = new SavedRequestAwareAuthenticationSuccessHandler();
        var failure = new SimpleUrlAuthenticationFailureHandler("/login?error");
        // đang bị khóa thì dừng ngay, không kiểm tra mật khẩu
        OncePerRequestFilter limit = new OncePerRequestFilter() {
            @Override
            protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
                    throws ServletException, IOException {
                if ("POST".equals(req.getMethod()) && (req.getContextPath() + "/login").equals(req.getRequestURI())
                        && guard.blocked(req.getParameter("username"), req.getRemoteAddr())) {
                    res.sendRedirect(req.getContextPath() + "/login?wait");
                    return;
                }
                chain.doFilter(req, res);
            }
        };
        return http
                .addFilterBefore(limit, UsernamePasswordAuthenticationFilter.class)
                // mã CSRF lưu trong cookie thay vì trong phiên: khách xem trang đăng nhập không còn tạo phiên trong cơ sở dữ liệu
                .csrf(c -> c.csrfTokenRepository(csrfCookies()))
                .authorizeHttpRequests(a -> a
                        .requestMatchers("/", "/quet", "/login", "/dang-ky", "/quen-mat-khau", "/css/**", "/js/**", "/sw.js", "/manifest.webmanifest", "/error", "/gia-su/**", "/phap-ly/**",
                                "/tro-giup", "/anh/**", "/qr/ho-so/**").permitAll()
                        .requestMatchers("/ph/**").hasRole("PARENT")
                        .requestMatchers("/gs/**").hasRole("TUTOR")
                        // Theo ma trận phân quyền: chỉ super admin được quản trị hệ thống và áp chế tài
                        .requestMatchers("/admin/quan-tri-vien/**", "/admin/nhat-ky/**", "/admin/thong-ke", "/admin/phap-ly/**", "/admin/cau-hinh/**", "/admin/thong-bao/**",
                                "/admin/nguoi-dung/xuat-csv", "/admin/bao-cao/**", "/admin/cau-hoi/**", "/admin/nguoi-dung/*/khoa", "/admin/nguoi-dung/*/che-tai",
                                "/admin/nguoi-dung/*/hang").hasAuthority("ADM_SUPER")
                        .requestMatchers(HttpMethod.POST, "/admin/danh-muc/**").hasAuthority("ADM_SUPER")
                        .requestMatchers("/admin/danh-muc/**").hasAnyAuthority("ADM_SUPER", "ADM_SUPPORT")
                        .requestMatchers("/admin/duyet/**", "/admin/lich-moi-gap/**", "/admin/thay-doi-ho-so/**").hasAnyAuthority("ADM_SUPER", "ADM_REVIEWER")
                        .requestMatchers("/admin/nguoi-dung/**", "/admin/lop/**", "/admin/yeu-cau/**", "/admin/buoi-hoc/**",
                                "/admin/giao-trinh/**", "/admin/gia-su/**", "/admin/chat-luong/**", "/admin/phieu/**", "/admin/tranh-chap/**", "/admin/danh-gia/**", "/admin/yeu-cau-xoa/**").hasAnyAuthority("ADM_SUPER", "ADM_SUPPORT")
                        .requestMatchers("/admin/**").hasRole("ADMIN")
                        .anyRequest().authenticated())
                .formLogin(f -> f.loginPage("/login")
                        .successHandler((req, res, auth) -> {
                            guard.succeeded(req.getParameter("username"), req.getRemoteAddr());
                            boolean isAdmin = auth.getAuthorities().stream().anyMatch(x -> "ROLE_ADMIN".equals(x.getAuthority()));
                            req.getSession().setMaxInactiveInterval(isAdmin ? 30 * 60 : 14 * 24 * 3600);
                            if (isAdmin && accounts.findByUsername(auth.getName()).map(a -> a.getTotpSecret() != null).orElse(false))
                                req.getSession().setAttribute(OTP_PENDING, true);
                            // bấm "Tìm gia sư" khi chưa đăng nhập: phụ huynh đăng nhập xong vào thẳng trang quét

                            var ses = req.getSession();

                            if (ses.getAttribute("QUET_SAU_DANG_NHAP") != null) {

                                ses.removeAttribute("QUET_SAU_DANG_NHAP");

                                boolean parent = auth.getAuthorities().stream().anyMatch(x -> "ROLE_PARENT".equals(x.getAuthority()));

                                if (parent) { res.sendRedirect(req.getContextPath() + "/ph/quet"); return; }

                            }

                            Object saved = ses.getAttribute("SPRING_SECURITY_SAVED_REQUEST");
                            if (saved instanceof org.springframework.security.web.savedrequest.SavedRequest request) {
                                String path = java.net.URI.create(request.getRedirectUrl()).getPath().substring(req.getContextPath().length());
                                boolean parent = auth.getAuthorities().stream().anyMatch(x -> "ROLE_PARENT".equals(x.getAuthority()));
                                boolean tutor = auth.getAuthorities().stream().anyMatch(x -> "ROLE_TUTOR".equals(x.getAuthority()));
                                if ((path.startsWith("/ph/") && !parent) || (path.startsWith("/gs/") && !tutor)
                                        || (path.startsWith("/admin") && !isAdmin)) {
                                    ses.removeAttribute("SPRING_SECURITY_SAVED_REQUEST");
                                    res.sendRedirect(req.getContextPath() + "/"); return;
                                }
                            }
                            success.onAuthenticationSuccess(req, res, auth);
                        })
                        .failureHandler((req, res, ex) -> {
                            guard.failed(req.getParameter("username"), req.getRemoteAddr());
                            failure.onAuthenticationFailure(req, res, ex);
                        })
                        .permitAll())
                .logout(l -> l.logoutSuccessUrl("/login?logout"))
                .build();
    }

    /** Tệp tĩnh không cần đăng nhập: bỏ qua lớp bảo mật để không tra phiên trong cơ sở dữ liệu và không bị ép "no-store". */
    @Bean
    org.springframework.security.config.annotation.web.configuration.WebSecurityCustomizer staticFiles() {
        return web -> web.ignoring().requestMatchers("/css/**", "/js/**", "/sw.js", "/manifest.webmanifest");
    }

    private static org.springframework.security.web.csrf.CookieCsrfTokenRepository csrfCookies() {
        var repo = new org.springframework.security.web.csrf.CookieCsrfTokenRepository();
        repo.setCookieCustomizer(c -> c.httpOnly(true).sameSite("Lax"));
        return repo;
    }

    @Bean
    PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(); }

    @Bean
    UserDetailsService userDetailsService() {
        return username -> accounts.findByUsername(username.replaceAll("\\s", ""))
                .map(SecurityConfig::toUser)
                .orElseThrow(() -> new UsernameNotFoundException(username));
    }

    public static UserDetails toUser(Account a) {
        return User.withUsername(a.getUsername()).password(a.getPassword())
                .disabled(a.isLocked()).authorities(authorities(a)).build();
    }

    static List<GrantedAuthority> authorities(Account a) {
        List<GrantedAuthority> list = new ArrayList<>();
        list.add(new SimpleGrantedAuthority("ROLE_" + a.getRole()));
        if (a.getAdminRole() != null) list.add(new SimpleGrantedAuthority("ADM_" + a.getAdminRole()));
        return list;
    }

    /** Tài khoản bị khóa hoặc đổi quyền thì phiên đang mở bị đăng xuất ngay. */
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new HandlerInterceptor() {
            @Override
            public boolean preHandle(HttpServletRequest req, HttpServletResponse res, Object handler) throws Exception {
                var auth = SecurityContextHolder.getContext().getAuthentication();
                if (auth == null || !(auth.getPrincipal() instanceof UserDetails)) return true;
                Account a = Core.perRequest("core.me:" + auth.getName(), () -> accounts.findByUsername(auth.getName()).orElse(null));
                if (a != null && !a.isLocked() && auth.getAuthorities().containsAll(authorities(a))) {
                    String path = req.getRequestURI().substring(req.getContextPath().length());
                    var session = req.getSession(false);
                    if (session != null && session.getAttribute(OTP_PENDING) != null && !"/xac-thuc".equals(path)) {
                        res.sendRedirect(req.getContextPath() + "/xac-thuc");
                        return false;
                    }
                    return true;
                }
                SecurityContextHolder.clearContext();
                if (req.getSession(false) != null) req.getSession(false).invalidate();
                res.sendRedirect(req.getContextPath() + "/login?locked");
                return false;
            }
        }).excludePathPatterns("/css/**", "/js/**", "/sw.js", "/manifest.webmanifest", "/error");
    }
}
