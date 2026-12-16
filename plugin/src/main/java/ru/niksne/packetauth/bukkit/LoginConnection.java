package ru.niksne.packetauth.bukkit;

import io.netty.channel.Channel;
import org.bukkit.Server;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

final class LoginConnection {
    private final Method eventConnection = findEventConnection();

    boolean supportsOfflinePreLogin(Server server) {
        boolean craftBukkitHasOfflinePreLogin = server.getName().equals("CraftBukkit")
            && server.getBukkitVersion().startsWith("26.4-");
        return eventConnection != null || server.getName().equalsIgnoreCase("Spigot")
            || server.getVersion().contains("Spigot") || craftBukkitHasOfflinePreLogin;
    }

    private static Method findEventConnection() {
        try {
            return AsyncPlayerPreLoginEvent.class.getMethod("getConnection");
        } catch (NoSuchMethodException e) {
            return null;
        }
    }

    Channel channel(AsyncPlayerPreLoginEvent event) throws ReflectiveOperationException {
        Object listener;
        if (eventConnection != null) {
            Object connection = eventConnection.invoke(event);
            if (connection == null) {
                throw new NoSuchFieldException("Event login connection");
            }
            Class<?> type = Class.forName("net.minecraft.server.network.ServerLoginPacketListenerImpl");
            listener = fieldOfType(connection, type).get(connection);
        } else {
            Thread authenticator = Thread.currentThread();
            Class<?> type = authenticator.getClass().getEnclosingClass();
            if (type == null || !type.getPackageName().equals("net.minecraft.server.network")) {
                throw new NoSuchFieldException("Spigot login authenticator");
            }
            listener = fieldOfType(authenticator, type).get(authenticator);
        }

        Class<?> listenerType = listener.getClass();
        for (Field field : listenerType.getDeclaredFields()) {
            String type = field.getType().getName();
            if (type.equals("net.minecraft.network.NetworkManager") || type.equals("net.minecraft.network.Connection")) {
                field.setAccessible(true);
                Object connection = field.get(listener);
                return (Channel) fieldOfType(connection, Channel.class).get(connection);
            }
        }
        throw new NoSuchFieldException("Minecraft login connection");
    }

    private static Field fieldOfType(Object owner, Class<?> type) throws NoSuchFieldException {
        for (Class<?> ownerType = owner.getClass(); ownerType != null; ownerType = ownerType.getSuperclass()) {
            for (Field field : ownerType.getDeclaredFields()) {
                if (!Modifier.isStatic(field.getModifiers()) && type.isAssignableFrom(field.getType())) {
                    field.setAccessible(true);
                    return field;
                }
            }
        }
        throw new NoSuchFieldException(type.getName());
    }
}
