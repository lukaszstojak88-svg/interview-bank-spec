package com.interviewbank.draw.web;

import com.interviewbank.draw.service.export.ExportFile;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;

/** A file response shared by the REST and MVC export endpoints. */
final class Downloads {

    private Downloads() {
    }

    static ResponseEntity<Object> attachment(ExportFile file) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(file.filename()).build().toString())
                .contentType(file.format().mediaType())
                .body(file.body());
    }
}
