package ru.niksne.packetauth.protocol;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProtocolCompatibilityTest {
    @Test
    void preservesPublishedPreviewsAndRecommendsTheBuiltRelease() {
        String version = System.getProperty("packetauth.test.version");
        assertEquals(1, ProtocolCompatibility.protocolForClient("1.6.4").orElseThrow());
        assertEquals(2, ProtocolCompatibility.protocolForClient("2.0+beta-4").orElseThrow());
        assertEquals(4, ProtocolCompatibility.protocolForClient("2.0+beta-5").orElseThrow());
        assertEquals(4, ProtocolCompatibility.protocolForClient(version).orElseThrow());
        assertEquals(4, ProtocolCompatibility.protocolForClient("2.0.0").orElseThrow());
        assertEquals(4, ProtocolCompatibility.protocolForClient("2.0.0+build.005").orElseThrow());
        assertTrue(ProtocolCompatibility.protocolForClient("2.00.0").isEmpty());
        assertTrue(ProtocolCompatibility.protocolForClient("2.0.0+build..5").isEmpty());
        assertTrue(ProtocolCompatibility.protocolForClient("2.0.0-unknown-preview").isEmpty());
        assertEquals("2.0+beta-4", ProtocolCompatibility.modVersionForProtocol(2).orElseThrow());
        assertEquals("1.x", ProtocolCompatibility.modVersionForProtocol(1).orElseThrow());
        assertEquals(version, ProtocolCompatibility.modVersionForProtocol(4).orElseThrow());
        assertEquals(List.of(version, "2.0+beta-5"), ProtocolCompatibility.modVersionsForProtocol(4));
        assertEquals(List.of("2.0+beta-4"), ProtocolCompatibility.modVersionsForProtocol(2));
        assertEquals(List.of("1.x"), ProtocolCompatibility.modVersionsForProtocol(1));
        assertTrue(ProtocolCompatibility.modVersionsForProtocol(99).isEmpty());
    }
}
