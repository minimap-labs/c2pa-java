package dev.miglani.c2pa.internal;

import dev.miglani.c2pa.AiDisclosure;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

final class ManifestAssertions {

    private static final String ACTIONS_LABEL = "c2pa.actions";
    private static final String DISCLOSURE_LABEL = "c2pa.ai-disclosure";

    private ManifestAssertions() {
    }

    static List<Map<String, Object>> actions(Map<String, Object> manifest) {
        return assertionData(manifest, ACTIONS_LABEL)
                .flatMap(data -> Json.array(data.get("actions")).stream())
                .map(Json::object)
                .toList();
    }

    static Optional<AiDisclosure> disclosure(Map<String, Object> manifest) {
        return assertionData(manifest, DISCLOSURE_LABEL)
                .map(ManifestAssertions::toDisclosure)
                .flatMap(Optional::stream)
                .findFirst();
    }

    static Optional<String> softwareAgent(Map<String, Object> action) {
        Object agent = action.get("softwareAgent");
        if (agent instanceof String) {
            return Json.string(agent);
        }
        Map<String, Object> structured = Json.object(agent);
        return Json.string(structured, "name")
                .map(name -> Json.string(structured, "version").map(v -> name + " " + v).orElse(name));
    }

    static Optional<String> changes(Map<String, Object> action) {
        List<Object> changes = Json.array(action.get("changes"));
        return changes.isEmpty() ? Optional.empty() : Optional.of(Json.write(changes));
    }

    private static Stream<Map<String, Object>> assertionData(Map<String, Object> manifest, String labelPrefix) {
        return Json.array(manifest.get("assertions")).stream()
                .map(Json::object)
                .filter(assertion -> Json.string(assertion, "label").map(l -> l.startsWith(labelPrefix)).orElse(false))
                .map(assertion -> Json.object(assertion.get("data")));
    }

    private static Optional<AiDisclosure> toDisclosure(Map<String, Object> data) {
        Map<String, Object> profile = Json.object(data.get("contentProfile"));
        List<String> domains = Json.array(data.get("scientificDomain")).stream()
                .map(Json::string)
                .flatMap(Optional::stream)
                .toList();
        return Json.string(data, "modelType").map(modelType -> new AiDisclosure(
                modelType,
                Json.string(data, "modelName"),
                Json.string(data, "modelIdentifier"),
                Json.string(profile, "humanOversightLevel"),
                domains));
    }
}
