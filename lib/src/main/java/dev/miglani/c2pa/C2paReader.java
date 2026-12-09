package dev.miglani.c2pa;

import dev.miglani.c2pa.internal.ByteArrayChannel;
import dev.miglani.c2pa.internal.Fallbacks;
import dev.miglani.c2pa.internal.MediaTypes;
import dev.miglani.c2pa.internal.NativeEngine;
import java.io.IOException;
import java.io.InputStream;
import java.nio.channels.FileChannel;
import java.nio.channels.SeekableByteChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Objects;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.function.Supplier;

public final class C2paReader implements AutoCloseable {

    private final C2paOptions options;
    private final NativeEngine engine;
    private final ReadWriteLock lock = new ReentrantReadWriteLock();
    private boolean closed;

    private C2paReader(C2paOptions options) {
        this.options = options;
        this.engine = new NativeEngine(options);
    }

    public static C2paReader create() {
        return create(C2paOptions.defaults());
    }

    public static C2paReader create(C2paOptions options) {
        return new C2paReader(Objects.requireNonNull(options, "options"));
    }

    public static String nativeVersion() {
        return NativeEngine.nativeVersion();
    }

    public C2paOptions options() {
        return options;
    }

    public C2paResult read(Path file) {
        Objects.requireNonNull(file, "file");
        return read(file, detectMediaType(file));
    }

    public C2paResult read(Path file, String mediaType) {
        Objects.requireNonNull(file, "file");
        Objects.requireNonNull(mediaType, "mediaType");
        checkSize(file);
        try (FileChannel channel = FileChannel.open(file, StandardOpenOption.READ)) {
            C2paResult result = withEngine(() -> engine.read(channel, mediaType));
            return Fallbacks.apply(result, fileContent(file), mediaType, options);
        } catch (IOException e) {
            throw new C2paException("Failed to read " + file, e);
        }
    }

    public C2paResult read(byte[] content) {
        Objects.requireNonNull(content, "content");
        String mediaType = MediaTypes.detect(content)
                .orElseThrow(() -> new C2paException("Cannot determine media type from content"));
        return read(content, mediaType);
    }

    public C2paResult read(byte[] content, String mediaType) {
        Objects.requireNonNull(content, "content");
        Objects.requireNonNull(mediaType, "mediaType");
        if (content.length > options.maxInputBytes()) {
            throw new C2paException("Content exceeds maxInputBytes (" + content.length + ")");
        }
        SeekableByteChannel channel = new ByteArrayChannel(content);
        C2paResult result = withEngine(() -> engine.read(channel, mediaType));
        return Fallbacks.apply(result, byteContent(content), mediaType, options);
    }

    public C2paResult read(InputStream in, String mediaType) {
        Objects.requireNonNull(in, "in");
        Objects.requireNonNull(mediaType, "mediaType");
        try {
            long limit = options.maxInputBytes();
            byte[] content = in.readNBytes((int) Math.min(limit + 1, Integer.MAX_VALUE - 8));
            if (content.length > limit) {
                throw new C2paException("Stream exceeds maxInputBytes (" + limit + ")");
            }
            return read(content, mediaType);
        } catch (IOException e) {
            throw new C2paException("Failed to read input stream", e);
        }
    }

    public C2paResult readFragment(Path initSegment, Path fragment) {
        Objects.requireNonNull(initSegment, "initSegment");
        return readFragment(initSegment, fragment, detectMediaType(initSegment));
    }

    public C2paResult readFragment(Path initSegment, Path fragment, String mediaType) {
        Objects.requireNonNull(initSegment, "initSegment");
        Objects.requireNonNull(fragment, "fragment");
        Objects.requireNonNull(mediaType, "mediaType");
        checkSize(initSegment);
        checkSize(fragment);
        try (FileChannel init = FileChannel.open(initSegment, StandardOpenOption.READ);
             FileChannel part = FileChannel.open(fragment, StandardOpenOption.READ)) {
            return withEngine(() -> engine.readFragment(init, part, mediaType));
        } catch (IOException e) {
            throw new C2paException("Failed to read fragment " + fragment + " with init segment " + initSegment, e);
        }
    }

    public C2paResult readFragment(byte[] initSegment, byte[] fragment, String mediaType) {
        Objects.requireNonNull(initSegment, "initSegment");
        Objects.requireNonNull(fragment, "fragment");
        Objects.requireNonNull(mediaType, "mediaType");
        if ((long) initSegment.length + fragment.length > options.maxInputBytes()) {
            throw new C2paException("Init segment and fragment exceed maxInputBytes ("
                    + ((long) initSegment.length + fragment.length) + ")");
        }
        return withEngine(() -> engine.readFragment(new ByteArrayChannel(initSegment), new ByteArrayChannel(fragment),
                mediaType));
    }

    private String detectMediaType(Path file) {
        try {
            return MediaTypes.detect(file)
                    .orElseThrow(() -> new C2paException("Cannot determine media type of " + file));
        } catch (IOException e) {
            throw new C2paException("Failed to read " + file, e);
        }
    }

    private void checkSize(Path file) {
        try {
            long size = Files.size(file);
            if (size > options.maxInputBytes()) {
                throw new C2paException("File exceeds maxInputBytes (" + size + " > " + options.maxInputBytes() + "): " + file);
            }
        } catch (IOException e) {
            throw new C2paException("Failed to read " + file, e);
        }
    }

    private static Fallbacks.Content fileContent(Path file) {
        return new Fallbacks.Content() {
            @Override
            public SeekableByteChannel open() throws IOException {
                return FileChannel.open(file, StandardOpenOption.READ);
            }

            @Override
            public byte[] bytes() throws IOException {
                return Files.readAllBytes(file);
            }
        };
    }

    private static Fallbacks.Content byteContent(byte[] content) {
        return new Fallbacks.Content() {
            @Override
            public SeekableByteChannel open() {
                return new ByteArrayChannel(content);
            }

            @Override
            public byte[] bytes() {
                return content.clone();
            }
        };
    }

    private C2paResult withEngine(Supplier<C2paResult> action) {
        lock.readLock().lock();
        try {
            if (closed) {
                throw new IllegalStateException("C2paReader is closed");
            }
            return action.get();
        } finally {
            lock.readLock().unlock();
        }
    }

    @Override
    public void close() {
        lock.writeLock().lock();
        try {
            if (!closed) {
                closed = true;
                engine.close();
            }
        } finally {
            lock.writeLock().unlock();
        }
    }
}
