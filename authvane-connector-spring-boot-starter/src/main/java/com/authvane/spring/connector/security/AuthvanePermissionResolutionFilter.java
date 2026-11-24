package com.authvane.spring.connector.security;

import com.authvane.spring.connector.permission.PermissionResolutionUnavailableException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpStatus;
import org.springframework.web.filter.OncePerRequestFilter;

public class AuthvanePermissionResolutionFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        try {
            filterChain.doFilter(request, response);
        } catch (Throwable t) {
            if (isPermissionResolutionUnavailable(t)) {
                if (!response.isCommitted()) {
                    ProblemResponseWriter.write(response, HttpStatus.SERVICE_UNAVAILABLE, "authvane_unavailable");
                    return;
                }
            }
            if (t instanceof ServletException se) {
                throw se;
            }
            if (t instanceof IOException ioe) {
                throw ioe;
            }
            if (t instanceof RuntimeException re) {
                throw re;
            }
            throw new ServletException(t);
        }
    }

    private boolean isPermissionResolutionUnavailable(Throwable t) {
        Throwable current = t;
        int depth = 0;
        while (current != null && depth < 10) {
            if (current instanceof PermissionResolutionUnavailableException) {
                return true;
            }
            current = current.getCause();
            depth++;
        }
        return false;
    }
}
