package dev.miglani.c2pa.internal;

import dev.miglani.c2pa.AiSignal;
import dev.miglani.c2pa.C2paResult;
import dev.miglani.c2pa.Evidence;
import dev.miglani.c2pa.ManifestInfo;
import dev.miglani.c2pa.ValidationIssue;
import dev.miglani.c2pa.ValidationState;
import dev.miglani.c2pa.Verdict;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

final class ManifestStoreParser {

    private ManifestStoreParser() {
    }

    static C2paResult parse(String json, boolean includeJson) {
        Map<String, Object> store = Json.object(Json.parse(json));
        Map<String, Object> manifests = Json.object(store.get("manifests"));
        Optional<String> activeLabel = Json.string(store, "active_manifest");
        ValidationState state = validationState(store);
        List<ValidationIssue> failures = failures(store);
        Optional<String> rawJson = includeJson ? Optional.of(json) : Optional.empty();

        if (activeLabel.isEmpty() || !manifests.containsKey(activeLabel.get())) {
            return new C2paResult(Verdict.INVALID_MANIFEST, ValidationState.INVALID, Evidence.INVALID_MANIFEST,
                    Optional.empty(), List.of(), failures, Optional.empty(),
                    Optional.of("Manifest store has no active manifest"), rawJson);
        }

        String active = activeLabel.get();
        IngredientWalker.Result traversal = IngredientWalker.walk(manifests, active);
        ManifestInfo info = manifestInfo(active, Json.object(manifests.get(active)), traversal.digitalSourceTypes());
        return new C2paResult(verdict(traversal, state), state, evidence(state), Optional.of(info),
                traversal.signals(), failures, Optional.empty(), Optional.empty(), rawJson);
    }

    private static Verdict verdict(IngredientWalker.Result traversal, ValidationState state) {
        if (traversal.generatedOrigin()) {
            return Verdict.AI_GENERATED;
        }
        if (traversal.signals().stream().anyMatch(AiSignal::isAiUse)) {
            return Verdict.AI_EDITED;
        }
        if (state == ValidationState.INVALID) {
            return Verdict.INVALID_MANIFEST;
        }
        if (state != ValidationState.TRUSTED) {
            return Verdict.NO_AI_SIGNAL_UNTRUSTED;
        }
        return traversal.captureOrigin() ? Verdict.VERIFIED_CAPTURE : Verdict.NO_AI_SIGNAL;
    }

    private static Evidence evidence(ValidationState state) {
        return switch (state) {
            case TRUSTED -> Evidence.TRUSTED_MANIFEST;
            case VALID -> Evidence.UNTRUSTED_MANIFEST;
            case INVALID -> Evidence.INVALID_MANIFEST;
            case NOT_PRESENT -> Evidence.NONE;
        };
    }

    private static ManifestInfo manifestInfo(String label, Map<String, Object> manifest, List<String> sourceTypes) {
        Map<String, Object> signature = Json.object(manifest.get("signature_info"));
        return new ManifestInfo(
                label,
                Json.string(manifest, "title"),
                claimGenerator(manifest),
                Json.string(signature, "issuer"),
                Json.string(signature, "common_name"),
                Json.string(signature, "alg"),
                Json.string(signature, "time"),
                sourceTypes);
    }

    private static Optional<String> claimGenerator(Map<String, Object> manifest) {
        Optional<String> legacy = Json.string(manifest, "claim_generator");
        if (legacy.isPresent()) {
            return legacy;
        }
        String joined = Json.array(manifest.get("claim_generator_info")).stream()
                .map(Json::object)
                .map(info -> Json.string(info, "name")
                        .map(name -> Json.string(info, "version").map(v -> name + "/" + v).orElse(name))
                        .orElse(""))
                .filter(s -> !s.isEmpty())
                .collect(Collectors.joining(" "));
        return joined.isEmpty() ? Optional.empty() : Optional.of(joined);
    }

    private static ValidationState validationState(Map<String, Object> store) {
        Optional<String> state = Json.string(store, "validation_state");
        if (state.isPresent()) {
            return switch (state.get()) {
                case "Trusted" -> ValidationState.TRUSTED;
                case "Valid" -> ValidationState.VALID;
                default -> ValidationState.INVALID;
            };
        }
        boolean hasFailures = Json.array(store.get("validation_status")).stream()
                .map(Json::object)
                .map(issue -> Json.string(issue, "code").orElse(""))
                .anyMatch(code -> !code.equals("signingCredential.untrusted"));
        return hasFailures ? ValidationState.INVALID : ValidationState.VALID;
    }

    private static List<ValidationIssue> failures(Map<String, Object> store) {
        return Json.array(store.get("validation_status")).stream()
                .map(Json::object)
                .filter(issue -> Json.string(issue, "code").isPresent())
                .map(issue -> new ValidationIssue(
                        Json.string(issue, "code").orElseThrow(),
                        Json.string(issue, "explanation").orElse(""),
                        Json.string(issue, "url").orElse("")))
                .toList();
    }
}
