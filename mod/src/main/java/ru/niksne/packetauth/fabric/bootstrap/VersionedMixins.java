package ru.niksne.packetauth.fabric.bootstrap;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Properties;
import java.util.Set;

public final class VersionedMixins implements IMixinConfigPlugin {
    private static final Properties MIXINS = Adapter.loadProperties("packetauth-mixins.properties");
    private List<String> mixins = List.of();

    @Override
    public void onLoad(String mixinPackage) {
        if (mixinPackage.startsWith(Adapter.current().packageName + ".")) {
            String names = MIXINS.getProperty(mixinPackage, "");
            mixins = names.isEmpty() ? List.of() : List.of(names.split(","));
        }
    }

    @Override
    public List<String> getMixins() {
        return mixins;
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        return !mixins.isEmpty();
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }
}
