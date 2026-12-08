package com.thatguycy.worlddynamicsengine.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * 验证 {@code WDEresidentMood} 的预期行为及关键边界条件。
 */
class WDEresidentMoodTest {
    @Test
    void legacyResidentStartsAtNeutralMoodAndPersistsUpdates() {
        WDEresident resident = WDEresident.deserialize(Map.of(
                "userUUID", UUID.randomUUID().toString(),
                "username", "Player"
        ));

        assertEquals(50, resident.getMood());
        resident.setMood(73);
        assertEquals(73, WDEresident.deserialize(resident.serialize()).getMood());
    }

    @Test
    void betrayedFaithPersistsAcrossResidentSerialization() {
        WDEresident resident = new WDEresident(UUID.randomUUID(), "Player");
        resident.setBetrayedReligionName("Old Faith");

        WDEresident restored = WDEresident.deserialize(resident.serialize());

        assertEquals("Old Faith", restored.getBetrayedReligionName());
        restored.setBetrayedReligionName("");
        assertEquals("", WDEresident.deserialize(restored.serialize()).getBetrayedReligionName());
    }

    @Test
    void bondedAnimalsPersistAndCanBeRemovedByUuid() {
        WDEresident resident = new WDEresident(UUID.randomUUID(), "Player");
        UUID firstAnimal = UUID.randomUUID();
        UUID secondAnimal = UUID.randomUUID();

        assertTrue(resident.addBondedAnimalUuid(firstAnimal));
        assertTrue(resident.addBondedAnimalUuid(secondAnimal));
        assertFalse(resident.addBondedAnimalUuid(firstAnimal));
        WDEresident restored = WDEresident.deserialize(resident.serialize());
        assertEquals(2, restored.getBondedAnimalUuids().size());
        assertTrue(restored.removeBondedAnimalUuid(firstAnimal));
        assertFalse(restored.removeBondedAnimalUuid(firstAnimal));
        assertEquals(List.of(secondAnimal.toString()), List.copyOf(restored.getBondedAnimalUuids()));
    }

    @Test
    void moodIsBoundedBetweenZeroAndOneHundred() {
        WDEresident resident = new WDEresident(UUID.randomUUID(), "Player");

        resident.setMood(-5);
        assertEquals(0, resident.getMood());
        resident.setMood(105);
        assertEquals(100, resident.getMood());
    }

    @Test
    void temporaryMoodChangesExpireAndSurviveSerialization() {
        WDEresident resident = new WDEresident(UUID.randomUUID(), "Player");
        long now = System.currentTimeMillis();
        long expiresAt = now + 60_000L;

        resident.addMoodChange(12, expiresAt);
        assertEquals(62, resident.getMoodAt(now));

        WDEresident restored = WDEresident.deserialize(resident.serialize());
        assertEquals(62, restored.getMoodAt(now));
        assertEquals(50, restored.getMoodAt(expiresAt));
        assertTrue(restored.refreshMood(expiresAt));
        assertEquals(50, restored.getMood());
    }

    @Test
    void persistentMoodChangesSurviveSerializationAndReplaceWithoutExpiring() {
        WDEresident resident = new WDEresident(UUID.randomUUID(), "Player");
        long now = System.currentTimeMillis();
        String prefix = "doctrine|gardin233:wder/armor_wearing|";
        String compliant = prefix + "gardin233:wder/armor_wearing/naked|compliant";
        String violation = prefix + "gardin233:wder/armor_wearing/naked|violation";
        resident.addMoodChange(
                "doctrine:gardin233:wder/armor_wearing:gardin233:wder/armor_wearing/naked:violation",
                -7, now + 30L * 60L * 1000L);
        assertEquals(43, resident.getMoodAt(now));

        assertTrue(resident.replacePersistentMoodChanges(prefix, compliant, 9));
        assertEquals(59, resident.getMoodAt(now));
        assertEquals(59, resident.getMoodAt(now + 365L * 24L * 60L * 60L * 1000L));
        assertFalse(resident.replacePersistentMoodChanges(prefix, compliant, 9));

        WDEresident restored = WDEresident.deserialize(resident.serialize());
        assertEquals(59, restored.getMoodAt(now));
        assertEquals(1, restored.getActiveMoodChanges(now).size());
        WDEresident.MoodChangeEntry entry = restored.getActiveMoodChanges(now).getFirst();
        assertTrue(entry.permanent());
        assertEquals(9, entry.delta());

        assertTrue(restored.replacePersistentMoodChanges(prefix, violation, -6));
        assertEquals(44, restored.getMoodAt(now));
        assertTrue(restored.replacePersistentMoodChanges(prefix, null, 0));
        assertEquals(50, restored.getMoodAt(now));
    }

