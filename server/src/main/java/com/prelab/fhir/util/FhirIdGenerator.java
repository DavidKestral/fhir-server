package com.prelab.fhir.util;

import java.util.UUID;
import java.util.regex.Pattern;

public final class FhirIdGenerator {

    private static final Pattern FHIR_ID_PATTERN = Pattern.compile("[A-Za-z0-9\\-\\.]{1,64}");

    private FhirIdGenerator() {}

    public static String generate() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    public static boolean isValid(String id) {
        return id != null && FHIR_ID_PATTERN.matcher(id).matches();
    }
}
