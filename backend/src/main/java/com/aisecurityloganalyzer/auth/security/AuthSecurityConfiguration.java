package com.aisecurityloganalyzer.auth.security;

import com.aisecurityloganalyzer.auth.application.AccountPrincipal;
import com.aisecurityloganalyzer.auth.repository.UserAccountRepository;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.session.web.http.DefaultCookieSerializer;

@Configuration(proxyBeanMethods = false)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
class AuthSecurityConfiguration {

    private static final Logger LOGGER = LoggerFactory.getLogger(AuthSecurityConfiguration.class);
    private static final String AUTH = "/api/v1/auth";
    private static final String LOGIN = AUTH + "/login";
    static final String LOGOUT = AUTH + "/logout";
    private static final String DOCUMENTS = "/api/v1/knowledge/documents";

    @Bean
    SecurityFilterChain apiSecurity(HttpSecurity http, UserAccountRepository accounts) {
        http
                .requestCache(cache -> cache.disable())
                .addFilterAfter(new SessionAccountFilter(accounts), SecurityContextHolderFilter.class)
                .authorizeHttpRequests(requests -> requests
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.GET, AUTH + "/csrf").permitAll()
                        .requestMatchers(HttpMethod.POST, LOGIN).permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/analysis-policies", "/api/v1/alerts/*/cloud-status").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PATCH, "/api/v1/analysis-policies/1").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, AUTH + "/admin/status").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/v1/demo/batches/*/retry").hasRole("ADMIN")
                        .requestMatchers(AUTH + "/me", "/api/v1/demo/**").hasAnyRole("ADMIN", "ANALYST")
                        .requestMatchers(HttpMethod.GET, DOCUMENTS, DOCUMENTS + "/*", DOCUMENTS + "/*/versions",
                                DOCUMENTS + "/*/versions/*", DOCUMENTS + "/*/versions/*/chunks")
                        .hasAnyRole("ADMIN", "ANALYST")
                        .requestMatchers(HttpMethod.POST, DOCUMENTS, DOCUMENTS + "/*/versions", DOCUMENTS + "/*/withdraw")
                        .hasRole("ADMIN")
                        .requestMatchers(HttpMethod.DELETE, DOCUMENTS + "/*").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/v1/alerts/*/analyses", "/api/v1/analyses/*",
                                "/api/v1/anomalies", "/api/v1/anomalies/*")
                        .hasAnyRole("ADMIN", "ANALYST")
                        .requestMatchers(HttpMethod.POST, "/api/v1/alerts/*/analyses").hasAnyRole("ADMIN", "ANALYST")
                        .requestMatchers(HttpMethod.POST, "/api/v1/knowledge/search").hasAnyRole("ADMIN", "ANALYST")
                        .requestMatchers(HttpMethod.POST, DOCUMENTS + "/*/versions/*/reindex",
                                "/api/v1/knowledge/index-spaces/*/activate").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/v1/knowledge/index-jobs/*",
                                "/api/v1/knowledge/index-spaces").hasRole("ADMIN")
                        .anyRequest().denyAll())
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint((request, response, error) ->
                                response.setStatus(HttpServletResponse.SC_UNAUTHORIZED))
                        .accessDeniedHandler((request, response, error) -> {
                            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
                            boolean signedIn = authentication != null
                                    && authentication.getPrincipal() instanceof AccountPrincipal;
                            boolean signingIn = "POST".equals(request.getMethod()) && LOGIN.equals(request.getServletPath());
                            response.setStatus(signedIn || signingIn
                                    ? HttpServletResponse.SC_FORBIDDEN : HttpServletResponse.SC_UNAUTHORIZED);
                        }))
                .formLogin(login -> login
                        .loginPage(LOGIN)
                        .loginProcessingUrl(LOGIN)
                        .successHandler((request, response, authentication) -> {
                            request.getSession().setAttribute(SessionAccountFilter.SIGNED_IN_AT, System.currentTimeMillis());
                            response.setStatus(HttpServletResponse.SC_NO_CONTENT);
                        })
                        .failureHandler((request, response, error) -> {
                            LOGGER.warn("Authentication failed");
                            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                        }))
                .sessionManagement(session -> session.sessionFixation(fixation -> fixation.changeSessionId()))
                .logout(logout -> logout.logoutUrl(LOGOUT)
                        .logoutSuccessHandler((request, response, authentication) ->
                                response.setStatus(HttpServletResponse.SC_NO_CONTENT)));
        return http.build();
    }

    @Bean
    DefaultCookieSerializer sessionCookie() {
        DefaultCookieSerializer cookie = new DefaultCookieSerializer();
        cookie.setCookieName("SESSION");
        cookie.setCookiePath("/");
        cookie.setUseHttpOnlyCookie(true);
        cookie.setSameSite("Lax");
        return cookie;
    }
}
