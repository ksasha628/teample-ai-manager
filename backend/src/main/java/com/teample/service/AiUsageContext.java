package com.teample.service;

/** Call-scoped token accounting, always removed by the generation service. */
public final class AiUsageContext {
    private AiUsageContext() {}
    private static final ThreadLocal<java.util.function.BiConsumer<Long, Long>> LISTENER = new ThreadLocal<>();
    public static void set(java.util.function.BiConsumer<Long, Long> listener) { LISTENER.set(listener); }
    public static void clear() { LISTENER.remove(); }
    public static void record(long input, long output) { var listener = LISTENER.get(); if (listener != null) listener.accept(input, output); }
}
