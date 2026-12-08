package com.aayushmiglani.c2pa;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

public record C2paResult(
        Verdict verdict,
        ValidationState validationState,
        Optional<ManifestInfo> activeManifest,
        List<AiSignal> aiSignals,
        List<ValidationIssue> validationFailures,
        Optional<String> remoteManifestUrl,
        Optional<String> error,
        Optional<String> manifestStoreJson) {

    public C2paResult {
        Objects.requireNonNull(verdict, "verdict");
        Objects.requireNonNull(validationState, "validationState");
        activeManifest = activeManifest == null ? Optional.empty() : activeManifest;
        aiSignals = aiSignals == null ? List.of() : List.copyOf(aiSignals);
        validationFailures = validationFailures == null ? List.of() : List.copyOf(validationFailures);
        remoteManifestUrl = remoteManifestUrl == null ? Optional.empty() : remoteManifestUrl;
        error = error == null ? Optional.empty() : error;
        manifestStoreJson = manifestStoreJson == null ? Optional.empty() : manifestStoreJson;
    }

    public boolean hasManifest() {
        return activeManifest.isPresent();
    }

    public boolean isAiFlagged() {
        return verdict == Verdict.AI_GENERATED || verdict == Verdict.AI_EDITED;
    }

    public boolean isSignatureValid() {
        return validationState == ValidationState.TRUSTED || validationState == ValidationState.VALID;
    }

    public boolean isTrusted() {
        return validationState == ValidationState.TRUSTED;
    }

    public boolean isUntrustedSigner() {
        return validationFailures.stream().anyMatch(issue -> issue.code().equals("signingCredential.untrusted"));
    }
}
