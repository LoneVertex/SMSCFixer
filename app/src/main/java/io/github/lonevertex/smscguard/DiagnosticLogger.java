package io.github.lonevertex.smscguard;

import android.util.Log;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Centralizes diagnostic gating, redaction, and bounded event throttling.
 * Messages are limited to stable event names and non-sensitive metadata.
 */
final class DiagnosticLogger {
    interface LogSink {
        void info(String tag, String message);
        void debug(String tag, String message);
    }

    private static final LogSink ANDROID_LOG_SINK = new LogSink() {
        @Override
        public void info(String tag, String message) {
            try {
                Log.i(tag, message);
            } catch (Throwable ignored) {
                // Fallback for JVM environments without mocked android.util.Log
            }
        }

        @Override
        public void debug(String tag, String message) {
            try {
                Log.d(tag, message);
            } catch (Throwable ignored) {
                // Fallback for JVM environments without mocked android.util.Log
            }
        }
    };

    private static final int MAX_EVENT_KEYS = 64;
    private final String tag;
    private final LogSink sink;
    private final Map<String, Long> lastLoggedAt = new LinkedHashMap<>();
    private volatile boolean diagnosticsEnabled;

    DiagnosticLogger(String tag) {
        this(tag, ANDROID_LOG_SINK);
    }

    DiagnosticLogger(String tag, LogSink sink) {
        this.tag = tag;
        this.sink = sink != null ? sink : ANDROID_LOG_SINK;
    }

    void setDiagnosticsEnabled(boolean enabled) {
        diagnosticsEnabled = enabled;
    }

    void info(String eventName) {
        sink.info(tag, "event=" + eventName);
    }

    void diagnostic(String eventName, String metadata) {
        if (diagnosticsEnabled) {
            sink.debug(tag, "event=" + eventName + " " + metadata);
        }
    }

    void throttledDiagnostic(String eventName, String metadata, long throttleMs) {
        if (diagnosticsEnabled && shouldLog(eventName, throttleMs)) {
            diagnostic(eventName, metadata);
        }
    }

    void throttledFailure(String operation, Throwable throwable, long throttleMs) {
        String eventKey = "reflection_failure:" + operation + ":" + throwable.getClass().getName();
        if (shouldLog(eventKey, throttleMs)) {
            diagnostic("reflection_failure", "operation=" + operation);
        }
    }

    private boolean shouldLog(String eventKey, long throttleMs) {
        long now = System.currentTimeMillis();
        synchronized (lastLoggedAt) {
            Long previous = lastLoggedAt.get(eventKey);
            if (previous != null && now - previous < throttleMs) {
                return false;
            }
            if (!lastLoggedAt.containsKey(eventKey) && lastLoggedAt.size() >= MAX_EVENT_KEYS) {
                Iterator<String> oldest = lastLoggedAt.keySet().iterator();
                if (oldest.hasNext()) {
                    oldest.next();
                    oldest.remove();
                }
            }
            lastLoggedAt.put(eventKey, now);
            return true;
        }
    }
}
