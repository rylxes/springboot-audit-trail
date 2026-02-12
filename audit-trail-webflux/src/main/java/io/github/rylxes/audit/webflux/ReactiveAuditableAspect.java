package io.github.rylxes.audit.webflux;

import io.github.rylxes.audit.AuditToggle;
import io.github.rylxes.audit.annotation.Auditable;
import io.github.rylxes.audit.model.AuditEvent;
import io.github.rylxes.audit.service.AuditService;
import io.github.rylxes.audit.resolver.CauserResolver;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.expression.EvaluationContext;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.StandardEvaluationContext;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * AOP aspect for {@link Auditable}-annotated methods returning {@code Mono} or
 * {@code Flux}.
 */
@Aspect
@Slf4j
public class ReactiveAuditableAspect {

    private final AuditService auditService;
    private final CauserResolver causerResolver;
    private final ExpressionParser spelParser = new SpelExpressionParser();

    public ReactiveAuditableAspect(AuditService auditService, CauserResolver causerResolver) {
        this.auditService = auditService;
        this.causerResolver = causerResolver;
    }

    @Around("@annotation(auditable)")
    public Object around(ProceedingJoinPoint joinPoint, Auditable auditable) throws Throwable {
        if (!AuditToggle.isEnabled()) {
            return joinPoint.proceed();
        }

        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        Class<?> returnType = signature.getReturnType();
        long startTime = System.currentTimeMillis();

        if (Mono.class.isAssignableFrom(returnType)) {
            return handleMono(joinPoint, auditable, signature, startTime);
        } else if (Flux.class.isAssignableFrom(returnType)) {
            return handleFlux(joinPoint, auditable, signature, startTime);
        } else {
            // Non-reactive method — shouldn't normally hit this in WebFlux module
            Object result = joinPoint.proceed();
            long duration = System.currentTimeMillis() - startTime;
            recordAuditEvent(auditable, signature, joinPoint.getArgs(), result, duration);
            return result;
        }
    }

    @SuppressWarnings("unchecked")
    private Mono<?> handleMono(ProceedingJoinPoint joinPoint, Auditable auditable,
            MethodSignature signature, long startTime) throws Throwable {
        Mono<?> result = (Mono<?>) joinPoint.proceed();
        return result.doOnSuccess(value -> {
            long duration = System.currentTimeMillis() - startTime;
            recordAuditEvent(auditable, signature, joinPoint.getArgs(), value, duration);
        });
    }

    @SuppressWarnings("unchecked")
    private Flux<?> handleFlux(ProceedingJoinPoint joinPoint, Auditable auditable,
            MethodSignature signature, long startTime) throws Throwable {
        Flux<?> result = (Flux<?>) joinPoint.proceed();
        return result.doFinally(signal -> {
            long duration = System.currentTimeMillis() - startTime;
            recordAuditEvent(auditable, signature, joinPoint.getArgs(), null, duration);
        });
    }

    private void recordAuditEvent(Auditable auditable, MethodSignature signature,
            Object[] args, Object result, long duration) {
        String entityType = auditable.entityType().isEmpty()
                ? signature.getDeclaringType().getSimpleName()
                : auditable.entityType();

        String entityId = resolveSpelExpression(auditable.entityIdExpression(), signature, args, result);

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
