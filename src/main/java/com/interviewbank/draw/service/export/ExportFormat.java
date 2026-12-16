package com.interviewbank.draw.service.export;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.springframework.http.MediaType;

/** File formats of a set export (FR-022); the query value is the lower-case name ({@code md}, {@code json}). */
public enum ExportFormat {
    MD("md", new MediaType("text", "markdown", StandardCharsets.UTF_8)),
    JSON("json", MediaType.APPLICATION_JSON);

    private final String extension;
    private final MediaType mediaType;

    ExportFormat(String extension, MediaType mediaType) {
        this.extension = extension;
        this.mediaType = mediaType;
    }

    /** The format for a query value, case ignored. */
    public static ExportFormat fromValue(String value) {
        for (ExportFormat format : values()) {
            if (format.extension.equalsIgnoreCase(value.strip())) {
                return format;
            }
        }
        throw new IllegalArgumentException("Unknown export format: " + value.toLowerCase(Locale.ROOT));
    }

    public String extension() {
        return extension;
    }

    public MediaType mediaType() {
        return mediaType;
    }
}
