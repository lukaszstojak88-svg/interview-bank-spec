package com.interviewbank.claude.prompt;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/**
 * Loads prompt templates from {@code classpath:prompts/<name>.txt} and fills {@code {{variable}}}
 * placeholders. User and database content is placed inside XML tags in the template; before it is
 * inserted, every closing sequence of those tags is removed from it, so the content cannot leave its tag
 * (claude_integration.md section 6).
 */
@Component
public class PromptTemplates {

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\{\\s*([a-zA-Z0-9_]+)\\s*}}");
    private static final Pattern CLOSING_TAG = Pattern.compile("</\\s*([a-zA-Z_][a-zA-Z0-9_\\-]*)\\s*>");

    private final Map<String, String> cache = new ConcurrentHashMap<>();

    /** Renders template {@code name} with the given variables; a missing variable is an error. */
    public String render(String name, Map<String, String> variables) {
        String template = cache.computeIfAbsent(name, PromptTemplates::load);
        Set<String> tags = closingTags(template);
        Matcher matcher = PLACEHOLDER.matcher(template);
        StringBuilder out = new StringBuilder();
        while (matcher.find()) {
            String key = matcher.group(1);
            String value = variables.get(key);
            if (value == null) {
                throw new IllegalArgumentException("Missing prompt variable '" + key + "' in template " + name);
            }
            matcher.appendReplacement(out, Matcher.quoteReplacement(sanitize(value, tags)));
        }
        matcher.appendTail(out);
        return out.toString();
    }

    /** Removes closing sequences of the given tags (case-insensitive, tolerant of whitespace) until none is left. */
    static String sanitize(String value, Set<String> tags) {
        if (tags.isEmpty()) {
            return value;
        }
        Pattern closing = Pattern.compile(
                "<\\s*/\\s*(?:" + String.join("|", tags.stream().map(Pattern::quote).toList()) + ")\\s*>",
                Pattern.CASE_INSENSITIVE);
        String previous;
        String current = value;
        do {
            previous = current;
            current = closing.matcher(current).replaceAll("");
        } while (!current.equals(previous));
        return current;
    }

    static Set<String> closingTags(String template) {
        Set<String> tags = new LinkedHashSet<>();
        Matcher matcher = CLOSING_TAG.matcher(template);
        while (matcher.find()) {
            tags.add(matcher.group(1));
        }
        return tags;
    }

    private static String load(String name) {
        ClassPathResource resource = new ClassPathResource("prompts/" + name + ".txt");
        try (InputStream in = resource.getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot load prompt template " + name, e);
        }
    }
}
