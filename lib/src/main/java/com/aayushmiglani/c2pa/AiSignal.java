package com.aayushmiglani.c2pa;

import java.util.Objects;
import java.util.Optional;

public record AiSignal(
        Kind kind,
        String action,
        String digitalSourceType,
        Optional<String> softwareAgent,
        Optional<String> when,
        String manifestLabel,
        boolean inActiveManifest) {

    public enum Kind {
        GENERATED,
        EDITED
    }

    public AiSignal {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(action, "action");
        Objects.requireNonNull(digitalSourceType, "digitalSourceType");
        Objects.requireNonNull(manifestLabel, "manifestLabel");
        softwareAgent = softwareAgent == null ? Optional.empty() : softwareAgent;
        when = when == null ? Optional.empty() : when;
    }
}
