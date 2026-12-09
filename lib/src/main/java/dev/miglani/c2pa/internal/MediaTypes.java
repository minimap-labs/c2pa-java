package dev.miglani.c2pa.internal;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

public final class MediaTypes {

    private static final int HEADER_BYTES = 512;
    private static final String ZIP = "application/zip";

    private static final Map<String, String> EXTENSIONS = Map.ofEntries(
            Map.entry("jpg", "image/jpeg"),
            Map.entry("jpeg", "image/jpeg"),
            Map.entry("png", "image/png"),
            Map.entry("webp", "image/webp"),
            Map.entry("pdf", "application/pdf"),
            Map.entry("gif", "image/gif"),
            Map.entry("tif", "image/tiff"),
            Map.entry("tiff", "image/tiff"),
            Map.entry("heic", "image/heic"),
            Map.entry("heif", "image/heif"),
            Map.entry("avif", "image/avif"),
            Map.entry("jxl", "image/jxl"),
            Map.entry("svg", "image/svg+xml"),
            Map.entry("dng", "image/x-adobe-dng"),
            Map.entry("arw", "image/x-sony-arw"),
            Map.entry("nef", "image/x-nikon-nef"),
            Map.entry("mp4", "video/mp4"),
            Map.entry("m4v", "video/mp4"),
            Map.entry("mov", "video/quicktime"),
            Map.entry("avi", "video/avi"),
            Map.entry("m4a", "audio/mp4"),
            Map.entry("mp3", "audio/mpeg"),
            Map.entry("wav", "audio/wav"),
            Map.entry("flac", "audio/flac"),
            Map.entry("txt", "text/plain"),
            Map.entry("md", "text/markdown"),
            Map.entry("zip", ZIP),
            Map.entry("epub", "application/epub+zip"),
            Map.entry("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
            Map.entry("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
            Map.entry("pptx", "application/vnd.openxmlformats-officedocument.presentationml.presentation"),
            Map.entry("odt", "application/vnd.oasis.opendocument.text"),
            Map.entry("ods", "application/vnd.oasis.opendocument.spreadsheet"),
            Map.entry("odp", "application/vnd.oasis.opendocument.presentation"));

    private MediaTypes() {
    }

    public static Optional<String> detect(Path file) throws IOException {
        byte[] header = new byte[HEADER_BYTES];
        int length;
        try (InputStream in = Files.newInputStream(file)) {
            length = in.readNBytes(header, 0, header.length);
        }
        String name = file.getFileName() == null ? "" : file.getFileName().toString();
        Optional<String> sniffed = sniff(header, length);
        if (sniffed.filter(ZIP::equals).isPresent()) {
            return fromFileName(name).or(() -> sniffed);
        }
        return sniffed.or(() -> fromFileName(name));
    }

    public static Optional<String> detect(byte[] data) {
        return sniff(data, Math.min(data.length, HEADER_BYTES));
    }

    static Optional<String> fromFileName(String name) {
        int dot = name.lastIndexOf('.');
        if (dot < 0) {
            return Optional.empty();
        }
        return Optional.ofNullable(EXTENSIONS.get(name.substring(dot + 1).toLowerCase(Locale.ROOT)));
    }

    private static Optional<String> sniff(byte[] h, int n) {
        return sniffImage(h, n)
                .or(() -> sniffContainer(h, n))
                .or(() -> sniffAudio(h, n))
                .or(() -> sniffText(h, n));
    }

    private static Optional<String> sniffImage(byte[] h, int n) {
        if (n >= 3 && u(h, 0) == 0xFF && u(h, 1) == 0xD8 && u(h, 2) == 0xFF) {
            return Optional.of("image/jpeg");
        }
        if (n >= 8 && u(h, 0) == 0x89 && ascii(h, 1, 3).equals("PNG")) {
            return Optional.of("image/png");
        }
        if (n >= 4 && ascii(h, 0, 4).startsWith("GIF8")) {
            return Optional.of("image/gif");
        }
        if (n >= 4 && (ascii(h, 0, 4).equals("II*\0") || ascii(h, 0, 4).equals("MM\0*"))) {
            return Optional.of("image/tiff");
        }
        if (n >= 12 && ascii(h, 4, 8).equals("JXL \r\n\u0087\n")) {
            return Optional.of("image/jxl");
        }
        if (n >= 2 && u(h, 0) == 0xFF && u(h, 1) == 0x0A) {
            return Optional.of("image/jxl");
        }
        return Optional.empty();
    }

    private static Optional<String> sniffContainer(byte[] h, int n) {
        if (n >= 12 && ascii(h, 0, 4).equals("RIFF")) {
            return switch (ascii(h, 8, 4)) {
                case "WEBP" -> Optional.of("image/webp");
                case "WAVE" -> Optional.of("audio/wav");
                case "AVI " -> Optional.of("video/avi");
                default -> Optional.empty();
            };
        }
        if (n >= 5 && ascii(h, 0, 5).equals("%PDF-")) {
            return Optional.of("application/pdf");
        }
        if (n >= 4 && ascii(h, 0, 4).equals("PK\u0003\u0004")) {
            return Optional.of(ZIP);
        }
        if (n >= 12 && ascii(h, 4, 4).equals("ftyp")) {
            return Optional.of(switch (ascii(h, 8, 4)) {
                case "avif", "avis" -> "image/avif";
                case "heic", "heix", "heim", "heis" -> "image/heic";
                case "mif1", "msf1" -> "image/heif";
                case "qt  " -> "video/quicktime";
                case "M4A ", "M4B ", "M4P " -> "audio/mp4";
                default -> "video/mp4";
            });
        }
        return Optional.empty();
    }

    private static Optional<String> sniffAudio(byte[] h, int n) {
        if (n >= 4 && ascii(h, 0, 4).equals("fLaC")) {
            return Optional.of("audio/flac");
        }
        if (n >= 3 && ascii(h, 0, 3).equals("ID3")) {
            return Optional.of("audio/mpeg");
        }
        if (n >= 2 && u(h, 0) == 0xFF && (u(h, 1) & 0xE0) == 0xE0 && (u(h, 1) & 0x06) != 0) {
            return Optional.of("audio/mpeg");
        }
        return Optional.empty();
    }

    private static Optional<String> sniffText(byte[] h, int n) {
        boolean bom = n >= 3 && u(h, 0) == 0xEF && u(h, 1) == 0xBB && u(h, 2) == 0xBF;
        if (bom && n >= 5 && ((u(h, 3) == 0xEF && u(h, 4) == 0xB8) || (u(h, 3) == 0xF3 && u(h, 4) == 0xA0))) {
            return Optional.of("text/plain");
        }
        String text = new String(h, bom ? 3 : 0, Math.max(0, n - (bom ? 3 : 0)), StandardCharsets.UTF_8).stripLeading();
        if (text.startsWith("<svg") || (text.startsWith("<?xml") && text.contains("<svg"))) {
            return Optional.of("image/svg+xml");
        }
        return Optional.empty();
    }

    private static int u(byte[] data, int index) {
        return data[index] & 0xFF;
    }

    private static String ascii(byte[] data, int offset, int length) {
        return new String(data, offset, length, StandardCharsets.ISO_8859_1);
    }
}
