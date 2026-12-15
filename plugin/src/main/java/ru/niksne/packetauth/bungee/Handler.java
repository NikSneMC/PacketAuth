package ru.niksne.packetauth.bungee;

import net.md_5.bungee.api.ChatColor;
import net.md_5.bungee.api.chat.BaseComponent;
import net.md_5.bungee.api.chat.TextComponent;
import net.md_5.bungee.api.chat.TranslatableComponent;
import net.md_5.bungee.api.event.PreLoginEvent;
import net.md_5.bungee.api.plugin.Listener;
import net.md_5.bungee.event.EventHandler;
import ru.niksne.packetauth.login.KickMessage;
import ru.niksne.packetauth.login.LoginCheckerAction;
import ru.niksne.packetauth.login.LoginFlow;
import ru.niksne.packetauth.storage.ManagerWrapper;

public final class Handler implements Listener {
    private static final int MINECRAFT_1_20_2 = 764;
    private final LoginFlow login = new LoginFlow();
    private final PacketAuth plugin;

    public Handler(PacketAuth plugin) {
        this.plugin = plugin;
        plugin.getProxy().getPluginManager().registerListener(plugin, this);
    }

    @EventHandler
    public void onPreLogin(PreLoginEvent event) {
        if (event.isCancelled()) {
            return;
        }

        event.registerIntent(plugin);
        var connection = event.getConnection();
        login.authenticate(connection.getName(), connection::sendData).whenComplete((action, failure) -> {
            try {
                if (action instanceof LoginCheckerAction.Kick kick) {
                    event.setCancelReason(render(kick.message(), connection.getVersion()));
                    event.setCancelled(true);
                } else if (failure != null) {
                    event.setCancelReason(render(ManagerWrapper.getKickSettings().verificationFailed(),
                        connection.getVersion()));
                    event.setCancelled(true);
                }
            } finally {
                event.completeIntent(plugin);
            }
        });
    }

    private static BaseComponent render(KickMessage message, int protocol) {
        if (message.translationKey() == null || protocol < MINECRAFT_1_20_2) {
            return new TextComponent(ChatColor.translateAlternateColorCodes('&', message.text()));
        }
        var translated = new TranslatableComponent(message.translationKey(), message.arguments().toArray());
        translated.setFallback(message.fallback());
        return translated;
    }
}
