package com.aayushmiglani.c2pa;

import java.util.Objects;

public record ValidationIssue(String code, String explanation, String url) {

    public ValidationIssue {
        Objects.requireNonNull(code, "code");
        explanation = explanation == null ? "" : explanation;
        url = url == null ? "" : url;
    }
}
