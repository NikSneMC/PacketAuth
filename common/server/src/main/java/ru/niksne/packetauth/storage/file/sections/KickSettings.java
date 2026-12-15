package ru.niksne.packetauth.storage.file.sections;

import ru.niksne.packetauth.login.KickMessage;
import ru.niksne.packetauth.protocol.Protocol;
import ru.niksne.packetauth.protocol.ProtocolCompatibility;

import java.util.Map;
import java.util.function.BiPredicate;

public record KickSettings(
    KickMessage disabled,
    KickMessage disabledReason,
    KickMessage timedOut,
    KickMessage protocolRequired,
    KickMessage keyVerificationFailed,
    KickMessage verificationFailed,
    KickMessage authorizationFailed,
    KickMessage profileUnavailable,
    String serverUnsupported,
    KickMessage velocityMessagingRequired
) {
    public KickSettings(Map<String, String> values, Map<String, String> defaults, Map<String, String> translations,
                        BiPredicate<String, String> matchesTranslation) {
        this(
            message(values, defaults, translations, matchesTranslation, "disabled"),
            message(values, defaults, translations, matchesTranslation, "disabled_reason"),
            message(values, defaults, translations, matchesTranslation, "timed_out"),
            protocolRequiredMessage(values, defaults, translations, matchesTranslation),
            message(values, defaults, translations, matchesTranslation, "key_verification_failed"),
            message(values, defaults, translations, matchesTranslation, "verification_failed"),
            authorizationFailedMessage(values, defaults, translations, matchesTranslation),
            message(values, defaults, translations, matchesTranslation, "profile_unavailable"),
            message(values, defaults, translations, matchesTranslation, "server_unsupported").text(),
            message(values, defaults, translations, matchesTranslation, "velocity_messaging_required")
        );
    }

    public KickMessage blockedProfile(String name, String reason) {
        String text = (reason.isBlank() ? disabled.text() : disabled.text() + "\n&r&f" + disabledReason.text())
            .replace("%name%", name).replace("%reason%", "&r&f" + reason);
        if (disabled.translationKey() != null && (reason.isBlank() || disabledReason.translationKey() != null)) {
            return reason.isBlank() ? KickMessage.translated(text, "disabled")
                : KickMessage.translated(text, "disabled_with_reason", reason.replace('&', '§'));
        }
        return new KickMessage(text);
    }

    private static KickMessage protocolRequiredMessage(Map<String, String> values, Map<String, String> defaults,
        Map<String, String> translations, BiPredicate<String, String> matchesTranslation) {
        String key = "protocol_required";
        var template = message(values, defaults, translations, matchesTranslation, key);
        if (template.text().equals("PacketAuth protocol %protocol% is required. Install a compatible client.")) {
            template = KickMessage.translated(translations.get(key), key);
        }
        String protocol = Integer.toString(Protocol.VERSION);
        String version = ProtocolCompatibility.modVersionForProtocol(Protocol.VERSION)
            .orElse("compatible with protocol " + protocol);
        String text = template.text().replace("%mod_version%", version).replace("%protocol%", protocol);
        return template.translationKey() == null ? new KickMessage(text) : KickMessage.translated(text, key, version);
    }

    private static KickMessage message(Map<String, String> values, Map<String, String> defaults,
        Map<String, String> translations, BiPredicate<String, String> matchesTranslation, String key) {
        String fallback = defaults.get(key);
        String configured = values.getOrDefault(key, fallback);
        if (fallback.equals(configured)) {
            return KickMessage.translated(translations.get(key), key);
        }
        return matchesTranslation.test(key, configured)
            ? KickMessage.translated(configured, key) : new KickMessage(configured);
    }

    private static KickMessage authorizationFailedMessage(Map<String, String> values, Map<String, String> defaults,
        Map<String, String> translations, BiPredicate<String, String> matchesTranslation) {
        String legacy = values.get("key_not_enrolled");
        if (!values.containsKey("authorization_failed") && legacy != null
            && !legacy.equals("PacketAuth key is not enrolled for this Minecraft profile.")) {
            return matchesTranslation.test("authorization_failed", legacy)
                ? KickMessage.translated(legacy, "authorization_failed") : new KickMessage(legacy);
        }
        return message(values, defaults, translations, matchesTranslation, "authorization_failed");
    }
}
