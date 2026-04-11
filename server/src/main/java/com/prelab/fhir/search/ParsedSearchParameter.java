package com.prelab.fhir.search;

public record ParsedSearchParameter(
    String name,
    String modifier,
    String value,
    String type
) {
    public boolean hasModifier(String mod) {
        return mod.equals(modifier);
    }

    public boolean isIdentifierSearch() {
        return "token".equals(type) && "identifier".equals(name);
    }

    public boolean isCodeSearch() {
        return "token".equals(type) && "code".equals(name);
    }
}
