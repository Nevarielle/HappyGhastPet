package com.nevarielle.happyghastpet;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.HappyGhast;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapelessRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

/** A replaceable, non-owner-bound entry point to the current player's pets. */
public final class PetDiary implements Listener {
    private final JavaPlugin plugin;
    private final PetService service;
    private final PetMenu menu;
    private final Messages messages;
    private final NamespacedKey diaryKey;
    private final NamespacedKey recipeKey;
    private boolean recipeRegistered;

    public PetDiary(JavaPlugin plugin, PetService service, PetMenu menu) {
        this.plugin = plugin;
        this.service = service;
        this.menu = menu;
        this.messages = service.messages();
        this.diaryKey = new NamespacedKey(plugin, "pet_diary");
        this.recipeKey = new NamespacedKey(plugin, "pet_diary");
    }

    public void registerRecipe() {
        ShapelessRecipe recipe = new ShapelessRecipe(recipeKey, createItem());
        recipe.addIngredient(Material.BOOK);
        recipe.addIngredient(Material.SNOWBALL);
        Bukkit.removeRecipe(recipeKey);
        recipeRegistered = Bukkit.addRecipe(recipe);
        if (!recipeRegistered) {
            plugin.getLogger().severe("Could not register the ghast diary recipe.");
            return;
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            discoverRecipe(player);
        }
    }

    public void unregisterRecipe() {
        if (recipeRegistered) {
            Bukkit.removeRecipe(recipeKey);
            recipeRegistered = false;
        }
    }

    public ItemStack createItem() {
        ItemStack item = new ItemStack(Material.WRITABLE_BOOK);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(messages.component("diary.item-name"));
        meta.lore(List.of(messages.component("diary.item-lore-open"),
                messages.component("diary.item-lore-tame")));
        meta.getPersistentDataContainer().set(diaryKey, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    public boolean isDiary(ItemStack item) {
        if (item == null || item.getType() != Material.WRITABLE_BOOK || !item.hasItemMeta()) {
            return false;
        }
        Byte marker = item.getItemMeta().getPersistentDataContainer().get(diaryKey, PersistentDataType.BYTE);
        return marker != null && marker == 1;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        discoverRecipe(event.getPlayer());
    }

    private void discoverRecipe(Player player) {
        if (recipeRegistered && player.hasPermission("happyghastpet.use") && player.discoverRecipe(recipeKey)) {
            messages.send(player, "diary.recipe-unlocked");
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onUse(PlayerInteractEvent event) {
        Action action = event.getAction();
        if (event.getHand() != EquipmentSlot.HAND || !isDiary(event.getItem())
                || (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK)) {
            return;
        }
        // An air click can be pre-cancelled by vanilla; do not ignore it merely for that reason.
        if (event.useItemInHand() == Event.Result.DENY
                || (action == Action.RIGHT_CLICK_BLOCK && event.useInteractedBlock() == Event.Result.DENY)) {
            return;
        }
        event.setUseItemInHand(Event.Result.DENY);
        if (action == Action.RIGHT_CLICK_BLOCK) {
            event.setUseInteractedBlock(Event.Result.DENY);
        }
        Player player = event.getPlayer();
        if (menu.isPluginMenuOpen(player)) {
            return;
        }
        if (!player.hasPermission("happyghastpet.use")) {
            messages.send(player, "common.no-permission");
            return;
        }
        Optional<HappyGhast> target = service.targetDiaryGhast(player);
        if (target.isPresent()) {
            interactWithGhast(player, target.get());
            return;
        }
        try {
            menu.open(player);
        } catch (SQLException exception) {
            messages.send(player, "menu.db-error");
            plugin.getLogger().warning("Failed to open diary: " + exception.getMessage());
        }
    }

    public void interactWithGhast(Player player, HappyGhast ghast) {
        if (menu.isPluginMenuOpen(player)) {
            return;
        }
        if (!player.hasPermission("happyghastpet.use")) {
            messages.send(player, "common.no-permission");
            return;
        }
        Optional<PetRecord> pet = service.petFromEntity(ghast);
        if (pet.isEmpty()) {
            menu.openTameConfirmation(player, ghast);
            return;
        }
        if (!pet.get().ownerUuid().equals(player.getUniqueId())) {
            messages.send(player, "common.not-your-pet");
            return;
        }
        try {
            menu.openPet(player, pet.get().petId());
        } catch (SQLException exception) {
            messages.send(player, "menu.db-error");
            plugin.getLogger().warning("Failed to open pet menu: " + exception.getMessage());
        }
    }
}
