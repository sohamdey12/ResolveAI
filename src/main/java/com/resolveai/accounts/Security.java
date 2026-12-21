package com.resolveai.accounts;

import jakarta.servlet.http.*;
import java.util.Locale;
import org.springframework.context.annotation.*;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

@Configuration
public class Security {
  @Bean
  BCryptPasswordEncoder passwords() {
    return new BCryptPasswordEncoder(12);
  }

  @Bean
  UserDetailsService identities(Accounts accounts) {
    return email ->
        accounts
            .findByEmail(email.trim().toLowerCase(Locale.ROOT))
            .map(SessionUser::new)
            .orElseThrow(() -> new UsernameNotFoundException("Invalid account"));
  }

  static void error(HttpServletResponse res, int code, String message) throws java.io.IOException {
    res.setStatus(code);
    res.setContentType("application/json");
    res.getWriter().write("{\"message\":\"" + message + "\"}");
  }

  @Bean
  SecurityFilterChain chain(HttpSecurity http, Accounts accounts) throws Exception {
    return http.authorizeHttpRequests(
            auth ->
                auth.requestMatchers(
                        "/", "/index.html", "/assets/**", "/ready", "/api/csrf", "/error")
                    .permitAll()
                    .requestMatchers("/api/users/**", "/api/audit/**")
                    .hasRole("ADMIN")
                    .requestMatchers("/api/reports/**", "/api/engineers")
                    .hasAnyRole("ADMIN", "ENGINEER")
                    .anyRequest()
                    .authenticated())
        .requestCache(cache -> cache.disable())
        .headers(
            h ->
                h.contentSecurityPolicy(
                    c ->
                        c.policyDirectives(
                            "default-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self'"
                                + " data:; object-src 'none'; frame-ancestors 'none'; base-uri"
                                + " 'none'; form-action 'self'")))
        .exceptionHandling(
            e ->
                e.authenticationEntryPoint((q, r, x) -> error(r, 401, "Please sign in."))
                    .accessDeniedHandler(
                        (q, r, x) ->
                            error(r, 403, "Access denied or expired form. Refresh and try again.")))
        .formLogin(
            f ->
                f.loginProcessingUrl("/api/login")
                    .usernameParameter("email")
                    .successHandler((q, r, a) -> r.setStatus(204))
                    .failureHandler((q, r, x) -> error(r, 401, "Incorrect email or password."))
                    .permitAll())
        .logout(l -> l.logoutUrl("/api/logout").logoutSuccessHandler((q, r, a) -> r.setStatus(204)))
        .addFilterBefore(
            (req, res, next) -> {
              var auth = SecurityContextHolder.getContext().getAuthentication();
              if (auth != null && auth.getPrincipal() instanceof SessionUser user) {
                var current = accounts.findById(user.id);
                if (current.isEmpty()
                    || !current.get().active
                    || current.get().authRevision != user.revision) {
                  var session = ((HttpServletRequest) req).getSession(false);
                  if (session != null) session.invalidate();
                  SecurityContextHolder.clearContext();
                  error((HttpServletResponse) res, 401, "Session expired. Please sign in.");
                  return;
                }
                req.setAttribute("actor", current.get());
              }
              next.doFilter(req, res);
            },
            AuthorizationFilter.class)
        .build();
  }
}

@RestController
class CsrfEndpoint {
  record Token(String token) {}

  @GetMapping("/api/csrf")
  Token csrf(CsrfToken token) {
    return new Token(token.getToken());
  }
}
