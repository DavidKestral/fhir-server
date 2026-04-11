package com.prelab.fhir.util;

import java.util.*;

public final class OperationOutcomeBuilder {

    private OperationOutcomeBuilder() {}

    public static Map<String, Object> error(String code, String diagnostics) {
        return build("error", code, diagnostics);
    }

    public static Map<String, Object> info(String diagnostics) {
        return build("information", "informational", diagnostics);
    }

    public static Map<String, Object> build(String severity, String code, String diagnostics) {
        Map<String, Object> issue = new LinkedHashMap<>();
        issue.put("severity", severity);
        issue.put("code", code);
        issue.put("diagnostics", diagnostics);

        Map<String, Object> outcome = new LinkedHashMap<>();
        outcome.put("resourceType", "OperationOutcome");
        outcome.put("issue", List.of(issue));
        return outcome;
    }
}
