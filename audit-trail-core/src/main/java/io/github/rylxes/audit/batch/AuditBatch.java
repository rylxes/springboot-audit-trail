package io.github.rylxes.audit.batch;

import java.util.UUID;

/**
 * Groups related audit events under a single batch UUID.
 * Inspired by Laravel's LogBatch.
 *
 * <pre>{@code
 * // Option 1: Manual
 * AuditBatch.startBatch();
 * // ... operations ...
 * String batchId = AuditBatch.getUuid();
 * AuditBatch.endBatch();
 *
 * // Option 2: Callback
 * AuditBatch.withinBatch(() -> {
 *     orderService.create(order);
 *     paymentService.charge(payment);
 * });
 * }</pre>
 */
public final class AuditBatch {

    private static final ThreadLocal<String> BATCH_UUID = new ThreadLocal<>();
    private static final ThreadLocal<Integer> BATCH_DEPTH = ThreadLocal.withInitial(() -> 0);

    private AuditBatch() {
    }

    /**
     * Start a new batch. Nested calls increment depth but keep same UUID.
     */
    public static void startBatch() {
        int depth = BATCH_DEPTH.get();
        if (depth == 0) {
            BATCH_UUID.set(UUID.randomUUID().toString());
        }
        BATCH_DEPTH.set(depth + 1);
    }

    /**
     * End the current batch. UUID is cleared when depth reaches 0.
     */
    public static void endBatch() {
        int depth = BATCH_DEPTH.get();
        if (depth <= 1) {
            BATCH_UUID.remove();
            BATCH_DEPTH.remove();
        } else {
            BATCH_DEPTH.set(depth - 1);
        }
    }

    /**
     * Get the current batch UUID, or null if no batch is active.
     */
    public static String getUuid() {
        return BATCH_UUID.get();
    }

    /**
     * Check if a batch is currently open.
     */
    public static boolean isOpen() {
        return BATCH_UUID.get() != null;
    }

    /**
     * Execute a runnable within a batch. Automatically starts and ends the batch.
     */
    public static void withinBatch(Runnable runnable) {
        startBatch();
        try {
            runnable.run();
        } finally {
            endBatch();
        }
    }

    /**
     * Execute a callable within a batch and return its result.
     */
    public static <T> T withinBatch(java.util.concurrent.Callable<T> callable) throws Exception {
        startBatch();
        try {
            return callable.call();
        } finally {
            endBatch();
        }
    }

    /**
     * Set a specific batch UUID (e.g., received from another service).
     */
    public static void setBatchUuid(String uuid) {
        BATCH_UUID.set(uuid);
        BATCH_DEPTH.set(1);
    }
}
