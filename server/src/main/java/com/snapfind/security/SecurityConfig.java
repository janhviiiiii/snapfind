package com.snapfind.security;

import com.snapfind.config.AppSettings;
import com.snapfind.store.Arrivals;
import com.snapfind.store.Keeper;
import com.snapfind.web.Refusal;
import jakarta.servlet.DispatcherType;
import java.time.Duration;
import java.util.List;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.Ordered;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.header.HeaderWriterFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import org.springframework.session.web.http.CookieSerializer;
import org.springframework.session.web.http.DefaultCookieSerializer;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;

/** The rules for accounts mode. Everything under /api needs a login unless it's listed here. */
@Configuration
@EnableWebSecurity
@Profile("accounts")
class SecurityConfig {
    /** Scripts only from SnapFind itself. Styles may be inline, because the animations set them. */
    private static final String CONTENT = "default-src 'none'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data: blob:; "
            + "font-src 'self'; connect-src 'self'; manifest-src 'self'; worker-src 'self'; base-uri 'none'; form-action 'self'; frame-ancestors 'none'";

    @Bean
    SecurityContextRepository contexts() {
        return new HttpSessionSecurityContextRepository();
    }

    /** The login cookie can't be read by scripts, sent by other websites, or sent without encryption. Set here so no setting can weaken it. */
    @Bean
    CookieSerializer loginCookie() {
        DefaultCookieSerializer c = new DefaultCookieSerializer();
        c.setCookieName("snapfind");
        c.setCookiePath("/");
        c.setUseHttpOnlyCookie(true);
        c.setUseSecureCookie(true);
        c.setSameSite("Strict");
        c.setCookieMaxAge((int) Duration.ofDays(14).toSeconds());
        return c;
    }

    @Bean
    SecurityFilterChain rules(HttpSecurity http, SecurityContextRepository contexts, SessionRule rule, AppSettings settings, Arrivals arrivals, Keeper keeper) throws Exception {
        return http
                .authorizeHttpRequests(a -> a
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/status").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/demo", "/api/account/sign-up", "/api/account/sign-in", "/api/account/recover").permitAll()
                        .requestMatchers("/api", "/api/**").authenticated()
                        .requestMatchers(HttpMethod.GET, "/**").permitAll() // the app's own pages, which hold nobody's data
                        .requestMatchers(HttpMethod.HEAD, "/**").permitAll()
                        .anyRequest().denyAll())
                .addFilterAfter(new Gate(settings), HeaderWriterFilter.class)
                .addFilterBefore(new SessionCheck(rule), AnonymousAuthenticationFilter.class)
                .addFilterAfter(new DemoView(), SessionCheck.class) // once the login itself has been checked
                .addFilterAfter(new LibraryReady(arrivals, keeper), DemoView.class)
                .securityContext(c -> c.securityContextRepository(contexts))
                .csrf(AbstractHttpConfigurer::disable) // Gate does this job, with a header other sites can't send
                .cors(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .exceptionHandling(e -> e
                        .authenticationEntryPoint((req, res, ex) -> Refusal.send(res, 401, "Log in to see this"))
                        .accessDeniedHandler((req, res, ex) -> Refusal.send(res, 403, "That isn't allowed")))
                .headers(h -> h
                        .contentSecurityPolicy(c -> c.policyDirectives(CONTENT))
                        .frameOptions(f -> f.deny())
                        .referrerPolicy(r -> r.policy(ReferrerPolicy.NO_REFERRER))
                        .permissionsPolicyHeader(p -> p.policy("camera=(), geolocation=(), payment=(), usb=(), microphone=(self)"))
                        .httpStrictTransportSecurity(s -> s.includeSubDomains(false).maxAgeInSeconds(Duration.ofDays(365).toSeconds())))
                .build();
    }

    /** Lets the Android app ask what kind of server this is, so it can explain itself. It gets no further. */
    @Bean
    FilterRegistrationBean<CorsFilter> statusForPhoneApps(AppSettings settings) {
        CorsConfiguration c = new CorsConfiguration();
        c.setAllowedOrigins(settings.allowedOrigins());
        c.setAllowedMethods(List.of("GET"));
        c.setAllowedHeaders(List.of("X-SnapFind", "Authorization"));
        c.setAllowCredentials(false);
        var source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/status", c);
        var bean = new FilterRegistrationBean<>(new CorsFilter(source));
        bean.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return bean;
    }
}
