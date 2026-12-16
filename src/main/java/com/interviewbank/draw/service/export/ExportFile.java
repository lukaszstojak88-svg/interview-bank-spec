package com.interviewbank.draw.service.export;

/** A file to download: its name, format and body (Markdown text or a {@link QuestionSetExport} for JSON). */
public record ExportFile(String filename, ExportFormat format, Object body) {
}
