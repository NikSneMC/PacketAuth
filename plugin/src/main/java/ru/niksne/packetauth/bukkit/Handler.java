package ru.niksne.packetauth.bukkit;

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

import java.util.logging.Level;

public final class Handler implements Listener {
    private final String unavailable = ChatColor.translateAlternateColorCodes('&',
        ManagerWrapper.getKickSettings().serverUnsupported());
    private final LoginFlow login = new LoginFlow();
    private final JavaPlugin plugin;
    private final LoginConnection connection = new LoginConnection();

    public Handler(JavaPlugin plugin) {
        this.plugin = plugin;
        var server = plugin.getServer();
        var plugins = server.getPluginManager();
        plugins.registerEvents(this, plugin);
        if (!connection.supportsOfflinePreLogin(server) && !server.getOnlineMode()) {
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
            var channel = connection.channel(event);
            if (plugin.getServer().isPrimaryThread() || channel.eventLoop().inEventLoop()) {
                deny(event, unavailable);
                return;
            }

            try (var queries = new LoginQueries(channel)) {
                var verdict = login.authenticate(event.getName(), queries::send).get();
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

    private static void deny(AsyncPlayerPreLoginEvent event, String reason) {
        event.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER, reason);
    }
}
