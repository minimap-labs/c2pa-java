package dev.miglani.c2pa.cli;

import dev.miglani.c2pa.AiSignal;
import dev.miglani.c2pa.C2paException;
import dev.miglani.c2pa.C2paOptions;
import dev.miglani.c2pa.C2paReader;
import dev.miglani.c2pa.C2paResult;
import dev.miglani.c2pa.ManifestInfo;
import dev.miglani.c2pa.TrustList;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;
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
        List<Path[]> fragments = new ArrayList<>();
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--official-trust-only" -> options = options.withTrustList(TrustList.official());
                case "--no-trust" -> options = options.withTrustList(TrustList.none());
                case "--remote" -> options = options.withRemoteManifestFetch(true);
                case "--network" -> options = options.withUnrestrictedNetwork();
                case "--no-metadata-scan" -> options = options.withUnsignedMetadataScan(false);
                case "--json" -> {
                    dumpJson = true;
                    options = options.withManifestStoreJson(true);
                }
                case "--fragment" -> {
                    if (i + 2 >= args.length) {
                        usage();
                    }
                    fragments.add(new Path[] {Path.of(args[i + 1]), Path.of(args[i + 2])});
                    i += 2;
                }
                default -> inputs.addAll(expand(Path.of(args[i])));
            }
        }
        if (inputs.isEmpty() && fragments.isEmpty()) {
            usage();
        }
        out.println("java " + System.getProperty("java.version") + " | " + C2paReader.nativeVersion());
        try (C2paReader reader = C2paReader.create(options)) {
            for (Path input : inputs) {
                inspect(out, input.getFileName().toString(), () -> reader.read(input), dumpJson);
            }
            for (Path[] pair : fragments) {
                inspect(out, pair[1].getFileName() + " (init " + pair[0].getFileName() + ")",
                        () -> reader.readFragment(pair[0], pair[1]), dumpJson);
            }
        }
    }

    private static void usage() {
        System.err.println("usage: c2pa-inspect [--official-trust-only|--no-trust] [--network] [--remote]"
                + " [--no-metadata-scan] [--json] [--fragment <init> <fragment>]... <file-or-dir>...");
        System.exit(2);
    }

    private static void inspect(PrintStream out, String name, Supplier<C2paResult> read, boolean dumpJson) {
        out.println();
        out.println("== " + name);
        long start = System.nanoTime();
        try {
            C2paResult result = read.get();
            print(out, result, (System.nanoTime() - start) / 1_000_000);
            if (dumpJson) {
                result.manifestStoreJson().ifPresent(out::println);
            }
        } catch (C2paException e) {
            out.println("  ERROR      " + e.getMessage());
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
        out.printf("  evidence   %s%n", result.evidence());
        out.printf("  validation %s%s (%d ms)%n", result.validationState(),
                result.isUntrustedSigner() ? " [signer not on trust list]" : "", millis);
        result.activeManifest().ifPresent(manifest -> printManifest(out, manifest));
        for (AiSignal signal : result.aiSignals()) {
            printSignal(out, signal);
        }
        if (!result.validationFailures().isEmpty()) {
            out.printf("  failures   %s%n", result.validationFailures().stream()
                    .map(issue -> issue.code()).distinct().collect(Collectors.joining(", ")));
        }
        result.remoteManifestUrl().ifPresent(url -> out.printf("  remote     %s%n", url));
        result.error().ifPresent(error -> out.printf("  error      %s%n", error));
    }

    private static void printSignal(PrintStream out, AiSignal signal) {
        String location = switch (signal.source()) {
            case C2PA_ACTION, C2PA_INGREDIENT -> signal.inActiveManifest()
                    ? "(active manifest)"
                    : "(ingredient " + signal.manifestLabel().orElse("-") + ")";
            default -> "(" + signal.source().name().toLowerCase(Locale.ROOT) + ")";
        };
        out.printf("  ai         %s %s %s agent=%s when=%s %s%n",
                signal.kind(), signal.action(), shortType(signal.digitalSourceType()),
                signal.softwareAgent().orElse("-"), signal.when().orElse("-"), location);
        signal.disclosure().ifPresent(d -> out.printf("    model    %s %s %s oversight=%s%n", d.modelType(),
                d.modelName().orElse("-"), d.modelIdentifier().orElse("-"), d.humanOversightLevel().orElse("-")));
        signal.changesJson().ifPresent(changes -> out.printf("    regions  %s%n", changes));
        if (signal.score().isPresent()) {
            out.printf("    score    %.3f%n", signal.score().getAsDouble());
        }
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
