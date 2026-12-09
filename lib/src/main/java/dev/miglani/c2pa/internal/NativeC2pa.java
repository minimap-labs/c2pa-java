package dev.miglani.c2pa.internal;

import com.sun.jna.Callback;
import com.sun.jna.Library;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import dev.miglani.c2pa.C2paException;
import java.nio.charset.StandardCharsets;
import java.util.Map;

public interface NativeC2pa extends Library {

    String LIBRARY_NAME = "c2pa_c";
    String PATH_PROPERTY = "c2pa.native.library";
    String PATH_ENV = "C2PA_NATIVE_LIBRARY";

    interface ReadCallback extends Callback {
        long invoke(Pointer context, Pointer data, long length);
    }

    interface SeekCallback extends Callback {
        long invoke(Pointer context, long offset, int mode);
    }

    interface WriteCallback extends Callback {
        long invoke(Pointer context, Pointer data, long length);
    }

    interface FlushCallback extends Callback {
        long invoke(Pointer context);
    }

    Pointer c2pa_version();

    Pointer c2pa_error();

    int c2pa_error_set_last(String message);

    int c2pa_free(Pointer pointer);

    Pointer c2pa_settings_new();

    int c2pa_settings_update_from_string(Pointer settings, String settingsText, String format);

    Pointer c2pa_context_builder_new();

    int c2pa_context_builder_set_settings(Pointer builder, Pointer settings);

    Pointer c2pa_context_builder_build(Pointer builder);

    Pointer c2pa_reader_from_context(Pointer context);

    Pointer c2pa_reader_with_stream(Pointer reader, String format, Pointer stream);

    Pointer c2pa_reader_with_fragment(Pointer reader, String format, Pointer stream, Pointer fragment);

    Pointer c2pa_reader_json(Pointer reader);

    Pointer c2pa_create_stream(Pointer context, ReadCallback reader, SeekCallback seeker, WriteCallback writer, FlushCallback flusher);

    void c2pa_release_stream(Pointer stream);

    static NativeC2pa instance() {
        return Holder.INSTANCE;
    }

    static String takeString(Pointer pointer) {
        if (pointer == null) {
            return null;
        }
        try {
            return pointer.getString(0, StandardCharsets.UTF_8.name());
        } finally {
            instance().c2pa_free(pointer);
        }
    }

    static String lastError() {
        String message = takeString(instance().c2pa_error());
        return message == null ? "Other: unknown native error" : message;
    }

    final class Holder {
        private static final NativeC2pa INSTANCE = load();

        private Holder() {
        }

        private static NativeC2pa load() {
            Map<String, Object> options = Map.of(Library.OPTION_STRING_ENCODING, StandardCharsets.UTF_8.name());
            String explicit = System.getProperty(PATH_PROPERTY, System.getenv(PATH_ENV));
            try {
                return Native.load(explicit == null || explicit.isBlank() ? LIBRARY_NAME : explicit, NativeC2pa.class, options);
            } catch (UnsatisfiedLinkError e) {
                throw new C2paException("Unable to load the c2pa native library for platform "
                        + com.sun.jna.Platform.RESOURCE_PREFIX
                        + ". Bundled platforms: darwin-aarch64, darwin-x86-64, linux-x86-64, linux-aarch64 (glibc 2.34+),"
                        + " win32-x86-64, win32-aarch64. Set -D"
                        + PATH_PROPERTY + " or " + PATH_ENV + " to an explicit libc2pa_c path.", e);
            }
        }
    }
}
