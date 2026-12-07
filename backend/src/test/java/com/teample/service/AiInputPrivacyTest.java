package com.teample.service;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
class AiInputPrivacyTest {
    @Test void masksContactAndIdentityButPreservesMeetingTimestamps() {
        String input = "[01:20] Alice: 연락 alice@example.com 010-1234-5678 900101-1234567 다음 회의 2026-12-08";
        String safe = AiInputPrivacy.minimize(input);
        assertThat(safe).doesNotContain("alice@example.com", "010-1234-5678", "900101-1234567")
                .contains("[01:20] Alice", "2026-12-08");
        assertThat(input).contains("alice@example.com");
    }
}