    @Test
    void migratesOldDoctrineNamespaceInPersistedMoodSources() {
        long now = System.currentTimeMillis();
        String oldTemporarySource =
                "doctrine|namespace:wder/killing_innocent_animals|"
                        + "namespace:wder/killing_innocent_animals/abhor|violation";
        String oldPersistentSource =
                "doctrine|namespace:wder/armor_wearing|"
                        + "namespace:wder/armor_wearing/naked|compliant";
        WDEresident resident = WDEresident.deserialize(Map.of(
                "userUUID", UUID.randomUUID().toString(),
                "username", "Player",
                "moodChanges", List.of(Map.of(
                        "source", oldTemporarySource,
                        "delta", -3,
                        "expiresAt", now + 60_000L)),
                "persistentMoodChanges", Map.of(oldPersistentSource, 5)));

        List<WDEresident.MoodChangeEntry> entries = resident.getActiveMoodChanges(now);

        assertEquals(2, entries.size());
        assertTrue(entries.stream().anyMatch(entry -> entry.source().equals(
                oldTemporarySource.replace("namespace:wder/", "gardin233:wder/"))));
        assertTrue(entries.stream().anyMatch(entry -> entry.source().equals(
                oldPersistentSource.replace("namespace:wder/", "gardin233:wder/"))));
    }

    @Test
    void migratesLegacyWarDoctrineMoodSources() {
        long now = System.currentTimeMillis();
        String oldTemporarySource = "doctrine|namespace:wde/war|namespace:wde/war/want|compliant";
        String oldPersistentSource = "doctrine|namespace:wde/war|namespace:wde/war/hate|violation";
        WDEresident resident = WDEresident.deserialize(Map.of(
                "userUUID", UUID.randomUUID().toString(),
                "username", "Player",
                "moodChanges", List.of(Map.of(
                        "source", oldTemporarySource,
                        "delta", 3,
                        "expiresAt", now + 60_000L)),
                "persistentMoodChanges", Map.of(oldPersistentSource, -5)));

        List<WDEresident.MoodChangeEntry> entries = resident.getActiveMoodChanges(now);

        assertTrue(entries.stream().anyMatch(entry -> entry.source().equals(
                "doctrine|gardin233:wder/war|gardin233:wder/war/want|compliant")));
        assertTrue(entries.stream().anyMatch(entry -> entry.source().equals(
                "doctrine|gardin233:wder/war|gardin233:wder/war/hate|violation")));
    }

