package com.txvalidator.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class ValidationResult {

    private final boolean valid;
    private final List<String> failures;
    private final NormalizedTransaction actual;

    private ValidationResult(boolean valid, List<String> failures, NormalizedTransaction actual) {
        this.valid = valid;
        this.failures = Collections.unmodifiableList(new ArrayList<>(failures));
        this.actual = actual;
    }

    public static ValidationResult ok(NormalizedTransaction actual) {
        return new ValidationResult(true, List.of(), actual);
    }

    public static ValidationResult failed(NormalizedTransaction actual, List<String> failures) {
        return new ValidationResult(false, failures, actual);
    }

    public boolean isValid() {
        return valid;
    }

    public List<String> getFailures() {
        return failures;
    }

    public NormalizedTransaction getActual() {
        return actual;
    }

    @Override
    public String toString() {
        if (valid) {
            return "ValidationResult{valid=true, actual=" + actual + '}';
        }
        return "ValidationResult{valid=false, failures=" + failures + ", actual=" + actual + '}';
    }
}
