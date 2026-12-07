package com.nevarielle.happyghastpet;

import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffectType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class PetConfigTest {
    private JavaPlugin plugin;
    private PetConfig config;

    @BeforeEach
    void setUp() {
        MockBukkit.mock();
        plugin = MockBukkit.createMockPlugin();
        config = new PetConfig(plugin);
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @Test
    void inheritsEffectsAndUsesTheStrongestConfiguredLevel() {
        setEffect(4, "SLOW_FALLING", 0);
        setEffect(7, "SPEED", 0);
        setEffect(15, "minecraft:speed", 1);

        List<ConfiguredEffect> atSeven = config.passengerEffects(7);
        assertEquals(2, atSeven.size());
        assertEquals(0, atSeven.get(1).amplifier());

        List<ConfiguredEffect> atFifteen = config.passengerEffects(15);
        assertEquals(4, atFifteen.size());
        assertEquals(PotionEffectType.SPEED, atFifteen.get(1).type());
        assertEquals(1, atFifteen.get(1).amplifier());
        assertEquals(List.of("Медленное падение I", "Скорость II", "Огнестойкость I", "Регенерация I"),
                config.passengerBuffSummary(15));
    }

    @Test
    void cachedEffectsAreRebuiltAfterConfigurationReload() {
        setEffect(7, "SPEED", 0);
        List<ConfiguredEffect> cached = config.passengerEffects(7);
        setEffect(7, "SPEED", 1);

        assertSame(cached, config.passengerEffects(7));
        assertEquals(0, speedEffect(config.passengerEffects(7)).amplifier());

        config.clearCachedEffects();
        assertEquals(1, speedEffect(config.passengerEffects(7)).amplifier());
    }

    @Test
    void invalidEffectNamesAreIgnored() {
        setEffect(1, "not a valid key", 0);
        assertNull(ConfiguredEffect.resolveType("not a valid key"));
        assertEquals(List.of(), config.passengerEffects(1));
    }

    private void setEffect(int level, String type, int amplifier) {
        plugin.getConfig().set("levels." + level + ".passenger-effects", List.of(Map.of(
                "type", type,
                "duration-ticks", 240,
                "amplifier", amplifier,
                "period-ticks", 100
        )));
    }

    private ConfiguredEffect speedEffect(List<ConfiguredEffect> effects) {
        return effects.stream().filter(effect -> effect.type().equals(PotionEffectType.SPEED)).findFirst().orElseThrow();
    }
}
