package ru.niksne.packetauth.storage.file.sections;

public record LoginSettings(int verificationTimeoutSeconds) {
    public static LoginSettings parse(String timeout) {
        return new LoginSettings(seconds(timeout));
    }

    private static int seconds(String value) {
        try {
            int seconds = Integer.parseInt(value);
            if (seconds > 0) {
                return seconds;
            }
        } catch (NumberFormatException ignored) {
        }
        throw new IllegalArgumentException("Expected a positive whole number of seconds for login.verification_timeout_seconds");
    }
}
