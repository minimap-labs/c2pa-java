package com.aayushmiglani.c2pa;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

public record ManifestInfo(
        String label,
        Optional<String> title,
        Optional<String> claimGenerator,
        Optional<String> signerOrganization,
        Optional<String> signerCommonName,
        Optional<String> signatureAlgorithm,
        Optional<String> signedAt,
        List<String> digitalSourceTypes) {

    public ManifestInfo {
        Objects.requireNonNull(label, "label");
        title = orEmpty(title);
        claimGenerator = orEmpty(claimGenerator);
        signerOrganization = orEmpty(signerOrganization);
        signerCommonName = orEmpty(signerCommonName);
        signatureAlgorithm = orEmpty(signatureAlgorithm);
        signedAt = orEmpty(signedAt);
        digitalSourceTypes = digitalSourceTypes == null ? List.of() : List.copyOf(digitalSourceTypes);
    }

    private static Optional<String> orEmpty(Optional<String> value) {
        return value == null ? Optional.empty() : value;
    }
}
