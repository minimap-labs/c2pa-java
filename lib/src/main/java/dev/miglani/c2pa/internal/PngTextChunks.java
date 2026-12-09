package dev.miglani.c2pa.internal;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.SeekableByteChannel;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

final class PngTextChunks {

    record GeneratorHint(String keyword, String generator) {
    }

    private static final int SIGNATURE_BYTES = 8;
    private static final int PREVIEW_BYTES = 256;
    private static final int MAX_CHUNKS = 100_000;

    private static final Map<String, String> KEYWORD_GENERATORS = Map.of(
            "parameters", "Stable Diffusion WebUI (AUTOMATIC1111/Forge)",
            "workflow", "ComfyUI",
            "invokeai_metadata", "InvokeAI",
            "invokeai_graph", "InvokeAI",
            "sd-metadata", "InvokeAI",
            "Dream", "InvokeAI",
            "fooocus_scheme", "Fooocus");

    private PngTextChunks() {
    }

    static List<GeneratorHint> scan(SeekableByteChannel channel) throws IOException {
        List<GeneratorHint> hints = new ArrayList<>();
        long position = SIGNATURE_BYTES;
        long size = channel.size();
        for (int count = 0; count < MAX_CHUNKS && position + 8 <= size; count++) {
            ByteBuffer header = readFully(channel, position, 8);
            if (header.limit() < 8) {
                break;
            }
            long length = Integer.toUnsignedLong(header.getInt(0));
            String type = new String(header.array(), 4, 4, StandardCharsets.ISO_8859_1);
            if (type.equals("IEND")) {
                break;
            }
            if (type.equals("tEXt") || type.equals("iTXt") || type.equals("zTXt")) {
                ByteBuffer preview = readFully(channel, position + 8, (int) Math.min(length, PREVIEW_BYTES));
                hint(type, preview).ifPresent(hints::add);
            }
            position += 12 + length;
        }
        return List.copyOf(hints);
    }

    private static Optional<GeneratorHint> hint(String type, ByteBuffer preview) {
        byte[] data = preview.array();
        int nul = indexOf(data, preview.limit(), 0);
        if (nul <= 0) {
            return Optional.empty();
        }
        String keyword = new String(data, 0, nul, StandardCharsets.ISO_8859_1);
        String value = type.equals("tEXt")
                ? new String(data, nul + 1, preview.limit() - nul - 1, StandardCharsets.ISO_8859_1).strip()
                : "";
        if (KEYWORD_GENERATORS.containsKey(keyword)) {
            return Optional.of(new GeneratorHint(keyword, KEYWORD_GENERATORS.get(keyword)));
        }
        if (keyword.equals("prompt") && value.startsWith("{")
                && (value.contains("class_type") || value.contains("\"inputs\""))) {
            return Optional.of(new GeneratorHint(keyword, "ComfyUI"));
        }
        if (keyword.equals("Software") && value.startsWith("NovelAI")) {
            return Optional.of(new GeneratorHint(keyword, "NovelAI"));
        }
        return Optional.empty();
    }

    private static ByteBuffer readFully(SeekableByteChannel channel, long position, int length) throws IOException {
        ByteBuffer buffer = ByteBuffer.allocate(length);
        channel.position(position);
        while (buffer.hasRemaining()) {
            if (channel.read(buffer) <= 0) {
                break;
            }
        }
        buffer.flip();
        return buffer;
    }

    private static int indexOf(byte[] data, int limit, int value) {
        for (int i = 0; i < limit; i++) {
            if (data[i] == value) {
                return i;
            }
        }
        return -1;
    }
}
