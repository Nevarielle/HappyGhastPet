package com.nevarielle.happyghastpet;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PetRepositoryTest {
    @TempDir
    Path directory;

    @Test
    void migratesAnExistingDatabaseAndKeepsPetAndStorageData() throws Exception {
        Path database = directory.resolve("pets.db");
        UUID petId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID trustedId = UUID.randomUUID();
        try (var connection = DriverManager.getConnection("jdbc:sqlite:" + database);
             Statement statement = connection.createStatement()) {
            statement.executeUpdate("""
                    CREATE TABLE pets (
                        pet_id TEXT PRIMARY KEY, owner_uuid TEXT NOT NULL, owner_name TEXT NOT NULL,
                        pet_name TEXT NOT NULL, level INTEGER NOT NULL, exp INTEGER NOT NULL,
                        daily_exp INTEGER NOT NULL, daily_date TEXT NOT NULL, entity_uuid TEXT,
                        world TEXT, x REAL NOT NULL, y REAL NOT NULL, z REAL NOT NULL, dismissed INTEGER NOT NULL
                    )
                    """);
            statement.executeUpdate("CREATE TABLE pet_storage (pet_id TEXT PRIMARY KEY, data TEXT NOT NULL)");
            statement.executeUpdate("""
                    CREATE TABLE trusted_players (
                        pet_id TEXT NOT NULL, player_uuid TEXT NOT NULL, player_name TEXT NOT NULL,
                        PRIMARY KEY (pet_id, player_uuid)
                    )
                    """);
            try (PreparedStatement pet = connection.prepareStatement(
                    "INSERT INTO pets VALUES (?, ?, 'owner', 'Ghast', 7, 40, 3, '2026-12-01', NULL, 'world', 1, 70, 2, 0)");
                 PreparedStatement storage = connection.prepareStatement("INSERT INTO pet_storage VALUES (?, 'stored-items')");
                 PreparedStatement trust = connection.prepareStatement("INSERT INTO trusted_players VALUES (?, ?, 'friend')")) {
                pet.setString(1, petId.toString());
                pet.setString(2, ownerId.toString());
                pet.executeUpdate();
                storage.setString(1, petId.toString());
                storage.executeUpdate();
                trust.setString(1, petId.toString());
                trust.setString(2, trustedId.toString());
                trust.executeUpdate();
            }
        }

        PetRepository repository = new PetRepository(database.toFile());
        try {
            repository.open();
            PetRecord pet = repository.findByPetId(petId).orElseThrow();
            assertEquals(ownerId, pet.ownerUuid());
            assertEquals(7, pet.level());
            assertEquals(40, pet.exp());
            assertEquals(LocalDate.of(2026, 12, 1), pet.dailyDate());
            assertFalse(pet.parked());
            assertEquals("stored-items", repository.loadStorage(petId));
            assertTrue(repository.isTrusted(petId, trustedId));
            pet.level(8);
            repository.save(pet);
        } finally {
            repository.close();
        }

        PetRepository reopened = new PetRepository(database.toFile());
        try {
            reopened.open();
            assertEquals(8, reopened.findByPetId(petId).orElseThrow().level());
            assertEquals("stored-items", reopened.loadStorage(petId));
            assertTrue(reopened.isTrusted(petId, trustedId));
        } finally {
            reopened.close();
        }
    }
}
