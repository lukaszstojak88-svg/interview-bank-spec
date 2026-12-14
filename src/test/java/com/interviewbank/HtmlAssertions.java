package com.interviewbank;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Small helpers to inspect rendered HTML without an HTML parser dependency. */
public final class HtmlAssertions {

    private static final Pattern HTML_LANG = Pattern.compile("<html[^>]*\\blang=\"([^\"]*)\"");
    private static final Pattern TAG = Pattern.compile("<(\\w+)\\b([^>]*)>");

    private HtmlAssertions() {
    }

    public static String htmlLang(String html) {
        Matcher matcher = HTML_LANG.matcher(html);
        assertThat(matcher.find()).as("<html lang> present").isTrue();
        return matcher.group(1);
    }

    /** Opening tags (name + attributes) whose attributes contain all given fragments, e.g. {@code hreflang="en"}. */
    public static List<String> tags(String html, String tagName, String... attributeFragments) {
        List<String> result = new ArrayList<>();
        Matcher matcher = TAG.matcher(html);
        while (matcher.find()) {
            if (!matcher.group(1).equalsIgnoreCase(tagName)) {
                continue;
            }
            String attributes = matcher.group(2);
            boolean all = true;
            for (String fragment : attributeFragments) {
                all &= attributes.contains(fragment);
            }
            if (all) {
                result.add(matcher.group(0));
            }
        }
        return result;
    }

    /** Value of an attribute in a single opening tag, with HTML entities for '&' decoded. */
    public static String attr(String tag, String name) {
        Matcher matcher = Pattern.compile("\\b" + Pattern.quote(name) + "=\"([^\"]*)\"").matcher(tag);
        assertThat(matcher.find()).as("attribute %s in %s", name, tag).isTrue();
        return matcher.group(1).replace("&amp;", "&");
    }

    /** Text of the first element with the given tag name (tags inside removed, whitespace collapsed). */
    public static String firstText(String html, String tagName) {
        Matcher matcher = Pattern.compile("<" + tagName + "\\b[^>]*>(.*?)</" + tagName + ">", Pattern.DOTALL).matcher(html);
        assertThat(matcher.find()).as("<%s> present", tagName).isTrue();
        return matcher.group(1).replaceAll("<[^>]+>", " ").replaceAll("\\s+", " ").trim();
    }

    /** Fails when Thymeleaf rendered a missing message key ("??key_locale??"). */
    public static void assertNoMissingMessages(String html) {
        assertThat(html).doesNotContainPattern("\\?\\?[\\w.\\-]+_\\w+\\?\\?");
    }
}
