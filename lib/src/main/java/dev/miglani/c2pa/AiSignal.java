package dev.miglani.c2pa;

import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;

public record AiSignal(
        Kind kind,
        Source source,
        String action,
        String digitalSourceType,
        Optional<String> softwareAgent,
        Optional<String> when,
        Optional<String> manifestLabel,
        boolean inActiveManifest,
        Optional<AiDisclosure> disclosure,
        Optional<String> changesJson,
        OptionalDouble score) {

    public enum Kind {
        GENERATED,
        EDITED,
        ENHANCED
    }

    public enum Source {
        C2PA_ACTION,
        C2PA_INGREDIENT,
        XMP_METADATA,
        GENERATOR_METADATA,
        EXTERNAL_DETECTOR
    }

    public AiSignal {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(action, "action");
        Objects.requireNonNull(digitalSourceType, "digitalSourceType");
        softwareAgent = softwareAgent == null ? Optional.empty() : softwareAgent;
        when = when == null ? Optional.empty() : when;
        manifestLabel = manifestLabel == null ? Optional.empty() : manifestLabel;
        disclosure = disclosure == null ? Optional.empty() : disclosure;
        changesJson = changesJson == null ? Optional.empty() : changesJson;
        score = score == null ? OptionalDouble.empty() : score;
    }

    public boolean isAiUse() {
        return kind != Kind.ENHANCED;
    }

    public boolean isSigned() {
        return source == Source.C2PA_ACTION || source == Source.C2PA_INGREDIENT;
    }
}
