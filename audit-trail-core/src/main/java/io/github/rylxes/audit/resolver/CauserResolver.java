package io.github.rylxes.audit.resolver;

/**
 * Resolves the current user (causer) for audit events.
 *
 * <p>
 * Default implementation uses Spring Security. Implement this interface
 * to provide a custom causer resolution strategy.
 * </p>
 */
public interface CauserResolver {

    /**
     * Get the ID of the current user, or null if anonymous.
     */
    String getCauserId();

    /**
     * Get the display name of the current user, or null.
     */
    String getCauserName();

    /**
     * Get the type/class name of the causer (e.g., "User", "Admin").
     */
    default String getCauserType() {
        return "User";
    }
}
