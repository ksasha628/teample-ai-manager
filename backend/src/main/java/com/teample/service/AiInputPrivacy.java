package com.teample.service;

/** Best-effort minimization, not anonymization. Original records are not changed. */
final class AiInputPrivacy {
    private AiInputPrivacy() {}
    static String minimize(String text) {
        if (text == null) return "";
        return text.replaceAll("(?i)[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}", "[이메일 제외]")
                .replaceAll("(?<!\\d)01[016789][- .]?\\d{3,4}[- .]?\\d{4}(?!\\d)", "[전화번호 제외]")
                .replaceAll("(?<!\\d)\\d{6}[- ]?[1-8]\\d{6}(?!\\d)", "[식별번호 제외]");
    }
}
