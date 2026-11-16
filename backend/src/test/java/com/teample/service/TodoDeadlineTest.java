package com.teample.service;

import org.junit.jupiter.api.Test;
import java.time.LocalDate;
import static org.assertj.core.api.Assertions.assertThat;

class TodoDeadlineTest {
    private final LocalDate meeting = LocalDate.of(2026, 11, 16);

    @Test
    void parsesExplicitAndRelativeDatesUsingMeetingDate() {
        for (String value : new String[]{"2026-11-20", "2026.11.20", "2026/11/20", "2026년 11월 20일", "11월 20일", "11/20"}) {
            assertThat(TodoDeadline.normalize(value, meeting)).isEqualTo("2026-11-20");
        }
        assertThat(TodoDeadline.normalize("내일", meeting)).isEqualTo("2026-11-17");
        assertThat(TodoDeadline.normalize("2026-11-20T09:00:00", meeting)).isEqualTo("2026-11-20");
    }

    @Test
    void preservesUncertainOrInvalidDatesAndOnlyOmitsAbsentDeadlines() {
        assertThat(TodoDeadline.normalize("발표 전날", meeting)).isEqualTo("발표 전날");
        assertThat(TodoDeadline.normalize("2026-02-30", meeting)).isEqualTo("2026-02-30");
        assertThat(TodoDeadline.normalize("미정", meeting)).isNull();
        assertThat(TodoDeadline.normalize(null, meeting)).isNull();
    }
}
