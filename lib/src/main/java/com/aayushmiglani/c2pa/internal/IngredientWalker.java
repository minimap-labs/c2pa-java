package com.aayushmiglani.c2pa.internal;

import com.aayushmiglani.c2pa.AiSignal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

final class IngredientWalker {

    record Result(List<AiSignal> signals, boolean generatedOrigin, List<String> digitalSourceTypes) {
    }

    private static final Set<String> GENERATED_SOURCE_TYPES = Set.of(
            "trainedAlgorithmicMedia",
            "trainedAlgorithmicData");

    private static final Set<String> EDITED_SOURCE_TYPES = Set.of(
            "compositeWithTrainedAlgorithmicMedia",
            "compositeSynthetic");

    private static final int MAX_DEPTH = 64;

    private final Map<String, Object> manifests;
    private final String active;
    private final Set<String> visited = new HashSet<>();
    private final Set<AiSignal> signals = new LinkedHashSet<>();
    private final Set<String> sourceTypes = new LinkedHashSet<>();
    private boolean generatedOrigin;

    private IngredientWalker(Map<String, Object> manifests, String active) {
        this.manifests = manifests;
        this.active = active;
    }

    static Result walk(Map<String, Object> manifests, String active) {
        IngredientWalker walker = new IngredientWalker(manifests, active);
        walker.visit(active, true, 0);
        return new Result(List.copyOf(walker.signals), walker.generatedOrigin, List.copyOf(walker.sourceTypes));
    }

    private void visit(String label, boolean onParentChain, int depth) {
        if (depth > MAX_DEPTH || !manifests.containsKey(label) || !visited.add(label + "|" + onParentChain)) {
            return;
        }
        Map<String, Object> manifest = Json.object(manifests.get(label));
        actions(manifest).forEach(action -> inspect(action, label, onParentChain));
        for (Object value : Json.array(manifest.get("ingredients"))) {
            Map<String, Object> ingredient = Json.object(value);
            boolean parent = Json.string(ingredient, "relationship").map("parentOf"::equals).orElse(false);
            Json.string(ingredient, "active_manifest")
                    .or(() -> Json.string(Json.object(ingredient.get("manifest_data")), "identifier"))
                    .ifPresent(child -> visit(child, onParentChain && parent, depth + 1));
        }
    }

    private void inspect(Map<String, Object> action, String label, boolean onParentChain) {
        Optional<String> sourceType = Json.string(action, "digitalSourceType")
                .or(() -> Json.string(Json.object(action.get("parameters")), "digitalSourceType"));
        if (sourceType.isEmpty()) {
            return;
        }
        sourceTypes.add(sourceType.get());
        Optional<AiSignal.Kind> kind = classify(sourceType.get());
        if (kind.isEmpty()) {
            return;
        }
        String actionName = Json.string(action, "action").orElse("unknown");
        boolean origin = kind.get() == AiSignal.Kind.GENERATED && onParentChain && actionName.startsWith("c2pa.created");
        generatedOrigin = generatedOrigin || origin;
        signals.add(new AiSignal(origin ? AiSignal.Kind.GENERATED : AiSignal.Kind.EDITED, actionName,
                sourceType.get(), softwareAgent(action), Json.string(action, "when"), label, label.equals(active)));
    }

    private static List<Map<String, Object>> actions(Map<String, Object> manifest) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (Object assertionValue : Json.array(manifest.get("assertions"))) {
            Map<String, Object> assertion = Json.object(assertionValue);
            if (Json.string(assertion, "label").map(l -> l.startsWith("c2pa.actions")).orElse(false)) {
                Json.array(Json.object(assertion.get("data")).get("actions")).forEach(a -> result.add(Json.object(a)));
            }
        }
        return result;
    }

    private static Optional<AiSignal.Kind> classify(String sourceType) {
        String term = shortName(sourceType);
        if (GENERATED_SOURCE_TYPES.contains(term)) {
            return Optional.of(AiSignal.Kind.GENERATED);
        }
        if (EDITED_SOURCE_TYPES.contains(term)) {
            return Optional.of(AiSignal.Kind.EDITED);
        }
        return Optional.empty();
    }

    private static String shortName(String uri) {
        String trimmed = uri.strip();
        while (trimmed.endsWith("/") || trimmed.endsWith("#")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        int cut = Math.max(trimmed.lastIndexOf('/'), trimmed.lastIndexOf('#'));
        return cut >= 0 ? trimmed.substring(cut + 1) : trimmed;
    }

    private static Optional<String> softwareAgent(Map<String, Object> action) {
        Object agent = action.get("softwareAgent");
        if (agent instanceof String) {
            return Json.string(agent);
        }
        Map<String, Object> structured = Json.object(agent);
        return Json.string(structured, "name")
                .map(name -> Json.string(structured, "version").map(v -> name + " " + v).orElse(name));
    }
}
