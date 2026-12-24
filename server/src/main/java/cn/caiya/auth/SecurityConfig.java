package cn.caiya.auth;

import jakarta.servlet.http.*;
import java.io.IOException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.*;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.csrf.*;

@Configuration
public class SecurityConfig {
  @Bean
  org.springframework.security.core.session.SessionRegistry sessionRegistry() {
    return new org.springframework.security.core.session.SessionRegistryImpl();
  }

  @Bean
  org.springframework.security.web.session.HttpSessionEventPublisher sessionEvents() {
    return new org.springframework.security.web.session.HttpSessionEventPublisher();
  }

  @Bean
  PasswordEncoder passwordEncoder() {
    return new BCryptPasswordEncoder(12);
  }

  @Bean
  UserDetailsService users(AuthMapper mapper) {
    return name -> {
      var u = mapper.find(name);
      if (u == null) throw new UsernameNotFoundException("账号或密码错误");
      return new AdminPrincipal(u);
    };
  }

  @Bean
  @org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(
      name = "app.recovery-mode", havingValue = "false", matchIfMissing = true)
  ApplicationRunner initialize(
      AuthMapper mapper,
      PasswordEncoder encoder,
      @Value("${app.admin-username}") String username,
      @Value("${app.admin-password}") String password) {
    return args -> {
      if (mapper.count() == 0) {
        if (password.length() < 10
            || password.length() > 72
            || password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72)
          throw new IllegalStateException("首次启动必须设置 10–72 位且 UTF-8 编码不超过 72 字节的 ADMIN_PASSWORD");
        mapper.create(username, encoder.encode(password));
      }
    };
  }

  @Bean
  SecurityFilterChain security(
      HttpSecurity http,
      AuthMapper mapper,
      org.springframework.security.core.session.SessionRegistry registry,
      LoginProtection protection,
      CaptchaService captcha,
      com.fasterxml.jackson.databind.ObjectMapper json,
      @Value("${app.login.captcha-always-required:true}") boolean captchaAlwaysRequired,
      @Value("${app.login.trust-forwarded-headers:false}") boolean trustForwardedHeaders)
      throws Exception {
    var csrf = new HttpSessionCsrfTokenRepository();
    csrf.setHeaderName("X-CSRF-TOKEN");
    http.csrf(c -> c.csrfTokenRepository(csrf))
        .authorizeHttpRequests(
            a ->
                a.requestMatchers(
                        "/api/public/**",
                        "/api/auth/csrf",
                        "/api/auth/captcha",
                        "/api/auth/login",
                        "/error")
                    .permitAll()
                    .anyRequest()
                    .hasRole("ADMIN"))
        .requestCache(c -> c.disable())
        .sessionManagement(
            s ->
                s.maximumSessions(5)
                    .sessionRegistry(registry)
                    .expiredSessionStrategy(e -> jsonError(e.getResponse(), 401, "会话已失效，请重新登录")))
        .formLogin(
            f ->
                f.loginProcessingUrl("/api/auth/login")
                    .successHandler(
                        (req, res, auth) -> {
                          protection.succeeded(auth.getName());
                          captcha.clear(req.getSession(false));
                          mapper.login(auth.getName());
                          res.setContentType("application/json;charset=UTF-8");
                          res.setHeader("Cache-Control", "no-store");
                          res.getWriter().write("{\"authenticated\":true}");
                        })
                    .failureHandler(
                        (req, res, e) -> {
                          String source = LoginProtectionFilter.source(req, trustForwardedHeaders);
                          String username = LoginProtectionFilter.username(req);
                          protection.failed(username, source);
                          var state = protection.account(username);
                          int retry = protection.retryAfter(state);
                          LoginProtectionFilter.error(
                              json,
                              res,
                              retry > 0 ? 429 : 401,
                              retry > 0 ? "登录尝试过于频繁，请稍后再试" : "账号或密码错误",
                              protection.captchaRequired(state, source),
                              retry);
                        }))
        .logout(
            l ->
                l.logoutUrl("/api/auth/logout")
                    .logoutSuccessHandler((req, res, auth) -> res.setStatus(204)))
        .exceptionHandling(
            e ->
                e.authenticationEntryPoint((req, res, x) -> jsonError(res, 401, "请先登录"))
                    .accessDeniedHandler(
                        (req, res, x) -> jsonError(res, 403, "权限不足或安全令牌已失效，请刷新页面")))
        .headers(
            h ->
                h.contentSecurityPolicy(
                        c -> c.policyDirectives("default-src 'none'; frame-ancestors 'none'"))
                    // Cache policy is owned by CachePolicyFilter (public reads are cacheable, the
                    // rest stays no-store).
                    .cacheControl(c -> c.disable()))
        .addFilterBefore(
            new LoginProtectionFilter(
                protection, captcha, json, captchaAlwaysRequired, trustForwardedHeaders),
            UsernamePasswordAuthenticationFilter.class)
        .addFilterBefore(
            new ActiveAccountFilter(mapper),
            org.springframework.security.web.access.intercept.AuthorizationFilter.class);
    return http.build();
  }

  static void jsonError(HttpServletResponse res, int status, String message) throws IOException {
    res.setStatus(status);
    res.setContentType("application/json;charset=UTF-8");
    res.getWriter().write("{\"message\":\"" + message + "\"}");
  }
}