    @Test
    void alchemyDependencyAndSatisfactionDecaySurviveSerialization() {
        WDEresident resident = new WDEresident(UUID.randomUUID(), "Player");
        long now = System.currentTimeMillis();

        assertTrue(resident.consumeAlchemyPotion(now, 30, 30, 10, 20));
        assertEquals(30, resident.getAlchemyDependencyPercent());
        assertEquals(100.0, resident.getAlchemySatisfaction());
        assertEquals(89.4, resident.getAlchemySatisfactionAt(
                now + 3_600_000L, 10, 20), 0.0001);

        long afterOneHour = now + 3_600_000L;
        assertTrue(resident.applyAlchemySplashHit(afterOneHour, 25, 10, 20));
        assertEquals(64.4, resident.getAlchemySatisfaction(), 0.0001);

        WDEresident restored = WDEresident.deserialize(resident.serialize());
        assertEquals(30, restored.getAlchemyDependencyPercent());
        assertEquals(64.4, restored.getAlchemySatisfaction(), 0.0001);
        assertEquals(53.8, restored.getAlchemySatisfactionAt(
                afterOneHour + 3_600_000L, 10, 20), 0.0001);

        WDEresident fullyDependent = new WDEresident(UUID.randomUUID(), "Player");
        fullyDependent.consumeAlchemyPotion(now, 100, 0, 10, 20);
        assertEquals(88.0, fullyDependent.getAlchemySatisfactionAt(
                now + 3_600_000L, 10, 20), 0.0001);
    }

    @Test
    void consecutivePotionDrinksPersistAndResetAfterTheirWindow() {
        WDEresident resident = new WDEresident(UUID.randomUUID(), "Player");
        long now = System.currentTimeMillis();
        long window = 10 * 60_000L;

        assertEquals(1, resident.recordAlchemyPotionDrink(now, window));
        assertEquals(2, resident.recordAlchemyPotionDrink(now + window, window));
        WDEresident restored = WDEresident.deserialize(resident.serialize());
        assertEquals(3, restored.recordAlchemyPotionDrink(now + 2 * window, window));
        assertEquals(1, restored.recordAlchemyPotionDrink(now + 3 * window + 1, window));
    }

    @Test
    void clearingTemporaryMoodChangesKeepsPersistentDoctrineAndOneFreshRebirth() {
        WDEresident resident = new WDEresident(UUID.randomUUID(), "Player");
        long now = System.currentTimeMillis();
        resident.addMoodChange("rebirth", 10, now + 60_000L);
        resident.addMoodChange("townDeath", -4, now + 60_000L);
        resident.replacePersistentMoodChanges("doctrine|armor|",
                "doctrine|armor|attitude|compliant", 8);

        assertTrue(resident.clearTemporaryMoodChanges());
        resident.addMoodChange("rebirth", 10, now + 120_000L);

        List<WDEresident.MoodChangeEntry> active = resident.getActiveMoodChanges(now);
        assertEquals(2, active.size());
        assertEquals(1, active.stream().filter(change -> change.source().equals("rebirth")).count());
        assertTrue(active.stream().anyMatch(change ->
                change.permanent() && change.source().equals("doctrine|armor|attitude|compliant")));
        assertEquals(68, resident.getMoodAt(now));
    }

    @Test
    void dehumanizedStatusKeepsMoodChangesAndPersistentModifiersActive() {
        WDEresident resident = new WDEresident(UUID.randomUUID(), "Player");
        long now = System.currentTimeMillis();
        resident.addMoodChange("relief", 40, now + 60_000L);
        resident.replacePersistentMoodChanges("doctrine|armor|", "doctrine|armor|attitude|compliant", 10);
        resident.addInspirationCharge("arrow_armor_piercing");
        resident.addInspirationCharge("animal_taming");

        resident.setDehumanized(true);
        assertEquals(50, resident.getMoodAt(now));
        assertTrue(resident.getActiveMoodChanges(now).isEmpty());
        assertEquals(0, resident.getInspirationCharges("arrow_armor_piercing"));
        assertEquals(0, resident.getInspirationCharges("animal_taming"));
        assertEquals(25, resident.addMoodChange("manual", -25, now + 60_000L));
        assertTrue(resident.replacePersistentMoodChanges(
                "void_delight|", "void_delight|permanent", 8));
        assertEquals(33, resident.getMoodAt(now));

        WDEresident restored = WDEresident.deserialize(resident.serialize());
        assertTrue(restored.isDehumanized());
        assertEquals(33, restored.getMood());
        assertEquals(2, restored.getActiveMoodChanges(now).size());
        assertTrue(restored.replacePersistentMoodChanges("doctrine|armor|",
                "doctrine|armor|attitude|violation", -20));
        assertEquals(13, restored.getMood());
        restored.setDehumanized(false);
        assertFalse(restored.isDehumanized());
        assertEquals(23, restored.addMoodChange("manual", 10, now + 60_000L));
    }

