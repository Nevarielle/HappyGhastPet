package com.nevarielle.happyghastpet;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Entity;
import org.bukkit.entity.HappyGhast;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapelessRecipe;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.HappyGhastMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockbukkit.mockbukkit.world.WorldMock;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDate;
import java.util.UUID;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PetDiaryTest {
    private ServerMock server;
    private HappyGhastPetPlugin plugin;
    private TestWorld world;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        plugin = MockBukkit.load(HappyGhastPetPlugin.class);
        world = new TestWorld();
        world.setName("diary_test");
        server.addWorld(world);
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @Test
    void diaryRecipeIsRegisteredAndDiscoveredByJoiningPlayer() {
        NamespacedKey key = new NamespacedKey(plugin, "pet_diary");
        ShapelessRecipe recipe = (ShapelessRecipe) Bukkit.getRecipe(key);
        assertNotNull(recipe);
        assertEquals(Material.WRITABLE_BOOK, recipe.getResult().getType());
        assertTrue(recipe.getChoiceList().contains(new RecipeChoice.MaterialChoice(Material.BOOK)));
        assertTrue(recipe.getChoiceList().contains(new RecipeChoice.MaterialChoice(Material.SNOWBALL)));
        PlayerMock player = server.addPlayer("Owner");
        assertTrue(player.hasDiscoveredRecipe(key));
        ItemStack result = recipe.getResult();
        assertNotNull(result.getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.BYTE));
    }

    @Test
    void diaryInAirOpensEmptyMenuAndOrdinaryBookDoesNot() {
        TestPlayer player = addPlayer("Owner");
        ItemStack diary = diary();
        player.getInventory().setItemInMainHand(diary);
        PlayerInteractEvent event = new PlayerInteractEvent(player, Action.RIGHT_CLICK_AIR, diary,
                null, BlockFace.SELF, EquipmentSlot.HAND);
        // Paper may pre-cancel air clicks because there is no block interaction.
        event.setUseInteractedBlock(Event.Result.DENY);
        Bukkit.getPluginManager().callEvent(event);
        assertEquals(Event.Result.DENY, event.useItemInHand());
        assertEquals(Material.WRITABLE_BOOK, player.getOpenInventory().getTopInventory().getItem(13).getType());
        click(player, 22);
        server.getScheduler().performOneTick();

        ItemStack ordinaryBook = new ItemStack(Material.WRITABLE_BOOK);
        player.getInventory().setItemInMainHand(ordinaryBook);
        PlayerInteractEvent normal = new PlayerInteractEvent(player, Action.RIGHT_CLICK_AIR, ordinaryBook,
                null, BlockFace.SELF, EquipmentSlot.HAND);
        Bukkit.getPluginManager().callEvent(normal);
        assertFalse(normal.useItemInHand() == Event.Result.DENY);
    }

    @Test
    void diaryTamingRequiresConfirmationAndRechecksDistance() {
        TestPlayer player = addPlayer("Owner");
        TestGhast ghast = addGhast(2);
        player.getInventory().setItemInMainHand(diary());

        interact(player, ghast);
        assertEquals(Material.LIME_STAINED_GLASS_PANE, player.getOpenInventory().getTopInventory().getItem(15).getType());
        click(player, 11);
        server.getScheduler().performOneTick();
        assertNull(petId(ghast));

        interact(player, ghast);
        player.setLocation(new Location(world, 100, 65, 0));
        click(player, 15);
        server.getScheduler().performOneTick();
        assertNull(petId(ghast));

        player.setLocation(new Location(world, 0, 65, 0));
        interact(player, ghast);
        click(player, 15);
        server.getScheduler().performOneTick();
        assertNotNull(petId(ghast));
        assertEquals(Material.CHEST, player.getOpenInventory().getTopInventory().getItem(29).getType());
    }

    @Test
    void secondPlayerCannotClaimGhastAfterFirstConfirmation() {
        TestPlayer first = addPlayer("First");
        TestPlayer second = addPlayer("Second");
        TestGhast ghast = addGhast(2);
        first.getInventory().setItemInMainHand(diary());
        second.getInventory().setItemInMainHand(diary());
        interact(first, ghast);
        interact(second, ghast);
        click(first, 15);
        server.getScheduler().performOneTick();
        String firstPetId = petId(ghast);
        assertNotNull(firstPetId);
        click(second, 15);
        server.getScheduler().performOneTick();
        assertEquals(firstPetId, petId(ghast));
        assertEquals(first.getUniqueId().toString(), ghast.getPersistentDataContainer().get(
                new NamespacedKey(plugin, "owner_uuid"), PersistentDataType.STRING));
    }

    @Test
    void ownGhastOpensMenuWhileOtherInteractionsRemainAvailable() {
        TestPlayer owner = addPlayer("Owner");
        TestPlayer other = addPlayer("Other");
        TestGhast ghast = addGhast(2);
        owner.getInventory().setItemInMainHand(diary());
        interact(owner, ghast);
        click(owner, 15);
        server.getScheduler().performOneTick();
        owner.closeInventory();

        owner.getInventory().setItemInMainHand(new ItemStack(Material.AIR));
        owner.setSneaking(true);
        interact(owner, ghast);
        assertEquals(Material.CHEST, owner.getOpenInventory().getTopInventory().getItem(29).getType());
        PlayerInteractEntityEvent secondHand = new PlayerInteractEntityEvent(owner, ghast, EquipmentSlot.OFF_HAND);
        Bukkit.getPluginManager().callEvent(secondHand);
        assertTrue(secondHand.isCancelled());
        owner.closeInventory();
        owner.setSneaking(false);

        PlayerInteractEntityEvent ride = new PlayerInteractEntityEvent(owner, ghast, EquipmentSlot.HAND);
        Bukkit.getPluginManager().callEvent(ride);
        assertFalse(ride.isCancelled());
        other.setSneaking(true);
        PlayerInteractEntityEvent foreign = new PlayerInteractEntityEvent(other, ghast, EquipmentSlot.HAND);
        Bukkit.getPluginManager().callEvent(foreign);
        assertFalse(foreign.isCancelled());
    }

    @Test
    void diaryCannotTameBabyOrWhenPermissionIsRevoked() {
        TestPlayer owner = addPlayer("Owner");
        TestGhast ghast = addGhast(2);
        owner.getInventory().setItemInMainHand(diary());
        ghast.setBaby();
        interact(owner, ghast);
        assertNull(petId(ghast));
        assertNull(owner.getOpenInventory().getTopInventory());

        ghast.setAdult();
        interact(owner, ghast);
        owner.addAttachment(plugin, "happyghastpet.use", false);
        click(owner, 15);
        server.getScheduler().performOneTick();
        assertNull(petId(ghast));
    }

    @Test
    void diaryAirUseCanTargetGhastButNotThroughObstacles() {
        TestPlayer player = addPlayer("Owner");
        TestGhast ghast = addGhast(2);
        world.target = ghast;
        ItemStack diary = diary();
        player.getInventory().setItemInMainHand(diary);
        PlayerInteractEvent event = new PlayerInteractEvent(player, Action.RIGHT_CLICK_AIR, diary,
                null, BlockFace.SELF, EquipmentSlot.HAND);
        Bukkit.getPluginManager().callEvent(event);
        assertEquals(Material.LIME_STAINED_GLASS_PANE, player.getOpenInventory().getTopInventory().getItem(15).getType());
        player.closeInventory();

        player.visible = false;
        PlayerInteractEvent blocked = new PlayerInteractEvent(player, Action.RIGHT_CLICK_AIR, diary,
                null, BlockFace.SELF, EquipmentSlot.HAND);
        Bukkit.getPluginManager().callEvent(blocked);
        assertEquals(Material.WRITABLE_BOOK, player.getOpenInventory().getTopInventory().getItem(13).getType());
        assertNull(petId(ghast));
    }

    @Test
    void diaryListsPetsBeyondTheFirstPage() throws Exception {
        TestPlayer owner = addPlayer("Owner");
        PetRepository repository = new PetRepository(plugin.getDataFolder().toPath().resolve("pets.db").toFile());
        try {
            repository.open();
            for (int i = 1; i <= 10; i++) {
                repository.save(new PetRecord(UUID.randomUUID(), owner.getUniqueId(), owner.getName(), "Ghast " + i,
                        1, 0, 0, LocalDate.now(), null, world.getName(), 0, 65, 0,
                        false, 0, false, false, null, 0, 0, 0));
            }
        } finally {
            repository.close();
        }
        ItemStack diary = diary();
        owner.getInventory().setItemInMainHand(diary);
        Bukkit.getPluginManager().callEvent(new PlayerInteractEvent(owner, Action.RIGHT_CLICK_AIR, diary,
                null, BlockFace.SELF, EquipmentSlot.HAND));
        assertEquals(Material.ARROW, owner.getOpenInventory().getTopInventory().getItem(44).getType());
        click(owner, 44);
        server.getScheduler().performOneTick();
        assertNotNull(owner.getOpenInventory().getTopInventory().getItem(0));
        assertNull(owner.getOpenInventory().getTopInventory().getItem(1));
        click(owner, 0);
        server.getScheduler().performOneTick();
        assertTrue(PlainTextComponentSerializer.plainText().serialize(owner.getOpenInventory().title()).contains("Ghast 10"));
    }

    @Test
    void oldMessagesKeepCustomTextAndReceiveNewDefaults() throws Exception {
        Files.writeString(plugin.getDataFolder().toPath().resolve("messages.yml"),
                "prefix: '&aOld'\ncommon:\n  no-permission: 'custom denial'\n", StandardCharsets.UTF_8);
        Messages messages = new Messages(plugin);
        assertEquals("custom denial", messages.raw("common.no-permission"));
        assertEquals("&bДневник гастов", messages.raw("diary.item-name"));
    }

    private TestPlayer addPlayer(String name) {
        TestPlayer player = new TestPlayer(server, name);
        server.addPlayer(player);
        player.setLocation(new Location(world, 0, 65, 0));
        return player;
    }

    private TestGhast addGhast(double z) {
        TestGhast ghast = new TestGhast(server);
        ghast.setLocation(new Location(world, 0, 65, z));
        ghast.setAdult();
        server.registerEntity(ghast);
        return ghast;
    }

    private ItemStack diary() {
        return Bukkit.getRecipe(new NamespacedKey(plugin, "pet_diary")).getResult();
    }

    private void interact(TestPlayer player, HappyGhast ghast) {
        PlayerInteractEntityEvent event = new PlayerInteractEntityEvent(player, ghast, EquipmentSlot.HAND);
        Bukkit.getPluginManager().callEvent(event);
        assertTrue(event.isCancelled());
    }

    private void click(TestPlayer player, int slot) {
        InventoryClickEvent event = new InventoryClickEvent(player.getOpenInventory(),
                InventoryType.SlotType.CONTAINER, slot, ClickType.LEFT, InventoryAction.PICKUP_ALL);
        Bukkit.getPluginManager().callEvent(event);
        assertTrue(event.isCancelled());
    }

    private String petId(HappyGhast ghast) {
        return ghast.getPersistentDataContainer().get(new NamespacedKey(plugin, "pet_id"), PersistentDataType.STRING);
    }

    private static final class TestPlayer extends PlayerMock {
        private boolean visible = true;
        private TestPlayer(ServerMock server, String name) {
            super(server, name);
        }

        @Override
        public boolean hasLineOfSight(Entity entity) {
            return visible;
        }
    }

    private static final class TestGhast extends HappyGhastMock {
        private TestGhast(ServerMock server) {
            super(server, UUID.randomUUID());
        }

        @Override
        public void setRemoveWhenFarAway(boolean remove) {
            // This MockBukkit method is not implemented; Paper is checked separately.
        }
    }

    private static final class TestWorld extends WorldMock {
        private Entity target;

        @Override
        public RayTraceResult rayTraceEntities(Location start, Vector direction, double distance, double raySize,
                                               Predicate<? super Entity> filter) {
            return target == null ? null : new RayTraceResult(target.getLocation().toVector(), target);
        }
    }
}
