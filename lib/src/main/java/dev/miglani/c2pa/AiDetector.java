package dev.miglani.c2pa;

import java.util.Objects;
import java.util.Optional;

public interface AiDetector {

    String name();

    Optional<Detection> detect(byte[] content, String mediaType) throws Exception;

    record Detection(AiSignal.Kind kind, double score, Optional<String> label) {

        public Detection {
            Objects.requireNonNull(kind, "kind");
            if (!Double.isFinite(score) || score < 0.0 || score > 1.0) {
                throw new IllegalArgumentException("score must be between 0 and 1, got " + score);
            }
            label = label == null ? Optional.empty() : label;
        }
    }
}