    @Test
    void onlyOneInspirationAcrossAllTypesSurvivesSerializationAndIsConsumed() {
        long start = System.currentTimeMillis();
        long interval = 5L * 60L * 1000L;
        WDEresident resident = new WDEresident(UUID.randomUUID(), "Player");

        assertFalse(resident.advanceInspirationCheckIfDue(start + interval - 1L, interval));
        assertTrue(resident.advanceInspirationCheckIfDue(start + interval + 10L, interval));
        assertTrue(resident.addInspirationCharge("arrow_armor_piercing", start + interval + 10L));
        assertFalse(resident.addInspirationCharge("arrow_armor_piercing"));
        assertFalse(resident.addInspirationCharge("animal_taming"));
        assertTrue(resident.hasPendingInspiration());
        assertEquals("arrow_armor_piercing", resident.getPendingInspiration());

        WDEresident restored = WDEresident.deserialize(resident.serialize());
        assertEquals(1, restored.getInspirationCharges("arrow_armor_piercing"));
        assertEquals(0, restored.getInspirationCharges("animal_taming"));
        assertFalse(restored.advanceInspirationCheckIfDue(start + interval * 2L + 9L, interval));
        assertTrue(restored.advanceInspirationCheckIfDue(start + interval * 2L + 10L, interval));
        assertFalse(restored.consumeInspirationCharge("animal_taming"));
        assertTrue(restored.consumeInspirationCharge("arrow_armor_piercing"));
        assertFalse(restored.hasPendingInspiration());
        assertTrue(restored.addInspirationCharge("animal_taming"));
        assertEquals(1, restored.getInspirationCharges("animal_taming"));
        assertFalse(restored.consumeInspirationCharge("arrow_armor_piercing"));
    }

    @Test
    void unusedInspirationExpiresAfterTenMinutesAndPersistsItsDeadline() {
        long issuedAt = System.currentTimeMillis();
        long expiresAt = issuedAt
                + WDEresident.MAX_INSPIRATION_DURATION_MINUTES * 60L * 1000L;
        WDEresident resident = new WDEresident(UUID.randomUUID(), "Player");

        assertTrue(resident.addInspirationCharge("arrow_armor_piercing", issuedAt));
        WDEresident restored = WDEresident.deserialize(resident.serialize());

        assertEquals(expiresAt, restored.getInspirationExpiresAt());
        assertTrue(restored.hasPendingInspiration(expiresAt - 1L));
        assertTrue(restored.expireInspirationIfNeeded(expiresAt));
        assertFalse(restored.hasPendingInspiration(expiresAt));
        assertEquals(0, restored.getInspirationCharges("arrow_armor_piercing"));
    }

    @Test
    void legacyResidentWithMultipleInspirationTypesRestoresOnlyOne() {
        WDEresident resident = new WDEresident(UUID.randomUUID(), "Player");
        Map<String, Object> serialized = new java.util.LinkedHashMap<>(resident.serialize());
        serialized.put("inspirationCharges", Map.of(
                "arrow_armor_piercing", 4,
                "animal_taming", 2));

        WDEresident restored = WDEresident.deserialize(serialized);

        int restoredCount = restored.getInspirationCharges("arrow_armor_piercing")
                + restored.getInspirationCharges("animal_taming");
        assertEquals(1, restoredCount);
        assertTrue(restored.hasPendingInspiration());
    }

