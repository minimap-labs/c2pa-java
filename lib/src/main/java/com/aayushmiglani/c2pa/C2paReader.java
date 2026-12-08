package com.aayushmiglani.c2pa;

import com.aayushmiglani.c2pa.internal.ByteArrayChannel;
import com.aayushmiglani.c2pa.internal.MediaTypes;
import com.aayushmiglani.c2pa.internal.NativeEngine;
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
        try {
            long size = Files.size(file);
            if (size > options.maxInputBytes()) {
                throw new C2paException("File exceeds maxInputBytes (" + size + " > " + options.maxInputBytes() + "): " + file);
            }
            String mediaType = MediaTypes.detect(file)
                    .orElseThrow(() -> new C2paException("Cannot determine media type of " + file));
            return read(file, mediaType);
        } catch (IOException e) {
            throw new C2paException("Failed to read " + file, e);
        }
    }

    public C2paResult read(Path file, String mediaType) {
        Objects.requireNonNull(file, "file");
        Objects.requireNonNull(mediaType, "mediaType");
        try (FileChannel channel = FileChannel.open(file, StandardOpenOption.READ)) {
            return withEngine(() -> engine.read(channel, mediaType));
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
        return withEngine(() -> engine.read(channel, mediaType));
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
