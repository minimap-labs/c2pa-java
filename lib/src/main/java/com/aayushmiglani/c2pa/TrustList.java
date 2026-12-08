package com.aayushmiglani.c2pa;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public final class TrustList {

    public enum Kind {
        MANIFEST,
        TSA
    }

    public record Anchors(Kind kind, String pem, Optional<String> extendedKeyUsages, Optional<String> allowedCertificates) {

        public Anchors {
            Objects.requireNonNull(kind, "kind");
            Objects.requireNonNull(pem, "pem");
            extendedKeyUsages = extendedKeyUsages == null ? Optional.empty() : extendedKeyUsages;
            allowedCertificates = allowedCertificates == null ? Optional.empty() : allowedCertificates;
        }
    }

    private static final String RESOURCE_ROOT = "/com/aayushmiglani/c2pa/trust/";

    private final List<Anchors> anchors;
    private final boolean verifyTrust;

    private TrustList(List<Anchors> anchors, boolean verifyTrust) {
        this.anchors = List.copyOf(anchors);
        this.verifyTrust = verifyTrust;
    }

    public static TrustList defaults() {
        return official().plus(interimAnchors());
    }

    public static TrustList official() {
        return new TrustList(List.of(
                new Anchors(Kind.MANIFEST, resource("c2pa-trust-list.pem"), Optional.empty(), Optional.empty()),
                new Anchors(Kind.TSA, resource("c2pa-tsa-trust-list.pem"), Optional.empty(), Optional.empty())), true);
    }

    public static TrustList none() {
        return new TrustList(List.of(), false);
    }

    public static TrustList empty() {
        return new TrustList(List.of(), true);
    }

    public static TrustList ofPem(String manifestAnchorsPem) {
        return empty().plus(new Anchors(Kind.MANIFEST, manifestAnchorsPem, Optional.empty(), Optional.empty()));
    }

    private static Anchors interimAnchors() {
        return new Anchors(
                Kind.MANIFEST,
                resource("interim-anchors.pem"),
                Optional.of(resource("interim-store.cfg")),
                Optional.of(resource("interim-allowed.pem")));
    }

    public TrustList plus(Anchors additional) {
        Objects.requireNonNull(additional, "additional");
        List<Anchors> combined = new ArrayList<>(anchors);
        combined.add(additional);
        return new TrustList(combined, true);
    }

    public List<Anchors> anchors() {
        return anchors;
    }

    public boolean verifyTrust() {
        return verifyTrust;
    }

    private static String resource(String name) {
        try (InputStream in = TrustList.class.getResourceAsStream(RESOURCE_ROOT + name)) {
            if (in == null) {
                throw new IllegalStateException("Bundled trust resource missing: " + name);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to read bundled trust resource " + name, e);
        }
    }
}