    @Test
    void stretchInspirationExpiryPersistsAndClearsWithInspirationState() {
        WDEresident resident = new WDEresident(UUID.randomUUID(), "Player");
        long expiresAt = System.currentTimeMillis() + 15L * 60L * 1000L;
        resident.setStretchInspirationExpiresAt(expiresAt);

        WDEresident restored = WDEresident.deserialize(resident.serialize());

        assertEquals(expiresAt, restored.getStretchInspirationExpiresAt());
        restored.clearInspirationCharges();
        assertEquals(0L, restored.getStretchInspirationExpiresAt());
    }

    @Test
    void persistentHumanityShameIsNotStackedAndClearsOnDehumanization() {
        WDEresident resident = new WDEresident(UUID.randomUUID(), "Player");
        String prefix = "nonhumanization_shame|";
        String source = prefix + "permanent";

        resident.replacePersistentMoodChanges(prefix, source, -15);
        resident.replacePersistentMoodChanges(prefix, source, -15);
        assertEquals(35, resident.getMood());
        assertEquals(1, resident.getActiveMoodChanges(System.currentTimeMillis()).size());

        resident.setDehumanized(true);
        assertEquals(50, resident.getMood());
        assertTrue(resident.getActiveMoodChanges(System.currentTimeMillis()).isEmpty());
    }

    @Test
    void clearingMoodChangesRemovesTimedAndPersistentModifiersOnly() {
        WDEresident resident = new WDEresident(UUID.randomUUID(), "Player");
        long now = System.currentTimeMillis();
        resident.addMoodChange("relief", 20, now + 60_000L);
        resident.replacePersistentMoodChanges("doctrine|armor|", "doctrine|armor|naked|compliant", 8);
        resident.addFlag("wde:manual_collapse");

        resident.clearMoodChanges();

        assertEquals(50, resident.getMood());
        assertTrue(resident.getActiveMoodChanges(now).isEmpty());
        assertTrue(resident.hasFlag("wde:manual_collapse"));
        assertFalse(resident.isDehumanized());
    }

    @Test
    void legacyMoodWithoutTimedChangesMigratesToThirtyMinuteDelta() {
        long now = System.currentTimeMillis();
        WDEresident resident = WDEresident.deserialize(Map.of(
                "userUUID", UUID.randomUUID().toString(),
                "username", "Player",
                "mood", 70
        ));

        assertEquals(70, resident.getMoodAt(now));
        assertEquals(50, resident.getMoodAt(now + 30L * 60L * 1000L + 1000));
    }

    @Test
    void activeCollapseAndExpirySurviveSerialization() {
        WDEresident resident = new WDEresident(UUID.randomUUID(), "Player");
        long expiresAt = System.currentTimeMillis() + 60_000L;

        resident.setActiveCollapse("faith_crisis", expiresAt);
        resident.addFlag("wde:manual_collapse");
        WDEresident restored = WDEresident.deserialize(resident.serialize());

        assertEquals("faith_crisis", restored.getActiveCollapseId());
        assertEquals(expiresAt, restored.getActiveCollapseExpiresAt());
        assertTrue(restored.hasFlag("wde:manual_collapse"));
        assertTrue(restored.hasActiveCollapse(System.currentTimeMillis()));
    }

    @Test
    void expiredCollapseIsPreservedForCompletionAfterReconnect() {
        WDEresident resident = WDEresident.deserialize(Map.of(
                "userUUID", UUID.randomUUID().toString(),
                "username", "Player",
                "activeCollapseId", "humanity_collapse",
                "activeCollapseExpiresAt", System.currentTimeMillis() - 1_000L
        ));

        assertEquals("humanity_collapse", resident.getActiveCollapseId());
        assertFalse(resident.hasActiveCollapse(System.currentTimeMillis()));
    }

    @Test
    void reliefBonusIsASeparateExpiringMoodChange() {
        WDEresident resident = new WDEresident(UUID.randomUUID(), "Player");
        long now = System.currentTimeMillis();
        long expiresAt = now + 30L * 60L * 1000L;

        resident.addMoodChange("relief", 40, expiresAt);

        assertEquals(90, resident.getMoodAt(now));
        WDEresident restored = WDEresident.deserialize(resident.serialize());
        assertEquals(90, restored.getMoodAt(now));
        assertEquals(50, restored.getMoodAt(expiresAt));
    }

