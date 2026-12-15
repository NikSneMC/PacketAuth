package ru.niksne.packetauth.fabric.adapters.mc1_18.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import ru.niksne.packetauth.keys.ClientAuthentication;
import ru.niksne.packetauth.protocol.packet.ChallengePacket;
import ru.niksne.packetauth.protocol.packet.HelloPacket;
import ru.niksne.packetauth.protocol.packet.ProofPacket;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

public class PacketAuth implements ClientModInitializer {
    private static final Logger LOGGER = Logger.getLogger("Packet Auth");
    private static final ClientAuthentication AUTH = new ClientAuthentication(
        FabricLoader.getInstance().getConfigDir().resolve("PacketAuth")
    );
    private static Object connection;
    private static ClientAuthentication.Session session;

    @Override
    public void onInitializeClient() {
        new Handler();
    }

    static synchronized HelloPacket begin(Object handler, String address, Consumer<String> disconnect) {
        connection = handler;
        session = null;
        if (address == null) {
            return null;
        }
        try {
            session = AUTH.begin(address);
            return session.hello();
        } catch (IOException | GeneralSecurityException | IllegalArgumentException e) {
            LOGGER.log(Level.WARNING, "Could not load PacketAuth client identity", e);
            disconnect.accept("packetauth.client.key_load_failed");
            return null;
        }
    }

    static synchronized ProofPacket answer(Object handler, ChallengePacket challenge) {
        if (handler != connection || session == null) {
            return null;
        }
        try {
            return session.answer(challenge);
        } catch (IOException e) {
            LOGGER.log(Level.WARNING, "Could not read or save the PacketAuth server key", e);
            return null;
        } catch (IllegalArgumentException e) {
            LOGGER.warning(e.getMessage());
            return null;
        }
    }

    static synchronized void disconnect(Object handler) {
        if (handler == connection) {
            connection = null;
            session = null;
        }
    }
}
