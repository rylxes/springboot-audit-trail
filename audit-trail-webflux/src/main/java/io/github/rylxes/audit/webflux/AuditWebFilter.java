package io.github.rylxes.audit.webflux;

import io.github.rylxes.audit.AuditToggle;
import io.github.rylxes.audit.model.AuditAction;
import io.github.rylxes.audit.model.AuditEvent;
import io.github.rylxes.audit.resolver.CauserResolver;
import io.github.rylxes.audit.service.AuditService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * WebFlux {@link WebFilter} that automatically logs HTTP requests.
 */
@Slf4j
public class AuditWebFilter implements WebFilter {

    private final AuditService auditService;
    private final CauserResolver causerResolver;
    private final List<Pattern> includePatterns;
    private final List<Pattern> excludePatterns;

    public AuditWebFilter(AuditService auditService, CauserResolver causerResolver,
            List<String> includePatterns, List<String> excludePatterns) {
        this.auditService = auditService;
        this.causerResolver = causerResolver;
        this.includePatterns = toPatterns(includePatterns);
        this.excludePatterns = toPatterns(excludePatterns);
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        if (!AuditToggle.isEnabled()) {
            return chain.filter(exchange);
        }

        String path = exchange.getRequest().getURI().getPath();

        if (!shouldAudit(path)) {
            return chain.filter(exchange);
        }

        long startTime = System.currentTimeMillis();

        return chain.filter(exchange)
                .doFinally(signal -> {
                    long duration = System.currentTimeMillis() - startTime;
                    recordHttpAuditEvent(exchange, duration);
                });
    }

    private void recordHttpAuditEvent(ServerWebExchange exchange, long duration) {
        ServerHttpRequest request = exchange.getRequest();
        ServerHttpResponse response = exchange.getResponse();

        String ipAddress = request.getRemoteAddress() != null
                ? request.getRemoteAddress().getAddress().getHostAddress()
                : null;

        String userAgent = request.getHeaders().getFirst("User-Agent");

        Integer statusCode = response.getStatusCode() != null
                ? response.getStatusCode().value()
                : null;

        AuditEvent.AuditEventBuilder builder = AuditEvent.builder()
                .action(AuditAction.READ)
                .description("HTTP " + request.getMethod() + " " + request.getURI().getPath())
                .httpMethod(request.getMethod().name())
                .httpUri(request.getURI().getPath())
                .httpStatus(statusCode)
                .ipAddress(ipAddress)
                .userAgent(userAgent)
                .duration(duration)
                .logName("http");

        // Resolve causer
        if (causerResolver != null) {
            builder.causerId(causerResolver.getCauserId());
            builder.causerName(causerResolver.getCauserName());
            builder.causerType(causerResolver.getCauserType());
        }

        auditService.recordSync(builder.build());
    }

    private boolean shouldAudit(String path) {
        // If exclude patterns match, skip
        for (Pattern pattern : excludePatterns) {
            if (pattern.matcher(path).matches()) {
                return false;
            }
        }

        // If include patterns are empty, audit everything
        if (includePatterns.isEmpty()) {
            return true;
        }

        // Check if any include pattern matches
        for (Pattern pattern : includePatterns) {
            if (pattern.matcher(path).matches()) {
                return true;
            }
        }

        return false;
    }

    private static List<Pattern> toPatterns(List<String> globs) {
        if (globs == null || globs.isEmpty())
            return List.of();
        return globs.stream()
                .map(AuditWebFilter::globToRegex)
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
                        if (i + 1 < glob.length() && glob.charAt(i + 1) == '/') {
                            i++; // skip the trailing /
                        }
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
                case '/':
                    regex.append("/");
                    break;
                default:
                    regex.append(c);
            }
        }
        regex.append("$");
        return regex.toString();
    }
}
