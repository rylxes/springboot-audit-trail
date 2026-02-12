package io.github.rylxes.audit.model;

/**
 * Enumeration of audit actions that can be tracked.
 */
public enum AuditAction {
    CREATE,
    READ,
    UPDATE,
    DELETE,
    LOGIN,
    LOGOUT,
    ACCESS_DENIED,
    CUSTOM
}
