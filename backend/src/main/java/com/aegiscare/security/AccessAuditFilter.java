package com.aegiscare.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.io.IOException;
import java.util.Map;

// The journal sees route templates only. Never log a query, body, contact, code or token.
public final class AccessAuditFilter extends OncePerRequestFilter {
    private final AuditTrail audit;

    public AccessAuditFilter(AuditTrail audit) { this.audit = audit; }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return request.getMethod().equals("OPTIONS") || request.getRequestURI().equals("/api/v1/system/health")
                || !request.getRequestURI().startsWith("/api/v1/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        Jwt jwt = auth != null && auth.getPrincipal() instanceof Jwt token ? token : null;
        String actor = jwt == null ? null : jwt.getClaimAsString("userId");
        String site = jwt == null ? null : jwt.getClaimAsString("hospitalId");
        var buffer = new ContentCachingResponseWrapper(response);
        boolean returned = false;
        try {
            chain.doFilter(request, buffer);
            returned = true;
        } finally {
            Object route = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
            String label = route == null ? "unmatched" : route.toString();
            Object vars = request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
            String ref = vars instanceof Map<?, ?> values && values.get("id") instanceof String id
                    && id.matches("[a-fA-F0-9-]{36}") ? id : null;
            String method = switch (request.getMethod()) {
                case "GET", "POST", "PATCH", "DELETE", "PUT" -> request.getMethod();
                default -> "OTHER";
            };
            audit.add(actor, site, method + " " + label, ref, returned ? Integer.toString(buffer.getStatus()) : "ERROR");
        }
        buffer.copyBodyToResponse();
    }
}