    @Test
    void repeatedCompliantAndViolatedActionsStackAndExpireIndependently() {
        WDEresident resident = new WDEresident(UUID.randomUUID(), "Player");
        long now = System.currentTimeMillis();
        long firstExpiry = now + 10_000L;
        long secondExpiry = now + 20_000L;

        resident.addMoodChange("animalKilling", -4, firstExpiry);
        resident.addMoodChange("animalKilling", -4, secondExpiry);
        assertEquals(42, resident.getMoodAt(now));
        assertEquals(46, resident.getMoodAt(firstExpiry));
        assertEquals(50, resident.getMoodAt(secondExpiry));

        WDEresident compliant = new WDEresident(UUID.randomUUID(), "Player");
        long thirdExpiry = now + 30_000L;
        long fourthExpiry = now + 40_000L;
        compliant.addMoodChange("humanMeat", 6, thirdExpiry);
        compliant.addMoodChange("humanMeat", 6, fourthExpiry);
        assertEquals(62, compliant.getMoodAt(now));
        assertEquals(56, compliant.getMoodAt(thirdExpiry));
        assertEquals(50, compliant.getMoodAt(fourthExpiry));
    }

    @Test
    void changesAddedAtMoodCapRemainStackedUntilTheirOwnExpiry() {
        WDEresident resident = new WDEresident(UUID.randomUUID(), "Player");
        long now = System.currentTimeMillis();
        long firstExpiry = now + 10_000L;
        long secondExpiry = now + 20_000L;

        resident.addMoodChange("doctrine", 80, firstExpiry);
        resident.addMoodChange("doctrine", 40, secondExpiry);

        assertEquals(100, resident.getMoodAt(now));
        assertEquals(90, resident.getMoodAt(firstExpiry));
        assertEquals(50, resident.getMoodAt(secondExpiry));
    }

    @Test
    void activeMoodChangeDetailsIncludeSourceAndIgnoreExpiredEntries() {
        WDEresident resident = new WDEresident(UUID.randomUUID(), "Player");
        long now = System.currentTimeMillis();
        long firstExpiry = now + 1_000L;
        long secondExpiry = now + 2_000L;
        resident.addMoodChange("animalKilling", 3, firstExpiry);
        resident.addMoodChange("food:human_meat", -5, secondExpiry);

        List<WDEresident.MoodChangeEntry> changes = resident.getActiveMoodChanges(now);

        assertEquals(2, changes.size());
        assertEquals("animalKilling", changes.get(0).source());
        assertEquals(3, changes.get(0).delta());
        assertEquals("food:human_meat", changes.get(1).source());
        assertEquals(-5, changes.get(1).delta());
        List<WDEresident.MoodChangeEntry> remaining = resident.getActiveMoodChanges(firstExpiry + 1L);
        assertEquals(1, remaining.size());
        assertEquals("food:human_meat", remaining.getFirst().source());
    }

    @Test
    void comfortSleepTrackingSurvivesSerializationAndCanBeReset() {
        WDEresident resident = new WDEresident(UUID.randomUUID(), "Player");
        resident.startComfortSleepTracking(72_000L);

        WDEresident restored = WDEresident.deserialize(resident.serialize());
        assertTrue(restored.isComfortSleepTracking());
        assertEquals(72_000L, restored.getLastComfortSleepPlayedTicks());

        restored.recordComfortSleep(80_000L);
        assertEquals(80_000L, WDEresident.deserialize(restored.serialize())
                .getLastComfortSleepPlayedTicks());

        restored.stopComfortSleepTracking();
        assertFalse(restored.isComfortSleepTracking());
        assertEquals(-1L, restored.getLastComfortSleepPlayedTicks());
    }
}
