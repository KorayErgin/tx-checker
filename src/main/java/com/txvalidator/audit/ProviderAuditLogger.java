package com.txvalidator.audit;

import java.util.Arrays;
import java.util.Objects;

/**
 * Sink for provider / settlement audits. Wire to log stack, SIEM, or DB.
 */
public interface ProviderAuditLogger {

    void log(ProviderAuditEvent event);

    /** No-op sink. */
    static ProviderAuditLogger noop() {
        return event -> {
        };
    }

    /** Human key=value lines on stderr (nativeJson truncated). */
    static ProviderAuditLogger stderr() {
        return event -> System.err.println(event.toAuditLogLine());
    }

    /** Structured JSON lines on stderr (SIEM-friendly). */
    static ProviderAuditLogger jsonStderr() {
        return event -> System.err.println(event.toJson());
    }

    /** Fan-out to multiple sinks. */
    static ProviderAuditLogger composite(ProviderAuditLogger... loggers) {
        Objects.requireNonNull(loggers, "loggers");
        ProviderAuditLogger[] copy = Arrays.copyOf(loggers, loggers.length);
        return event -> {
            for (ProviderAuditLogger logger : copy) {
                if (logger != null) {
                    logger.log(event);
                }
            }
        };
    }
}
