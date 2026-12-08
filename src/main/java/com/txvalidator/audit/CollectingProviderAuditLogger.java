package com.txvalidator.audit;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * In-memory audit sink (useful for tests and batch flush to DB).
 */
public final class CollectingProviderAuditLogger implements ProviderAuditLogger {

    private final List<ProviderAuditEvent> events = new ArrayList<>();
    private final ProviderAuditLogger delegate;

    public CollectingProviderAuditLogger() {
        this(ProviderAuditLogger.noop());
    }

    public CollectingProviderAuditLogger(ProviderAuditLogger delegate) {
        this.delegate = Objects.requireNonNull(delegate);
    }

    @Override
    public synchronized void log(ProviderAuditEvent event) {
        events.add(event);
        delegate.log(event);
    }

    public synchronized List<ProviderAuditEvent> getEvents() {
        return Collections.unmodifiableList(new ArrayList<>(events));
    }

    public synchronized void clear() {
        events.clear();
    }
}
