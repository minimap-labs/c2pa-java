package dev.miglani.c2pa;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

public record C2paOptions(
        TrustList trustList,
        Optional<List<String>> allowedNetworkHosts,
        boolean remoteManifestFetch,
        boolean ocspFetch,
        boolean includeManifestStoreJson,
        long maxInputBytes,
        boolean scanUnsignedMetadata,
        List<AiDetector> detectors) {

    public static final long DEFAULT_MAX_INPUT_BYTES = 200L * 1024 * 1024;

    public C2paOptions {
        Objects.requireNonNull(trustList, "trustList");
        allowedNetworkHosts = allowedNetworkHosts == null ? Optional.empty() : allowedNetworkHosts.map(List::copyOf);
        detectors = detectors == null ? List.of() : List.copyOf(detectors);
        if (maxInputBytes <= 0) {
            throw new IllegalArgumentException("maxInputBytes must be positive");
        }
    }

    public static C2paOptions defaults() {
        return new C2paOptions(TrustList.defaults(), Optional.of(List.of()), false, false, false,
                DEFAULT_MAX_INPUT_BYTES, true, List.of());
    }

    public C2paOptions withTrustList(TrustList value) {
        return new C2paOptions(value, allowedNetworkHosts, remoteManifestFetch, ocspFetch, includeManifestStoreJson,
                maxInputBytes, scanUnsignedMetadata, detectors);
    }

    public C2paOptions withAllowedNetworkHosts(List<String> hostPatterns) {
        return new C2paOptions(trustList, Optional.of(hostPatterns), remoteManifestFetch, ocspFetch,
                includeManifestStoreJson, maxInputBytes, scanUnsignedMetadata, detectors);
    }

    public C2paOptions withUnrestrictedNetwork() {
        return new C2paOptions(trustList, Optional.empty(), remoteManifestFetch, ocspFetch, includeManifestStoreJson,
                maxInputBytes, scanUnsignedMetadata, detectors);
    }

    public C2paOptions withRemoteManifestFetch(boolean value) {
        return new C2paOptions(trustList, allowedNetworkHosts, value, ocspFetch, includeManifestStoreJson,
                maxInputBytes, scanUnsignedMetadata, detectors);
    }

    public C2paOptions withOcspFetch(boolean value) {
        return new C2paOptions(trustList, allowedNetworkHosts, remoteManifestFetch, value, includeManifestStoreJson,
                maxInputBytes, scanUnsignedMetadata, detectors);
    }

    public C2paOptions withManifestStoreJson(boolean value) {
        return new C2paOptions(trustList, allowedNetworkHosts, remoteManifestFetch, ocspFetch, value,
                maxInputBytes, scanUnsignedMetadata, detectors);
    }

    public C2paOptions withMaxInputBytes(long value) {
        return new C2paOptions(trustList, allowedNetworkHosts, remoteManifestFetch, ocspFetch,
                includeManifestStoreJson, value, scanUnsignedMetadata, detectors);
    }

    public C2paOptions withUnsignedMetadataScan(boolean value) {
        return new C2paOptions(trustList, allowedNetworkHosts, remoteManifestFetch, ocspFetch,
                includeManifestStoreJson, maxInputBytes, value, detectors);
    }

    public C2paOptions withDetectors(List<AiDetector> value) {
        Objects.requireNonNull(value, "detectors");
        value.forEach(detector -> Objects.requireNonNull(detector, "detector"));
        return new C2paOptions(trustList, allowedNetworkHosts, remoteManifestFetch, ocspFetch,
                includeManifestStoreJson, maxInputBytes, scanUnsignedMetadata, value);
    }
}
