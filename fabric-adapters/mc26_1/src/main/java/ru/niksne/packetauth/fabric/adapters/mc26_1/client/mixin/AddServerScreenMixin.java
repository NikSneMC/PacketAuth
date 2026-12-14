package ru.niksne.packetauth.fabric.adapters.mc26_1.client.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.ManageServerScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.chat.Component;
import ru.niksne.packetauth.fabric.adapters.mc26_1.client.PacketAuth;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ManageServerScreen.class)
public abstract class AddServerScreenMixin extends Screen {
    @Shadow
    @Final
    private ServerData serverData;

    @Shadow
    private EditBox ipEdit;

    @Unique
    private static final Component ENTER_TOKEN_TEXT =
            Component.translatable("addServer.enterToken");

    @Unique
    private EditBox packetAuth$tokenField;

    @Unique
    private String packetAuth$tokenFieldValue;

    protected AddServerScreenMixin() {
        super(Component.empty());
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void packetAuth$init(CallbackInfo ci) {
        this.packetAuth$tokenField = new EditBox(
                this.font,
                this.width / 2 - 100,
                146,
                200,
                20,
                ENTER_TOKEN_TEXT
        );

        this.packetAuth$tokenField.setMaxLength(4096);

        String ip = this.serverData.ip;
        if (!ip.contains(":")) ip += ":25565";

        this.packetAuth$tokenField.setValue(
                PacketAuth.getTokenStorage()
                        .getTokenFor(ip)
                        .replace(";", "")
        );

        this.addRenderableWidget(this.packetAuth$tokenField);

        for (GuiEventListener element : this.children()) {
            if (element instanceof CycleButton<?> button) {
                button.setY(button.getY() + 42);
            }
            if (element instanceof Button button) {
                button.setY(button.getY() + 42);
            }
        }
    }

    @Inject(method = "resize", at = @At("HEAD"))
    private void packetAuth$beforeResize(
            int width, int height, CallbackInfo ci
    ) {
        if (this.packetAuth$tokenField != null) {
            this.packetAuth$tokenFieldValue =
                    this.packetAuth$tokenField.getValue();
        }
    }

    @Inject(method = "resize", at = @At("TAIL"))
    private void packetAuth$afterResize(
            int width, int height, CallbackInfo ci
    ) {
        if (this.packetAuth$tokenField != null
                && this.packetAuth$tokenFieldValue != null) {
            this.packetAuth$tokenField.setValue(
                    this.packetAuth$tokenFieldValue
            );
        }
    }

    @Inject(method = "onAdd", at = @At("HEAD"))
    private void packetAuth$save(CallbackInfo ci) {
        String ip = this.ipEdit.getValue();
        if (!ip.contains(":")) ip += ":25565";

        PacketAuth.getTokenStorage().saveTokenFor(
                ip,
                this.packetAuth$tokenField.getValue().replace(";", "")
        );

        PacketAuth.getTokenStorageManager().saveStorage();
    }

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void packetAuth$render(
            GuiGraphicsExtractor graphics,
            int mouseX,
            int mouseY,
            float delta,
            CallbackInfo ci
    ) {
        graphics.text(
                this.font,
                ENTER_TOKEN_TEXT,
                this.width / 2 - 100,
                135,
                0xFFA0A0A0,
                true
        );
    }
}