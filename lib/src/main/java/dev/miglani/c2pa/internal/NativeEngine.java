package dev.miglani.c2pa.internal;

import com.sun.jna.Pointer;
import dev.miglani.c2pa.C2paException;
import dev.miglani.c2pa.C2paOptions;
import dev.miglani.c2pa.C2paResult;
import dev.miglani.c2pa.Evidence;
import dev.miglani.c2pa.ValidationState;
import dev.miglani.c2pa.Verdict;
import java.nio.channels.SeekableByteChannel;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class NativeEngine implements AutoCloseable {

    private static final String UNPARSEABLE_ASSET = "asset could not be parsed";
    private static final Pattern REMOTE_URL = Pattern.compile("(https?://\\S+)");

    private final NativeC2pa lib;
    private final Pointer context;
    private final boolean includeJson;

    public NativeEngine(C2paOptions options) {
        this.lib = NativeC2pa.instance();
        this.includeJson = options.includeManifestStoreJson();
        this.context = buildContext(lib, SettingsJson.from(options));
    }

    public static String nativeVersion() {
        String version = NativeC2pa.takeString(NativeC2pa.instance().c2pa_version());
        return version == null ? "unknown" : version;
    }

    public C2paResult read(SeekableByteChannel channel, String mediaType) {
        Pointer reader = newReader();
        Pointer configured;
        try (StreamBridge.Handle handle = StreamBridge.open(channel)) {
            configured = lib.c2pa_reader_with_stream(reader, mediaType, handle.stream());
        }
        return readConfigured(configured);
    }

    public C2paResult readFragment(SeekableByteChannel initSegment, SeekableByteChannel fragment, String mediaType) {
        Pointer reader = newReader();
        Pointer configured;
        try (StreamBridge.Handle init = StreamBridge.open(initSegment);
             StreamBridge.Handle part = StreamBridge.open(fragment)) {
            configured = lib.c2pa_reader_with_fragment(reader, mediaType, init.stream(), part.stream());
        }
        return readConfigured(configured);
    }

    private Pointer newReader() {
        Pointer reader = lib.c2pa_reader_from_context(context);
        if (reader == null) {
            throw new C2paException("Failed to create native reader: " + NativeC2pa.lastError());
        }
        return reader;
    }

    private C2paResult readConfigured(Pointer configured) {
        if (configured == null) {
            return fromError(NativeC2pa.lastError());
        }
        try {
            String json = NativeC2pa.takeString(lib.c2pa_reader_json(configured));
            if (json == null) {
                return fromError(NativeC2pa.lastError());
            }
            return parse(json);
        } finally {
            lib.c2pa_free(configured);
        }
    }

    private C2paResult parse(String json) {
        try {
            return ManifestStoreParser.parse(json, includeJson);
        } catch (IllegalArgumentException e) {
            return failure(Verdict.INVALID_MANIFEST, ValidationState.INVALID, Optional.empty(),
                    "Unreadable manifest store JSON: " + e.getMessage());
        }
    }

    private static C2paResult fromError(String message) {
        if (message.contains(UNPARSEABLE_ASSET)) {
            return failure(Verdict.UNREADABLE_ASSET, ValidationState.NOT_PRESENT, Optional.empty(), message);
        }
        int colon = message.indexOf(':');
        String type = colon > 0 ? message.substring(0, colon).strip() : "Other";
        return switch (type) {
            case "ManifestNotFound" -> failure(Verdict.NO_MANIFEST, ValidationState.NOT_PRESENT, Optional.empty(), null);
            case "Remote" -> failure(Verdict.REMOTE_MANIFEST_NOT_FETCHED, ValidationState.NOT_PRESENT, remoteUrl(message), message);
            case "NotSupported" -> throw new C2paException("Unsupported media type: " + message);
            case "Io", "FileNotFound" -> throw new C2paException("I/O error while reading asset: " + message);
            default -> failure(Verdict.INVALID_MANIFEST, ValidationState.INVALID, Optional.empty(), message);
        };
    }

    private static Optional<String> remoteUrl(String message) {
        Matcher matcher = REMOTE_URL.matcher(message);
        return matcher.find() ? Optional.of(matcher.group(1)) : Optional.empty();
    }

    private static C2paResult failure(Verdict verdict, ValidationState state, Optional<String> remote, String error) {
        Evidence evidence = state == ValidationState.INVALID ? Evidence.INVALID_MANIFEST : Evidence.NONE;
        return new C2paResult(verdict, state, evidence, Optional.empty(), List.of(), List.of(), remote,
                Optional.ofNullable(error), Optional.empty());
    }

    private static Pointer buildContext(NativeC2pa lib, String settingsJson) {
        Pointer settings = lib.c2pa_settings_new();
        if (settings == null) {
            throw new C2paException("Failed to allocate native settings: " + NativeC2pa.lastError());
        }
        try {
            if (lib.c2pa_settings_update_from_string(settings, settingsJson, "json") != 0) {
                throw new C2paException("Invalid c2pa settings: " + NativeC2pa.lastError());
            }
            Pointer builder = lib.c2pa_context_builder_new();
            if (builder == null) {
                throw new C2paException("Failed to allocate native context builder: " + NativeC2pa.lastError());
            }
            if (lib.c2pa_context_builder_set_settings(builder, settings) != 0) {
                String error = NativeC2pa.lastError();
                lib.c2pa_free(builder);
                throw new C2paException("Failed to apply c2pa settings: " + error);
            }
            Pointer built = lib.c2pa_context_builder_build(builder);
            if (built == null) {
                throw new C2paException("Failed to build native context: " + NativeC2pa.lastError());
            }
            return built;
        } finally {
            lib.c2pa_free(settings);
        }
    }

    @Override
    public void close() {
        lib.c2pa_free(context);
    }
}
