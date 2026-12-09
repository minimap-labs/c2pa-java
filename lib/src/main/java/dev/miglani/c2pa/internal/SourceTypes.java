package dev.miglani.c2pa.internal;

import dev.miglani.c2pa.AiSignal;
import java.util.Optional;
import java.util.Set;

final class SourceTypes {

    private static final String IPTC_PREFIX = "http://cv.iptc.org/newscodes/digitalsourcetype/";

    private static final Set<String> GENERATED = Set.of("trainedAlgorithmicMedia", "trainedAlgorithmicData");
    private static final Set<String> EDITED = Set.of("compositeWithTrainedAlgorithmicMedia", "compositeSynthetic");
    private static final Set<String> ENHANCED = Set.of("algorithmicallyEnhanced");
    private static final Set<String> CAPTURE = Set.of("digitalCapture", "computationalCapture");

    private SourceTypes() {
    }

    static Optional<AiSignal.Kind> aiKind(String sourceType) {
        String term = shortName(sourceType);
        if (GENERATED.contains(term)) {
            return Optional.of(AiSignal.Kind.GENERATED);
        }
        if (EDITED.contains(term)) {
            return Optional.of(AiSignal.Kind.EDITED);
        }
        if (ENHANCED.contains(term)) {
            return Optional.of(AiSignal.Kind.ENHANCED);
        }
        return Optional.empty();
    }

    static boolean isCapture(String sourceType) {
        return CAPTURE.contains(shortName(sourceType));
    }

    static String canonical(AiSignal.Kind kind) {
        return IPTC_PREFIX + switch (kind) {
            case GENERATED -> "trainedAlgorithmicMedia";
            case EDITED -> "compositeWithTrainedAlgorithmicMedia";
            case ENHANCED -> "algorithmicallyEnhanced";
        };
    }

    static String shortName(String uri) {
        String trimmed = uri.strip();
        while (trimmed.endsWith("/") || trimmed.endsWith("#")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        int cut = Math.max(trimmed.lastIndexOf('/'), trimmed.lastIndexOf('#'));
        return cut >= 0 ? trimmed.substring(cut + 1) : trimmed;
    }
}
