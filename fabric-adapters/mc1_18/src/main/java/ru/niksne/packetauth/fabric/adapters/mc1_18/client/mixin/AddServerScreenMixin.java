package ru.niksne.packetauth.fabric.adapters.mc1_18.client.mixin;

import org.jetbrains.annotations.NotNull;
import ru.niksne.packetauth.fabric.adapters.mc1_18.client.PacketAuth;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.gui.Element;
import net.minecraft.client.gui.screen.AddServerScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.CyclingButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.text.Text;
import net.minecraft.text.TranslatableText;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AddServerScreen.class)
public abstract class AddServerScreenMixin extends Screen {
    @Shadow
    @Final
    private ServerInfo server;

    @Unique
    @NotNull
    private static final Text ENTER_TOKEN_TEXT = new TranslatableText("addServer.enterToken");
    @Unique
    private TextFieldWidget packetAuth$tokenField;
    @Unique
    private String packetAuth$tokenFieldText;

    protected AddServerScreenMixin() {
        super(null);
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void packetAuth$init(CallbackInfo ci) {
        this.packetAuth$tokenField = new TextFieldWidget(this.textRenderer, this.width / 2 - 100, 146, 200, 20, new TranslatableText("addServer.enterToken"));
        this.packetAuth$tokenField.setMaxLength(4096);
        String ip = this.server.address;
        if (!ip.contains(":")) ip += ":25565";
        this.packetAuth$tokenField.setText(PacketAuth.getTokenStorage().getTokenFor(ip).replace(";", ""));
        this.addSelectableChild(this.packetAuth$tokenField);

        for (Element element : this.children()) {
            if (element instanceof CyclingButtonWidget<?> button) {
                button.y += 18 + 24;
            }
            if (element instanceof ButtonWidget button) {
                button.y += 18 + 24;
            }
        }
    }

    @Inject(method = "resize", at = @At("HEAD"))
    private void packetAuth$beforeResize(CallbackInfo ci) {
        packetAuth$tokenFieldText = this.packetAuth$tokenField.getText();
    }

    @Inject(at = @At("TAIL"), method = "resize")
    private void packetAuth$afterResize(
        @NotNull
        CallbackInfo ci
    ) {
        this.packetAuth$tokenField.setText(packetAuth$tokenFieldText);
    }

    @Inject(method = "addAndClose", at = @At("HEAD"))
    private void packetAuth$save(CallbackInfo ci) {
        String ip = this.server.address;
        if (!ip.contains(":")) ip += ":25565";
        PacketAuth.getTokenStorage().saveTokenFor(ip, this.packetAuth$tokenField.getText().replace(";", ""));
        PacketAuth.getTokenStorageManager().saveStorage();
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void packetAuth$render(MatrixStack context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        drawTextWithShadow(context, this.textRenderer, ENTER_TOKEN_TEXT, this.width / 2 - 100, 135, 10526880);
        this.packetAuth$tokenField.render(context, mouseX, mouseY, delta);
    }
}
