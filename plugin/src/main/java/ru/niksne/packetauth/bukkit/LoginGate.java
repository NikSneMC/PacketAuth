package ru.niksne.packetauth.bukkit;

import io.netty.channel.Channel;
import org.bukkit.ChatColor;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerLoginEvent;
import org.bukkit.plugin.java.JavaPlugin;
import ru.niksne.packetauth.login.LoginCheckerAction;
import ru.niksne.packetauth.login.LoginFlow;
import ru.niksne.packetauth.storage.ManagerWrapper;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.Method;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;

public final class LoginGate implements Listener {
    private final String unavailable = ChatColor.translateAlternateColorCodes('&',
        ManagerWrapper.getKickSettings().serverUnsupported());
    private final LoginFlow login = new LoginFlow();
    private final JavaPlugin plugin;
    private final Method eventConnection = findEventConnection();

    public LoginGate(JavaPlugin plugin) {
        this.plugin = plugin;
        var server = plugin.getServer();
        boolean craftBukkitHasOfflinePreLogin = server.getName().equals("CraftBukkit")
            && server.getBukkitVersion().startsWith("26.4-");
        boolean offlinePreLoginSupported = eventConnection != null || server.getName().equalsIgnoreCase("Spigot")
            || server.getVersion().contains("Spigot") || craftBukkitHasOfflinePreLogin;
        var plugins = server.getPluginManager();
        plugins.registerEvents(this, plugin);
        if (!offlinePreLoginSupported && !server.getOnlineMode()) {
            plugins.registerEvent(PlayerLoginEvent.class, this, EventPriority.HIGHEST, (listener, event) ->
                ((PlayerLoginEvent) event).disallow(PlayerLoginEvent.Result.KICK_OTHER, unavailable), plugin);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPreLogin(AsyncPlayerPreLoginEvent event) {
        if (event.getLoginResult() != AsyncPlayerPreLoginEvent.Result.ALLOWED) {
            return;
        }

        try {
            Channel channel = loginChannel(event);
            if (plugin.getServer().isPrimaryThread() || channel.eventLoop().inEventLoop()) {
                deny(event, unavailable);
                return;
            }

            try (var queries = new LoginQueries(channel)) {
                var verdict = login.authenticate(event.getName(), queries::send).get(11, TimeUnit.SECONDS);
                if (verdict instanceof LoginCheckerAction.Kick kick) {
                    deny(event, ChatColor.translateAlternateColorCodes('&', kick.reason()));
                } else if (!(verdict instanceof LoginCheckerAction.Pass)) {
                    deny(event, unavailable);
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            deny(event, unavailable);
        } catch (Exception e) {
            plugin.getLogger().log(Level.FINE, "Could not run a PacketAuth login query on this connection", e);
            deny(event, unavailable);
        }
    }

    private static Method findEventConnection() {
        try {
            return AsyncPlayerPreLoginEvent.class.getMethod("getConnection");
        } catch (NoSuchMethodException e) {
            return null;
        }
    }

    private Channel loginChannel(AsyncPlayerPreLoginEvent event) throws ReflectiveOperationException {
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

    private static void deny(AsyncPlayerPreLoginEvent event, String reason) {
        event.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER, reason);
    }
}
