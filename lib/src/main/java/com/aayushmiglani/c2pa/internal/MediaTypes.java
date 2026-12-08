package com.aayushmiglani.c2pa.internal;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

public final class MediaTypes {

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
            Map.entry("svg", "image/svg+xml"),
            Map.entry("dng", "image/x-adobe-dng"),
            Map.entry("mp4", "video/mp4"),
            Map.entry("mov", "video/quicktime"));

    private MediaTypes() {
    }

    public static Optional<String> detect(Path file) throws IOException {
        byte[] header = new byte[32];
        int length;
        try (InputStream in = Files.newInputStream(file)) {
            length = in.readNBytes(header, 0, header.length);
        }
        return sniff(header, length).or(() -> fromFileName(file.getFileName() == null ? "" : file.getFileName().toString()));
    }

    public static Optional<String> detect(byte[] data) {
        return sniff(data, Math.min(data.length, 32));
    }

    static Optional<String> fromFileName(String name) {
        int dot = name.lastIndexOf('.');
        if (dot < 0) {
            return Optional.empty();
        }
        return Optional.ofNullable(EXTENSIONS.get(name.substring(dot + 1).toLowerCase(Locale.ROOT)));
    }

    private static Optional<String> sniff(byte[] h, int n) {
        if (n >= 3 && (h[0] & 0xFF) == 0xFF && (h[1] & 0xFF) == 0xD8 && (h[2] & 0xFF) == 0xFF) {
            return Optional.of("image/jpeg");
        }
        if (n >= 8 && (h[0] & 0xFF) == 0x89 && ascii(h, 1, 3).equals("PNG")) {
            return Optional.of("image/png");
        }
        if (n >= 12 && ascii(h, 0, 4).equals("RIFF") && ascii(h, 8, 4).equals("WEBP")) {
            return Optional.of("image/webp");
        }
        if (n >= 5 && ascii(h, 0, 5).equals("%PDF-")) {
            return Optional.of("application/pdf");
        }
        if (n >= 4 && ascii(h, 0, 4).startsWith("GIF8")) {
            return Optional.of("image/gif");
        }
        if (n >= 4 && (ascii(h, 0, 4).equals("II*\0") || ascii(h, 0, 4).equals("MM\0*"))) {
            return Optional.of("image/tiff");
        }
        if (n >= 12 && ascii(h, 4, 4).equals("ftyp")) {
            String brand = ascii(h, 8, 4);
            return Optional.of(switch (brand) {
                case "avif", "avis" -> "image/avif";
                case "heic", "heix", "heim", "heis" -> "image/heic";
                case "mif1", "msf1" -> "image/heif";
                case "qt  " -> "video/quicktime";
                default -> "video/mp4";
            });
        }
        return Optional.empty();
    }

    private static String ascii(byte[] data, int offset, int length) {
        return new String(data, offset, length, StandardCharsets.ISO_8859_1);
    }
}
