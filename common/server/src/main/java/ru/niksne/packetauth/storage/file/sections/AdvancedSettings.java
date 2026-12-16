package ru.niksne.packetauth.storage.file.sections;

import java.util.Map;

public record AdvancedSettings(int loginWorkerThreads, int loginQueueCapacity, int loginWorkerIdleSeconds,
                               int velocityPendingLoginSeconds) {
    public AdvancedSettings(Map<String, String> values) {
        this(positive(values, "login_worker_threads", 1),
            positive(values, "login_queue_capacity", 256),
            positive(values, "login_worker_idle_seconds", 30),
            positive(values, "velocity_pending_login_seconds", 60));
    }

    private static int positive(Map<String, String> values, String name, int fallback) {
        String value = values.get(name);
        if (value == null) {
            return fallback;
        }
        try {
            int number = Integer.parseInt(value);
            if (number > 0) {
                return number;
            }
        } catch (NumberFormatException ignored) {
        }
        throw new IllegalArgumentException("Expected a positive whole number for advanced." + name);
    }
}
