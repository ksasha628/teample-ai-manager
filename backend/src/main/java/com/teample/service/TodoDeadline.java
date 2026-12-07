package com.teample.service;

import java.time.LocalDate;
import java.time.DateTimeException;
import java.util.regex.Pattern;

/** Preserve unparseable source text instead of treating a stated deadline as absent. */
final class TodoDeadline {
    private TodoDeadline() {}

    static boolean isMissing(String value) {
        return value == null || value.isBlank()
                || value.trim().matches("(?i)미정|미지정|기한 미정|없음|none|null|tbd");
    }

    static LocalDate parse(String value, LocalDate meetingDate) {
        if (isMissing(value)) return null;
        String text = value.trim();
        if (meetingDate != null) {
            if (text.matches("오늘(까지)?")) return meetingDate;
            if (text.matches("내일(까지)?")) return meetingDate.plusDays(1);
            if (text.matches("모레(까지)?")) return meetingDate.plusDays(2);
        }
        var full = Pattern.compile("^(\\d{4})\\s*[-./년]\\s*(\\d{1,2})\\s*[-./월]\\s*(\\d{1,2})(?:일|\\.)?(?:\\s*까지|[T ].*)?$").matcher(text);
        try {
            if (full.matches()) return LocalDate.of(Integer.parseInt(full.group(1)), Integer.parseInt(full.group(2)), Integer.parseInt(full.group(3)));
            var partial = Pattern.compile("^(\\d{1,2})\\s*[/월.-]\\s*(\\d{1,2})(?:일|\\.)?(?:\\s*까지)?$").matcher(text);
            if (meetingDate != null && partial.matches()) {
                return LocalDate.of(meetingDate.getYear(), Integer.parseInt(partial.group(1)), Integer.parseInt(partial.group(2)));
            }
        } catch (DateTimeException ignored) {
            // Keep the original text for the user to correct.
        }
        return null;
    }

    static String normalize(String value, LocalDate meetingDate) {
        if (isMissing(value)) return null;
        LocalDate date = parse(value, meetingDate);
        return date != null ? date.toString() : value.trim();
    }
}
