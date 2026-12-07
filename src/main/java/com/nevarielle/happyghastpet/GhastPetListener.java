package com.nevarielle.happyghastpet;

import org.bukkit.entity.HappyGhast;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.entity.EntityMountEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;

import java.sql.SQLException;
import java.util.Optional;

public final class GhastPetListener implements Listener {
    private final PetService service;
    private final PetStorageManager storageManager;
    private final PetMenu menu;
    private final PetDiary diary;
    private final Messages messages;

    public GhastPetListener(PetService service, PetStorageManager storageManager, PetMenu menu, PetDiary diary) {
        this.service = service;
        this.storageManager = storageManager;
        this.menu = menu;
        this.diary = diary;
        this.messages = service.messages();
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGH)
    public void onMount(EntityMountEvent event) {
        if (!(event.getMount() instanceof HappyGhast ghast) || !(event.getEntity() instanceof Player player)) {
            return;
        }
        Optional<PetRecord> pet = service.petFromEntity(ghast);
        if (pet.isEmpty()) {
            return;
        }
        if (!service.canRide(pet.get(), player)) {
            event.setCancelled(true);
            messages.send(player, "mount.denied-foreign");
            service.logAction(player.getName(), "mount_denied", pet.get(), "no access");
            return;
        }
        try {
            service.unpark(pet.get(), ghast);
        } catch (SQLException exception) {
            messages.send(player, "mount.db-error");
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onDismount(EntityDismountEvent event) {
        if (!(event.getDismounted() instanceof HappyGhast ghast) || !(event.getEntity() instanceof Player)) {
            return;
        }
        Optional<PetRecord> pet = service.petFromEntity(ghast);
        if (pet.isEmpty()) {
            return;
        }
        try {
            service.park(pet.get(), ghast);
        } catch (SQLException exception) {
            ghast.getServer().getLogger().warning("[HappyGhastPet] Failed to park pet: " + exception.getMessage());
        }
    }

    /**
     * Interaction model:
     *   Sneak + interact -> open the pet's menu (owner only)
     *   diary + interact -> tame an unclaimed ghast or open its owner's menu
     *   right-click with food -> feed
     *   right-click otherwise -> vanilla (mount)
     */
    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) {
            // Geyser may forward both hands for one interaction, even after the menu opens.
            if (event.getRightClicked() instanceof HappyGhast
                    && (diary.isDiary(event.getPlayer().getInventory().getItemInMainHand())
                    || menu.isPluginMenuOpen(event.getPlayer()))) {
                event.setCancelled(true);
            }
            return;
        }
        if (!(event.getRightClicked() instanceof HappyGhast ghast)) {
            return;
        }
        Player player = event.getPlayer();
        ItemStack hand = player.getInventory().getItem(EquipmentSlot.HAND);
        if (diary.isDiary(hand)) {
            event.setCancelled(true);
            diary.interactWithGhast(player, ghast);
            return;
        }
        Optional<PetRecord> pet = service.petFromEntity(ghast);

        if (player.isSneaking()) {
            if (pet.isPresent() && pet.get().ownerUuid().equals(player.getUniqueId())) {
                event.setCancelled(true);
                if (!player.hasPermission("happyghastpet.use")) {
                    messages.send(player, "common.no-permission");
                    return;
                }
                try {
                    menu.openPet(player, pet.get().petId());
                } catch (SQLException exception) {
                    messages.send(player, "menu.db-error");
                    service.logAction(player.getName(), "open_menu", "sql_error=" + exception.getMessage());
                }
            }
            return;
        }

        try {
            if (service.feed(player, ghast, hand)) {
                event.setCancelled(true);
            }
        } catch (SQLException exception) {
            event.setCancelled(true);
            messages.send(player, "feed.db-error");
        }
        // Not food / not owner -> event left uncancelled so vanilla mounting still works.
    }

    @EventHandler
    public void onDeath(EntityDeathEvent event) {
        if (!(event.getEntity() instanceof HappyGhast ghast)) {
            return;
        }
        service.petFromEntity(ghast).ifPresent(pet -> {
            storageManager.onPetDeath(pet, ghast.getLocation());
            try {
                service.markDead(pet);
            } catch (SQLException exception) {
                event.getEntity().getServer().getLogger().warning("[HappyGhastPet] Failed to save dead pet: " + exception.getMessage());
            }
        });
    }
}
