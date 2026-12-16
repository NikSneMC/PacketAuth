package ru.niksne.packetauth.protocol;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Properties;
import java.util.TreeMap;
import java.util.regex.Pattern;

public final class ProtocolCompatibility {
  static final int KEY_AUTHENTICATION = 4;

  private static final String CURRENT_RELEASE = loadCurrentRelease();
  private static final Map<Integer, List<String>> RELEASES_BY_PROTOCOL = Map.of(
      2, List.of("2.0+beta-4"),
      KEY_AUTHENTICATION, List.of(CURRENT_RELEASE, "2.0+beta-5"));

  private static final NavigableMap<Integer, Integer> MAJOR_BOUNDARIES = Collections
      .unmodifiableNavigableMap(new TreeMap<>(Map.of(
          1, 1,
          2, KEY_AUTHENTICATION)));

  private static final String VERSION_NUMBER = "(?:0|[1-9][0-9]*)";
  private static final Pattern STABLE_CLIENT_VERSION = Pattern.compile(
      "([1-9][0-9]*)\\." + VERSION_NUMBER
          + "(?:\\." + VERSION_NUMBER + "(?:\\+[0-9A-Za-z-]+(?:\\.[0-9A-Za-z-]+)*)?)?");

  private ProtocolCompatibility() {
  }

  public static OptionalInt protocolForClient(String clientVersion) {
    for (var releases : RELEASES_BY_PROTOCOL.entrySet()) {
      if (releases.getValue().contains(clientVersion)) {
        return OptionalInt.of(releases.getKey());
      }
    }
    var matcher = STABLE_CLIENT_VERSION.matcher(clientVersion);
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
    return modVersionsForProtocol(protocolVersion).stream().findFirst();
  }

  public static List<String> modVersionsForProtocol(int protocolVersion) {
    List<String> releases = RELEASES_BY_PROTOCOL.get(protocolVersion);
    if (releases != null) {
      return releases;
    }
    var major = firstStableMajor(protocolVersion);
    return major.isPresent() ? List.of(major.getAsInt() + ".x") : List.of();
  }

  private static String loadCurrentRelease() {
    try (var stream = Objects.requireNonNull(
        ProtocolCompatibility.class.getResourceAsStream("/packetauth-protocol.properties"))) {
      var properties = new Properties();
      properties.load(stream);
      return Objects.requireNonNull(properties.getProperty("version"));
    } catch (IOException e) {
      throw new UncheckedIOException("Could not load the PacketAuth release version", e);
    }
  }
}
