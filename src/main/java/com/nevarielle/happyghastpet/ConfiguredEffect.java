package com.nevarielle.happyghastpet;

import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import org.bukkit.NamespacedKey;
import org.bukkit.potion.PotionEffectType;

import java.util.Locale;

public record ConfiguredEffect(PotionEffectType type, int durationTicks, int amplifier, int periodTicks) {
    public static PotionEffectType resolveType(String name) {
        NamespacedKey key = NamespacedKey.fromString(name.toLowerCase(Locale.ROOT));
        return key == null ? null : RegistryAccess.registryAccess().getRegistry(RegistryKey.MOB_EFFECT).get(key);
    }
}
