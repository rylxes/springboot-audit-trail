package io.github.rylxes.audit.resolver;

import lombok.extern.slf4j.Slf4j;

/**
 * Default CauserResolver that attempts to use Spring Security's
 * SecurityContextHolder.
 * Falls back to anonymous if Spring Security is not on the classpath.
 */
@Slf4j
public class SpringSecurityCauserResolver implements CauserResolver {

    @Override
    public String getCauserId() {
        return extractFromSecurityContext("getName");
    }

    @Override
    public String getCauserName() {
        return extractFromSecurityContext("getName");
    }

    @Override
    public String getCauserType() {
        return "User";
    }

    private String extractFromSecurityContext(String method) {
        try {
            var securityContextHolderClass = Class.forName(
                    "org.springframework.security.core.context.SecurityContextHolder");
            var getContextMethod = securityContextHolderClass.getMethod("getContext");
            Object context = getContextMethod.invoke(null);

            if (context == null)
                return null;

            var contextClass = Class.forName(
                    "org.springframework.security.core.context.SecurityContext");
            var getAuthMethod = contextClass.getMethod("getAuthentication");
            Object auth = getAuthMethod.invoke(context);

            if (auth == null)
                return null;

            var authClass = Class.forName(
                    "org.springframework.security.core.Authentication");
            var isAuthenticatedMethod = authClass.getMethod("isAuthenticated");
            Boolean isAuthenticated = (Boolean) isAuthenticatedMethod.invoke(auth);

            if (!Boolean.TRUE.equals(isAuthenticated))
                return null;

            var getNameMethod = authClass.getMethod("getName");
            return (String) getNameMethod.invoke(auth);
        } catch (ClassNotFoundException e) {
            // Spring Security not on classpath
            return null;
        } catch (Exception e) {
            log.debug("Could not extract causer from SecurityContext: {}", e.getMessage());
            return null;
        }
    }
}
