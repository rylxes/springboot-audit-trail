package io.github.rylxes.audit;

/**
 * Toggle audit logging on/off at runtime.
 *
 * <pre>{@code
 * // Disable temporarily
 * AuditToggle.disable();
 * performBulkImport();
 * AuditToggle.enable();
 *
 * // Or scoped:
 * AuditToggle.withoutLogging(() -> {
 *     performBulkImport();
 * });
 * }</pre>
 */
public final class AuditToggle {

    private static final ThreadLocal<Boolean> ENABLED = ThreadLocal.withInitial(() -> true);

    private AuditToggle() {
    }

    public static void enable() {
        ENABLED.set(true);
    }

    public static void disable() {
        ENABLED.set(false);
    }

    public static boolean isEnabled() {
        return ENABLED.get();
    }

    /**
     * Execute a runnable with audit logging disabled.
     */
    public static void withoutLogging(Runnable runnable) {
        boolean wasEnabled = ENABLED.get();
        ENABLED.set(false);
        try {
            runnable.run();
        } finally {
            ENABLED.set(wasEnabled);
        }
    }

    /**
     * Execute a callable with audit logging disabled and return its result.
     */
    public static <T> T withoutLogging(java.util.concurrent.Callable<T> callable) throws Exception {
        boolean wasEnabled = ENABLED.get();
        ENABLED.set(false);
        try {
            return callable.call();
        } finally {
            ENABLED.set(wasEnabled);
        }
    }
}
