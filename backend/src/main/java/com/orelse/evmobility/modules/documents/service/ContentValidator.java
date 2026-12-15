package com.orelse.evmobility.modules.documents.service;

import com.orelse.evmobility.exception.BadRequestException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;

/**
 * Validates uploads by their actual bytes, not by the declared type or extension.
 * Allowed: PDF, PNG, JPEG. PDFs with active content (JavaScript, launch actions, embedded files) are refused.
 */
@Component
public class ContentValidator {

    public static final String PDF = "application/pdf";
    public static final String PNG = "image/png";
    public static final String JPEG = "image/jpeg";

    private static final String[] PDF_ACTIVE_MARKERS = {"/JavaScript", "/JS", "/Launch", "/EmbeddedFile", "/RichMedia", "/XFA"};

    private final long maxBytes;

    public ContentValidator(@Value("${app.documents.max-size-bytes:26214400}") long maxBytes) {
        this.maxBytes = Math.min(maxBytes, 26_214_400L);
    }

    public long maxBytes() {
        return maxBytes;
    }

    /** Returns the detected content type, or throws 400 with a reason that never echoes file content. */
    public String validate(byte[] content, String originalFilename, Set<String> allowedTypes) {
        if (content == null || content.length == 0) {
            throw new BadRequestException("The file is empty.");
        }
        if (content.length > maxBytes) {
            throw new BadRequestException("The file is larger than " + (maxBytes / (1024 * 1024)) + " MB.");
        }
        String detected = detect(content);
        if (detected == null) {
            throw new BadRequestException("Only PDF, PNG and JPEG files are accepted.");
        }
        if (!allowedTypes.contains(detected)) {
            throw new BadRequestException("This document type accepts only: " + String.join(", ", allowedTypes.stream().map(ContentValidator::label).sorted().toList()) + ".");
        }
        String ext = extension(originalFilename);
        boolean extOk = switch (detected) {
            case PDF -> ext.equals("pdf");
            case PNG -> ext.equals("png");
            case JPEG -> ext.equals("jpg") || ext.equals("jpeg");
            default -> false;
        };
        if (!extOk) {
            throw new BadRequestException("The file extension does not match its content (" + label(detected) + ").");
        }
        if (PDF.equals(detected)) {
            String latin = new String(content, StandardCharsets.ISO_8859_1);
            for (String marker : PDF_ACTIVE_MARKERS) {
                int i = latin.indexOf(marker);
                while (i >= 0) {
                    int end = i + marker.length();
                    // "/JS" must not match "/JSomething" names; require a delimiter after the marker.
                    if (end >= latin.length() || !Character.isLetterOrDigit(latin.charAt(end))) {
                        throw new BadRequestException("PDF files with scripts, launch actions or embedded files are not accepted.");
                    }
                    i = latin.indexOf(marker, end);
                }
            }
        }
        return detected;
    }

    static String detect(byte[] b) {
        if (b.length >= 5 && b[0] == '%' && b[1] == 'P' && b[2] == 'D' && b[3] == 'F' && b[4] == '-') return PDF;
        if (b.length >= 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G'
                && b[4] == 0x0D && b[5] == 0x0A && b[6] == 0x1A && b[7] == 0x0A) return PNG;
        if (b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) return JPEG;
        return null;
    }

    static String extension(String filename) {
        if (filename == null) return "";
        int dot = filename.lastIndexOf('.');
        return dot < 0 ? "" : filename.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    static String label(String type) {
        return switch (type) {
            case PDF -> "PDF";
            case PNG -> "PNG";
            case JPEG -> "JPEG";
            default -> type;
        };
    }

    /** Keeps a display-safe file name: no path, no control characters, limited charset and length. */
    public static String safeFilename(String original, String detectedType) {
        String name = original == null ? "" : original.replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1);
        name = name.replaceAll("[^A-Za-z0-9._ -]", "_").replaceAll("\\s+", " ").trim();
        if (name.isEmpty() || name.startsWith(".")) {
            name = "document" + (PDF.equals(detectedType) ? ".pdf" : PNG.equals(detectedType) ? ".png" : ".jpg");
        }
        return name.length() > 120 ? name.substring(name.length() - 120) : name;
    }
}
