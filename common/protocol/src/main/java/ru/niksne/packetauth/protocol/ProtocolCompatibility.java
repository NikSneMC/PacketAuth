package ru.niksne.packetauth.protocol;

import java.util.Collections;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.TreeMap;
import java.util.regex.Pattern;

public final class ProtocolCompatibility {
    static final int KEY_AUTHENTICATION = 4;

    private static final Map<Integer, String> PREVIEW_RELEASES = Map.of(
        2, "2.0+beta-4",
        KEY_AUTHENTICATION, "2.0+beta-5"
    );

    private static final NavigableMap<Integer, Integer> MAJOR_BOUNDARIES =
        Collections.unmodifiableNavigableMap(new TreeMap<>(Map.of(
            1, 1,
            2, KEY_AUTHENTICATION
        )));

    private static final Pattern CLIENT_VERSION =
        Pattern.compile("([1-9][0-9]*)\\.[0-9]+(?:\\.[0-9]+)?");

    private ProtocolCompatibility() {}

    public static OptionalInt protocolForClient(String clientVersion) {
        for (var release : PREVIEW_RELEASES.entrySet()) {
            if (release.getValue().equals(clientVersion)) {
                return OptionalInt.of(release.getKey());
            }
        }
        var matcher = CLIENT_VERSION.matcher(clientVersion);
        if (!matcher.matches()) {
            return OptionalInt.empty();
        }
        try {
            var boundary = MAJOR_BOUNDARIES.floorEntry(Integer.parseInt(matcher.group(1)));
            return boundary == null ? OptionalInt.empty() : OptionalInt.of(boundary.getValue());
        } catch (NumberFormatException e) {
            return OptionalInt.empty();
        }
    }

    public static OptionalInt firstStableMajor(int protocolVersion) {
        return MAJOR_BOUNDARIES.entrySet().stream()
            .filter(entry -> entry.getValue() == protocolVersion)
            .mapToInt(Map.Entry::getKey)
            .findFirst();
    }

    public static Optional<String> modVersionForProtocol(int protocolVersion) {
        String preview = PREVIEW_RELEASES.get(protocolVersion);
        if (preview != null) {
            return Optional.of(preview);
        }
        var major = firstStableMajor(protocolVersion);
        return major.isPresent() ? Optional.of(major.getAsInt() + ".x") : Optional.empty();
    }
}
