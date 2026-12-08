package com.aisecurityloganalyzer.auth.security;

import com.aisecurityloganalyzer.auth.application.AccountPrincipal;
import com.aisecurityloganalyzer.auth.repository.UserAccountRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;

final class SessionAccountFilter extends OncePerRequestFilter {

    static final String SIGNED_IN_AT = SessionAccountFilter.class.getName() + ".signedInAt";
    private static final long ABSOLUTE_TIMEOUT = Duration.ofHours(8).toMillis();

    private final UserAccountRepository accounts;

    SessionAccountFilter(UserAccountRepository accounts) {
        this.accounts = accounts;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof AccountPrincipal account) {
            HttpSession session = request.getSession(false);
            if (!isCurrent(session, account)) {
                SecurityContextHolder.clearContext();
                if (session != null) {
                    session.invalidate();
                }
            }
        }

        if ("POST".equals(request.getMethod()) && AuthSecurityConfiguration.LOGOUT.equals(request.getServletPath())
                && SecurityContextHolder.getContext().getAuthentication() == null) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            return;
        }
        chain.doFilter(request, response);
    }

    private boolean isCurrent(HttpSession session, AccountPrincipal account) {
        return session != null && session.getAttribute(SIGNED_IN_AT) instanceof Long signedInAt
                && System.currentTimeMillis() - signedInAt < ABSOLUTE_TIMEOUT
                && accounts.isSessionCurrent(account.id(), account.version());
    }
}
