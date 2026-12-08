package com.aayushmiglani.c2pa.internal;

import com.sun.jna.Pointer;
import com.aayushmiglani.c2pa.C2paException;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.SeekableByteChannel;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

final class StreamBridge {

    private static final Map<Long, SeekableByteChannel> CHANNELS = new ConcurrentHashMap<>();
    private static final AtomicLong IDS = new AtomicLong(1);

    private static final NativeC2pa.ReadCallback READ = StreamBridge::read;
    private static final NativeC2pa.SeekCallback SEEK = StreamBridge::seek;
    private static final NativeC2pa.WriteCallback WRITE = (context, data, length) -> -1L;
    private static final NativeC2pa.FlushCallback FLUSH = context -> 0L;

    private StreamBridge() {
    }

    static final class Handle implements AutoCloseable {
        private final long id;
        private final Pointer stream;

        private Handle(long id, Pointer stream) {
            this.id = id;
            this.stream = stream;
        }

        Pointer stream() {
            return stream;
        }

        @Override
        public void close() {
            NativeC2pa.instance().c2pa_release_stream(stream);
            CHANNELS.remove(id);
        }
    }

    static Handle open(SeekableByteChannel channel) {
        long id = IDS.getAndIncrement();
        CHANNELS.put(id, channel);
        Pointer stream = NativeC2pa.instance().c2pa_create_stream(new Pointer(id), READ, SEEK, WRITE, FLUSH);
        if (stream == null) {
            CHANNELS.remove(id);
            throw new C2paException("Failed to create native stream: " + NativeC2pa.lastError());
        }
        return new Handle(id, stream);
    }

    private static SeekableByteChannel channel(Pointer context) {
        return CHANNELS.get(Pointer.nativeValue(context));
    }

    private static long read(Pointer context, Pointer data, long length) {
        SeekableByteChannel channel = channel(context);
        if (channel == null || data == null || length < 0) {
            return fail("Io: unknown stream");
        }
        if (length == 0) {
            return 0;
        }
        try {
            ByteBuffer buffer = data.getByteBuffer(0, length);
            int total = 0;
            while (buffer.hasRemaining()) {
                int count = channel.read(buffer);
                if (count < 0) {
                    break;
                }
                total += count;
            }
            return total;
        } catch (IOException | RuntimeException e) {
            return fail("Io: " + e.getMessage());
        }
    }

    private static long seek(Pointer context, long offset, int mode) {
        SeekableByteChannel channel = channel(context);
        if (channel == null) {
            return fail("Io: unknown stream");
        }
        try {
            long base = switch (mode) {
                case 0 -> 0L;
                case 1 -> channel.position();
                case 2 -> channel.size();
                default -> -1L;
            };
            long target = base + offset;
            if (base < 0 || target < 0) {
                return fail("Io: invalid seek");
            }
            channel.position(target);
            return target;
        } catch (IOException | RuntimeException e) {
            return fail("Io: " + e.getMessage());
        }
    }

    private static long fail(String message) {
        NativeC2pa.instance().c2pa_error_set_last(message);
        return -1L;
    }
}
