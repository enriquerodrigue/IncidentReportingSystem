package com.incidents.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Set;

/**
 * Runs after the JWT filter. A user still on the temporary password an admin gave them can only
 * read who they are and change their password; every other API call gets 403 until they do.
 * (The frontend sends them to the change-password page; this makes sure the API agrees.)
 */
@Component
public class PasswordChangeRequiredFilter extends OncePerRequestFilter {

    public static final String AUTHORITY = "PASSWORD_CHANGE_REQUIRED";

    private static final Set<String> ALLOWED = Set.of("/api/auth/me", "/api/auth/change-password");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        boolean mustChange = auth != null && auth.getAuthorities().stream().anyMatch(a -> AUTHORITY.equals(a.getAuthority()));
        String path = request.getRequestURI();

        if (mustChange && path.startsWith("/api/") && !ALLOWED.contains(path)) {
            response.setStatus(HttpStatus.FORBIDDEN.value());
            response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
            response.getWriter().write("""
                    {"status":403,"title":"Forbidden","code":"PASSWORD_CHANGE_REQUIRED",\
                    "detail":"Change your temporary password before continuing."}""");
            return;
        }
        chain.doFilter(request, response);
    }
}
