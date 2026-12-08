package com.aayushmiglani.c2pa.cli;

import com.aayushmiglani.c2pa.AiSignal;
import com.aayushmiglani.c2pa.C2paException;
import com.aayushmiglani.c2pa.C2paOptions;
import com.aayushmiglani.c2pa.C2paReader;
import com.aayushmiglani.c2pa.C2paResult;
import com.aayushmiglani.c2pa.ManifestInfo;
import com.aayushmiglani.c2pa.TrustList;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public final class C2paCli {

    private C2paCli() {
    }

    public static void main(String[] args) throws Exception {
        PrintStream out = System.out;
        C2paOptions options = C2paOptions.defaults();
        boolean dumpJson = false;
        List<Path> inputs = new ArrayList<>();
        for (String arg : args) {
            switch (arg) {
                case "--official-trust-only" -> options = options.withTrustList(TrustList.official());
                case "--no-trust" -> options = options.withTrustList(TrustList.none());
                case "--remote" -> options = options.withRemoteManifestFetch(true);
                case "--network" -> options = options.withUnrestrictedNetwork();
                case "--json" -> {
                    dumpJson = true;
                    options = options.withManifestStoreJson(true);
                }
                default -> inputs.addAll(expand(Path.of(arg)));
            }
        }
        if (inputs.isEmpty()) {
            System.err.println("usage: c2pa-inspect [--official-trust-only|--no-trust] [--network] [--remote] [--json] <file-or-dir>...");
            System.exit(2);
        }
        out.println("java " + System.getProperty("java.version") + " | " + C2paReader.nativeVersion());
        try (C2paReader reader = C2paReader.create(options)) {
            for (Path input : inputs) {
                out.println();
                out.println("== " + input.getFileName());
                long start = System.nanoTime();
                try {
                    C2paResult result = reader.read(input);
                    print(out, result, (System.nanoTime() - start) / 1_000_000);
                    if (dumpJson) {
                        result.manifestStoreJson().ifPresent(out::println);
                    }
                } catch (C2paException e) {
                    out.println("  ERROR      " + e.getMessage());
                }
            }
        }
    }

    private static List<Path> expand(Path path) throws Exception {
        if (!Files.isDirectory(path)) {
            return List.of(path);
        }
        try (Stream<Path> files = Files.list(path)) {
            return files.filter(Files::isRegularFile).sorted().collect(Collectors.toList());
        }
    }

    private static void print(PrintStream out, C2paResult result, long millis) {
        out.printf("  verdict    %s%n", result.verdict());
        out.printf("  validation %s%s (%d ms)%n", result.validationState(),
                result.isUntrustedSigner() ? " [signer not on trust list]" : "", millis);
        result.activeManifest().ifPresent(manifest -> printManifest(out, manifest));
        for (AiSignal signal : result.aiSignals()) {
            out.printf("  ai         %s %s %s agent=%s when=%s %s%n",
                    signal.kind(), signal.action(), shortType(signal.digitalSourceType()),
                    signal.softwareAgent().orElse("-"), signal.when().orElse("-"),
                    signal.inActiveManifest() ? "(active manifest)" : "(ingredient " + signal.manifestLabel() + ")");
        }
        if (!result.validationFailures().isEmpty()) {
            out.printf("  failures   %s%n", result.validationFailures().stream()
                    .map(issue -> issue.code()).distinct().collect(Collectors.joining(", ")));
        }
        result.remoteManifestUrl().ifPresent(url -> out.printf("  remote     %s%n", url));
        result.error().ifPresent(error -> out.printf("  error      %s%n", error));
    }

    private static void printManifest(PrintStream out, ManifestInfo manifest) {
        out.printf("  signer     %s / %s (%s)%n", manifest.signerOrganization().orElse("-"),
                manifest.signerCommonName().orElse("-"), manifest.signatureAlgorithm().orElse("-"));
        out.printf("  generator  %s%n", manifest.claimGenerator().orElse("-"));
        out.printf("  signed at  %s%n", manifest.signedAt().orElse("-"));
        if (!manifest.digitalSourceTypes().isEmpty()) {
            out.printf("  sources    %s%n", manifest.digitalSourceTypes().stream()
                    .map(C2paCli::shortType).collect(Collectors.joining(", ")));
        }
    }

    private static String shortType(String uri) {
        int cut = uri.lastIndexOf('/');
        return cut >= 0 ? uri.substring(cut + 1) : uri;
    }
}
