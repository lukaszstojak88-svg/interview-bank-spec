package com.interviewbank.draw.web;

import com.interviewbank.draw.service.export.ExportFormat;
import org.springframework.core.convert.converter.Converter;
import org.springframework.stereotype.Component;

/** Reads {@code ?format=md|json}; an unknown value is a 400 (type mismatch) like any bad request parameter. */
@Component
public class ExportFormatConverter implements Converter<String, ExportFormat> {

    @Override
    public ExportFormat convert(String source) {
        return ExportFormat.fromValue(source);
    }
}
