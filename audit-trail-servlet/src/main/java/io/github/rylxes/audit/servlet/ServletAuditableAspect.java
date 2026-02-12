package io.github.rylxes.audit.servlet;

import io.github.rylxes.audit.AuditToggle;
import io.github.rylxes.audit.annotation.Auditable;
import io.github.rylxes.audit.model.AuditEvent;
import io.github.rylxes.audit.resolver.CauserResolver;
import io.github.rylxes.audit.service.AuditService;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.expression.EvaluationContext;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.StandardEvaluationContext;

/**
 * AOP aspect for {@link Auditable}-annotated methods in Servlet/MVC
 * applications.
 * Handles standard (non-reactive) return types.
 */
@Aspect
@Slf4j
public class ServletAuditableAspect {

    private final AuditService auditService;
    private final CauserResolver causerResolver;
    private final ExpressionParser spelParser = new SpelExpressionParser();

    public ServletAuditableAspect(AuditService auditService, CauserResolver causerResolver) {
        this.auditService = auditService;
        this.causerResolver = causerResolver;
    }

    @Around("@annotation(auditable)")
    public Object around(ProceedingJoinPoint joinPoint, Auditable auditable) throws Throwable {
        if (!AuditToggle.isEnabled()) {
            return joinPoint.proceed();
        }

        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        long startTime = System.currentTimeMillis();

        Object result = joinPoint.proceed();

        long duration = System.currentTimeMillis() - startTime;

        String entityType = auditable.entityType().isEmpty()
                ? signature.getDeclaringType().getSimpleName()
                : auditable.entityType();

        String entityId = resolveSpelExpression(auditable.entityIdExpression(), signature,
                joinPoint.getArgs(), result);

        String description = auditable.description().isEmpty()
                ? entityType + " was " + auditable.action().name().toLowerCase()
                : auditable.description().replace(":action", auditable.action().name().toLowerCase());

        AuditEvent.AuditEventBuilder builder = AuditEvent.builder()
                .action(auditable.action())
                .description(description)
                .subjectType(entityType)
                .subjectId(entityId)
                .logName(auditable.logName())
                .duration(duration);

        if (causerResolver != null) {
            builder.causerId(causerResolver.getCauserId());
            builder.causerName(causerResolver.getCauserName());
            builder.causerType(causerResolver.getCauserType());
        }

        auditService.recordSync(builder.build());

        return result;
    }

    private String resolveSpelExpression(String expression, MethodSignature signature,
            Object[] args, Object result) {
        if (expression == null || expression.isEmpty())
            return null;
        try {
            EvaluationContext context = new StandardEvaluationContext();
            String[] paramNames = signature.getParameterNames();
            if (paramNames != null) {
                for (int i = 0; i < paramNames.length; i++) {
                    ((StandardEvaluationContext) context).setVariable(paramNames[i], args[i]);
                }
            }
            if (result != null) {
                ((StandardEvaluationContext) context).setVariable("result", result);
            }
            Object value = spelParser.parseExpression(expression).getValue(context);
            return value != null ? value.toString() : null;
        } catch (Exception e) {
            log.debug("Failed to evaluate SpEL expression '{}': {}", expression, e.getMessage());
            return null;
        }
    }
}
