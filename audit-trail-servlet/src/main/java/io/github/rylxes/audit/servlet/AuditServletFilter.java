package io.github.rylxes.audit.servlet;

import io.github.rylxes.audit.AuditToggle;
import io.github.rylxes.audit.model.AuditAction;
import io.github.rylxes.audit.model.AuditEvent;
import io.github.rylxes.audit.resolver.CauserResolver;
import io.github.rylxes.audit.service.AuditService;
import jakarta.servlet.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Servlet {@link Filter} that automatically logs HTTP requests for Spring MVC
 * applications.
 */
@Slf4j
public class AuditServletFilter implements Filter {

    private final AuditService auditService;
    private final CauserResolver causerResolver;
    private final List<Pattern> includePatterns;
    private final List<Pattern> excludePatterns;

    public AuditServletFilter(AuditService auditService, CauserResolver causerResolver,
            List<String> includePatterns, List<String> excludePatterns) {
        this.auditService = auditService;
        this.causerResolver = causerResolver;
        this.includePatterns = toPatterns(includePatterns);
        this.excludePatterns = toPatterns(excludePatterns);
    }

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {

        if (!AuditToggle.isEnabled() || !(request instanceof HttpServletRequest httpRequest)
                || !(response instanceof HttpServletResponse httpResponse)) {
            chain.doFilter(request, response);
            return;
        }

        String path = httpRequest.getRequestURI();
        if (!shouldAudit(path)) {
            chain.doFilter(request, response);
            return;
        }

        long startTime = System.currentTimeMillis();

        try {
            chain.doFilter(request, response);
        } finally {
            long duration = System.currentTimeMillis() - startTime;
            recordHttpAuditEvent(httpRequest, httpResponse, duration);
        }
    }

    private void recordHttpAuditEvent(HttpServletRequest request, HttpServletResponse response, long duration) {
        try {
            AuditEvent.AuditEventBuilder builder = AuditEvent.builder()
                    .action(AuditAction.READ)
                    .description("HTTP " + request.getMethod() + " " + request.getRequestURI())
                    .httpMethod(request.getMethod())
                    .httpUri(request.getRequestURI())
                    .httpStatus(response.getStatus())
                    .ipAddress(request.getRemoteAddr())
                    .userAgent(request.getHeader("User-Agent"))
                    .duration(duration)
                    .logName("http");

            if (causerResolver != null) {
                builder.causerId(causerResolver.getCauserId());
                builder.causerName(causerResolver.getCauserName());
                builder.causerType(causerResolver.getCauserType());
            }

            auditService.recordSync(builder.build());
        } catch (Exception e) {
            log.warn("Failed to record HTTP audit event: {}", e.getMessage());
        }
    }

    private boolean shouldAudit(String path) {
        for (Pattern pattern : excludePatterns) {
            if (pattern.matcher(path).matches())
                return false;
        }
        if (includePatterns.isEmpty())
            return true;
        for (Pattern pattern : includePatterns) {
            if (pattern.matcher(path).matches())
                return true;
        }
        return false;
    }

    private static List<Pattern> toPatterns(List<String> globs) {
        if (globs == null || globs.isEmpty())
            return List.of();
        return globs.stream()
                .map(AuditServletFilter::globToRegex)
                .map(Pattern::compile)
                .collect(Collectors.toList());
    }

    static String globToRegex(String glob) {
        StringBuilder regex = new StringBuilder("^");
        for (int i = 0; i < glob.length(); i++) {
            char c = glob.charAt(i);
            switch (c) {
                case '*':
                    if (i + 1 < glob.length() && glob.charAt(i + 1) == '*') {
                        regex.append(".*");
                        i++;
                        if (i + 1 < glob.length() && glob.charAt(i + 1) == '/')
                            i++;
                    } else {
                        regex.append("[^/]*");
                    }
                    break;
                case '?':
                    regex.append("[^/]");
                    break;
                case '.':
                    regex.append("\\.");
                    break;
                default:
                    regex.append(c);
            }
        }
        regex.append("$");
        return regex.toString();
    }
}
