package dev.miglani.c2pa.internal;

import dev.miglani.c2pa.AiDisclosure;
import dev.miglani.c2pa.AiSignal;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;

final class IngredientWalker {

    record Result(List<AiSignal> signals, boolean generatedOrigin, boolean captureOrigin,
                  List<String> digitalSourceTypes) {
    }

    private record Observation(String sourceType, String action, AiSignal.Source source, boolean originCandidate,
                               String manifestLabel, Optional<String> softwareAgent, Optional<String> when,
                               Optional<AiDisclosure> disclosure, Optional<String> changes) {
    }

    private static final int MAX_DEPTH = 64;
    private static final String PARENT_OF = "parentOf";
    private static final String INPUT_TO = "inputTo";

    private final Map<String, Object> manifests;
    private final String active;
    private final Set<String> visited = new HashSet<>();
    private final Set<AiSignal> signals = new LinkedHashSet<>();
    private final Set<String> sourceTypes = new LinkedHashSet<>();
    private boolean generatedOrigin;
    private boolean captureOrigin;

    private IngredientWalker(Map<String, Object> manifests, String active) {
        this.manifests = manifests;
        this.active = active;
    }

    static Result walk(Map<String, Object> manifests, String active) {
        IngredientWalker walker = new IngredientWalker(manifests, active);
        walker.visit(active, true, 0);
        return new Result(List.copyOf(walker.signals), walker.generatedOrigin, walker.captureOrigin,
                List.copyOf(walker.sourceTypes));
    }

    private void visit(String label, boolean onParentChain, int depth) {
        if (depth > MAX_DEPTH || !manifests.containsKey(label) || !visited.add(label + "|" + onParentChain)) {
            return;
        }
        Map<String, Object> manifest = Json.object(manifests.get(label));
        List<Map<String, Object>> actions = ManifestAssertions.actions(manifest);
        Optional<AiDisclosure> disclosure = ManifestAssertions.disclosure(manifest);
        boolean opensParent = actions.stream().anyMatch(a -> actionName(a).startsWith("c2pa.opened"));
        actions.forEach(action -> inspectAction(action, label, onParentChain, opensParent, disclosure));
        Json.array(manifest.get("ingredients")).stream()
                .map(Json::object)
                .forEach(ingredient -> visitIngredient(ingredient, label, onParentChain, depth, disclosure));
    }

    private void inspectAction(Map<String, Object> action, String label, boolean onParentChain, boolean opensParent,
                               Optional<AiDisclosure> disclosure) {
        String name = actionName(action);
        boolean inception = name.startsWith("c2pa.created") || !opensParent;
        Json.string(action, "digitalSourceType")
                .or(() -> Json.string(Json.object(action.get("parameters")), "digitalSourceType"))
                .ifPresent(type -> observe(new Observation(type, name, AiSignal.Source.C2PA_ACTION,
                        onParentChain && inception, label, ManifestAssertions.softwareAgent(action),
                        Json.string(action, "when"), disclosure, ManifestAssertions.changes(action))));
    }

    private void visitIngredient(Map<String, Object> ingredient, String label, boolean onParentChain, int depth,
                                 Optional<AiDisclosure> disclosure) {
        String relationship = Json.string(ingredient, "relationship").orElse("componentOf");
        if (INPUT_TO.equals(relationship)) {
            return;
        }
        boolean parent = PARENT_OF.equals(relationship);
        Optional<String> child = Json.string(ingredient, "active_manifest")
                .or(() -> Json.string(Json.object(ingredient.get("manifest_data")), "identifier"));
        if (child.isPresent()) {
            visit(child.get(), onParentChain && parent, depth + 1);
            return;
        }
        Json.string(ingredient, "digital_source_type")
                .or(() -> Json.string(ingredient, "digitalSourceType"))
                .ifPresent(type -> observe(new Observation(type, "c2pa.ingredient." + relationship,
                        AiSignal.Source.C2PA_INGREDIENT, onParentChain && parent, label,
                        Optional.empty(), Optional.empty(), disclosure, Optional.empty())));
    }

    private void observe(Observation observation) {
        sourceTypes.add(observation.sourceType());
        if (observation.originCandidate() && SourceTypes.isCapture(observation.sourceType())) {
            captureOrigin = true;
        }
        SourceTypes.aiKind(observation.sourceType()).ifPresent(kind -> {
            boolean origin = kind == AiSignal.Kind.GENERATED && observation.originCandidate();
            generatedOrigin = generatedOrigin || origin;
            AiSignal.Kind effective = kind == AiSignal.Kind.GENERATED && !origin ? AiSignal.Kind.EDITED : kind;
            signals.add(new AiSignal(effective, observation.source(), observation.action(),
                    observation.sourceType(), observation.softwareAgent(), observation.when(),
                    Optional.of(observation.manifestLabel()), observation.manifestLabel().equals(active),
                    observation.disclosure(), observation.changes(), OptionalDouble.empty()));
        });
    }

    private static String actionName(Map<String, Object> action) {
        return Json.string(action, "action").orElse("unknown");
    }
}
