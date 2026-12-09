package dev.miglani.c2pa;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

public record AiDisclosure(
        String modelType,
        Optional<String> modelName,
        Optional<String> modelIdentifier,
        Optional<String> humanOversightLevel,
        List<String> scientificDomains) {

    public AiDisclosure {
        Objects.requireNonNull(modelType, "modelType");
        modelName = modelName == null ? Optional.empty() : modelName;
        modelIdentifier = modelIdentifier == null ? Optional.empty() : modelIdentifier;
        humanOversightLevel = humanOversightLevel == null ? Optional.empty() : humanOversightLevel;
        scientificDomains = scientificDomains == null ? List.of() : List.copyOf(scientificDomains);
    }
}
