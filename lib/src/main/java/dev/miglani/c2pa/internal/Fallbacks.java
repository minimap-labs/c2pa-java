package dev.miglani.c2pa.internal;

import dev.miglani.c2pa.AiDetector;
import dev.miglani.c2pa.AiSignal;
import dev.miglani.c2pa.C2paException;
import dev.miglani.c2pa.C2paOptions;
import dev.miglani.c2pa.C2paResult;
import dev.miglani.c2pa.Evidence;
import dev.miglani.c2pa.Verdict;
import java.io.IOException;
import java.nio.channels.SeekableByteChannel;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;

public final class Fallbacks {

    public interface Content {
        SeekableByteChannel open() throws IOException;

        byte[] bytes() throws IOException;
    }

    private Fallbacks() {
    }

    public static C2paResult apply(C2paResult result, Content content, String mediaType, C2paOptions options) {
        if (result.verdict() != Verdict.NO_MANIFEST) {
            return result;
        }
        try {
            C2paResult scanned = options.scanUnsignedMetadata()
                    ? withSignals(result, scanMetadata(content, mediaType), Evidence.UNSIGNED_METADATA)
                    : result;
            if (scanned.isAiFlagged() || options.detectors().isEmpty()) {
                return scanned;
            }
            return withSignals(scanned, detect(content.bytes(), mediaType, options.detectors()),
                    Evidence.EXTERNAL_DETECTOR);
        } catch (IOException e) {
            throw new C2paException("Failed to re-read asset for fallback AI detection", e);
        }
    }

    private static List<AiSignal> scanMetadata(Content content, String mediaType) throws IOException {
        try (SeekableByteChannel channel = content.open()) {
            return MetadataScanner.scan(channel, mediaType);
        }
    }

    private static List<AiSignal> detect(byte[] bytes, String mediaType, List<AiDetector> detectors) {
        List<AiSignal> signals = new ArrayList<>();
        for (AiDetector detector : detectors) {
            run(detector, bytes, mediaType).ifPresent(detection -> signals.add(new AiSignal(
                    detection.kind(), AiSignal.Source.EXTERNAL_DETECTOR, "external.detection",
                    SourceTypes.canonical(detection.kind()),
                    Optional.of(detection.label().map(label -> detector.name() + ": " + label).orElse(detector.name())),
                    Optional.empty(), Optional.empty(), false, Optional.empty(), Optional.empty(),
                    OptionalDouble.of(detection.score()))));
        }
        return List.copyOf(signals);
    }

    private static Optional<AiDetector.Detection> run(AiDetector detector, byte[] bytes, String mediaType) {
        try {
            Optional<AiDetector.Detection> detection = detector.detect(bytes, mediaType);
            return detection == null ? Optional.empty() : detection;
        } catch (Exception e) {
            throw new C2paException("AI detector '" + detector.name() + "' failed: " + e.getMessage(), e);
        }
    }

    private static C2paResult withSignals(C2paResult result, List<AiSignal> found, Evidence source) {
        if (found.isEmpty()) {
            return result;
        }
        List<AiSignal> combined = new ArrayList<>(result.aiSignals());
        combined.addAll(found);
        Verdict verdict = verdictFor(found).orElse(result.verdict());
        Evidence evidence = verdict == result.verdict() ? result.evidence() : source;
        return new C2paResult(verdict, result.validationState(), evidence, result.activeManifest(), combined,
                result.validationFailures(), result.remoteManifestUrl(), result.error(), result.manifestStoreJson());
    }

    private static Optional<Verdict> verdictFor(List<AiSignal> signals) {
        if (signals.stream().anyMatch(s -> s.kind() == AiSignal.Kind.GENERATED)) {
            return Optional.of(Verdict.AI_GENERATED);
        }
        if (signals.stream().anyMatch(s -> s.kind() == AiSignal.Kind.EDITED)) {
            return Optional.of(Verdict.AI_EDITED);
        }
        return Optional.empty();
    }
}
