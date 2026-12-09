package dev.miglani.c2pa.internal;

import dev.miglani.c2pa.AiSignal;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.SeekableByteChannel;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class MetadataScanner {

    private static final int CHUNK_BYTES = 1 << 20;
    private static final int OVERLAP_BYTES = 16 * 1024;

    private static final Pattern XMP_SOURCE_TYPE = Pattern.compile(
            "[A-Za-z0-9_]+:DigitalSourceType\\s*(?:=\\s*[\"']([^\"'<>]{1,300})[\"']"
                    + "|>\\s*([^<\\s]{1,300})\\s*<"
                    + "|\\s+rdf:resource\\s*=\\s*[\"']([^\"'<>]{1,300})[\"'])");

    private static final Pattern WEBUI_PARAMETERS = Pattern.compile(
            "Steps: \\d{1,4}, Sampler: [^\\n]{1,300}?CFG scale: [\\d.]{1,8}, Seed: -?\\d{1,20}");

    private static final String WEBUI_AGENT = "Stable Diffusion WebUI (AUTOMATIC1111/Forge)";

    private MetadataScanner() {
    }

    static List<AiSignal> scan(SeekableByteChannel channel, String mediaType) throws IOException {
        Set<AiSignal> signals = new LinkedHashSet<>();
        if (mediaType.equals("image/png")) {
            PngTextChunks.scan(channel).forEach(hint -> signals.add(generatorSignal("png.text." + hint.keyword(),
                    hint.generator())));
        }
        long size = channel.size();
        for (long start = 0; start < size; start += CHUNK_BYTES) {
            String window = window(channel, start, (int) Math.min(CHUNK_BYTES + OVERLAP_BYTES, size - start));
            xmpSignals(window, signals);
            if (!hasGenerator(signals, WEBUI_AGENT) && WEBUI_PARAMETERS.matcher(window).find()) {
                signals.add(generatorSignal("embedded.parameters", WEBUI_AGENT));
            }
        }
        return List.copyOf(signals);
    }

    private static boolean hasGenerator(Set<AiSignal> signals, String generator) {
        return signals.stream().anyMatch(signal -> signal.softwareAgent().filter(generator::equals).isPresent());
    }

    private static void xmpSignals(String window, Set<AiSignal> signals) {
        Matcher matcher = XMP_SOURCE_TYPE.matcher(window);
        while (matcher.find()) {
            String value = Optional.ofNullable(matcher.group(1))
                    .or(() -> Optional.ofNullable(matcher.group(2)))
                    .orElse(matcher.group(3))
                    .strip();
            SourceTypes.aiKind(value).ifPresent(kind -> signals.add(new AiSignal(kind, AiSignal.Source.XMP_METADATA,
                    "xmp.Iptc4xmpExt:DigitalSourceType", value, Optional.empty(), Optional.empty(), Optional.empty(),
                    false, Optional.empty(), Optional.empty(), OptionalDouble.empty())));
        }
    }

    private static AiSignal generatorSignal(String action, String generator) {
        return new AiSignal(AiSignal.Kind.GENERATED, AiSignal.Source.GENERATOR_METADATA, action,
                SourceTypes.canonical(AiSignal.Kind.GENERATED), Optional.of(generator), Optional.empty(),
                Optional.empty(), false, Optional.empty(), Optional.empty(), OptionalDouble.empty());
    }

    private static String window(SeekableByteChannel channel, long start, int length) throws IOException {
        ByteBuffer buffer = ByteBuffer.allocate(length);
        channel.position(start);
        while (buffer.hasRemaining()) {
            if (channel.read(buffer) <= 0) {
                break;
            }
        }
        ByteArrayOutputStream withoutNul = new ByteArrayOutputStream(buffer.position());
        byte[] data = buffer.array();
        for (int i = 0; i < buffer.position(); i++) {
            if (data[i] != 0) {
                withoutNul.write(data[i]);
            }
        }
        return withoutNul.toString(StandardCharsets.ISO_8859_1);
    }
}
