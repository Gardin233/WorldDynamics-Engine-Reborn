package com.thatguycy.worlddynamicsengine.manager;

import com.palmergames.bukkit.towny.TownyUniverse;
import com.palmergames.bukkit.towny.object.Nation;
import com.palmergames.bukkit.towny.object.Resident;
import com.palmergames.bukkit.towny.object.Town;
import com.palmergames.bukkit.towny.object.TownBlock;
import com.palmergames.bukkit.towny.object.TownBlockType;
import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import com.thatguycy.worlddynamicsengine.manager.governance.NationManager;
import com.thatguycy.worlddynamicsengine.manager.governance.TownManager;
import com.thatguycy.worlddynamicsengine.manager.ideology.religion.ReligionManager;
import com.thatguycy.worlddynamicsengine.manager.organization.WarManager;
import com.thatguycy.worlddynamicsengine.manager.storage.DataStorageManager;
import com.thatguycy.worlddynamicsengine.manager.war.TownOwnershipHistory;
import com.thatguycy.worlddynamicsengine.model.HonorsLedger;
import com.thatguycy.worlddynamicsengine.model.WDEorg;
import com.thatguycy.worlddynamicsengine.model.WDEreligion;
import com.thatguycy.worlddynamicsengine.model.WDEresident;
import com.thatguycy.worlddynamicsengine.model.WDEtown;
import com.thatguycy.worlddynamicsengine.model.war.WarReason;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Calculates current honor holders and records post-installation war achievements. */
public final class HonorsManager {
    public static final String MILITARY_HEGEMONY = "military_hegemony";
    public static final String CULTURE_HEGEMONY = "culture_hegemony";
    public static final String ECONOMIC_HEGEMONY = "economic_hegemony";
    public static final String THEODOSIAN_WALL = "theodosian_wall";
    public static final String HUNDRED_BATTLES_LION = "hundred_battles_lion";
    public static final String LORD_OF_ALL_NATIONS = "lord_of_all_nations";
    public static final String MASTER_OF_RACES = "master_of_races";
    public static final String KING_OF_CRUSADERS = "king_of_crusaders";
    public static final String ONE_MAN_TIGER = "one_man_tiger";
    public static final String WORLD_EMPORIUM = "world_emporium";
    public static final String WORLD_DESIRED_CITY = "world_desired_city";
    public static final String MELTING_POT = "melting_pot";
    public static final String FREE_CITY = "free_city";
    public static final String KING_OF_KINGS = "king_of_kings";
    public static final String GREAT_POWERS = "great_powers";

    private static final String LEDGER_CATEGORY = "honors";
    private static final String LEDGER_KEY = "global";

    public record Holder(String name, double value) {}
    public record Award(String id, List<Holder> holders) {}
    private record TownMetrics(Town town, WDEtown data, int residents, int plots, double wealth) {}
    private record NationMetrics(Nation nation, int population, int conscripts,
                                 double treasury, int residentCultures) {}

    private final WorldDynamicsEngine plugin;
    private final HonorsLedger ledger;

    public HonorsManager(WorldDynamicsEngine plugin) {
        this.plugin = plugin;
        Map<String, HonorsLedger> stored = plugin.getDataStorageManager()
                .loadStringKeyed(LEDGER_CATEGORY, HonorsLedger.class);
        ledger = stored.getOrDefault(LEDGER_KEY, new HonorsLedger());
    }

    public boolean isEnabled() {
        return plugin.getHonorsConfig() == null
                || plugin.getHonorsConfig().getBoolean("honors.enabled", true);
    }

    public synchronized long getWarParticipationCount(Nation nation) {
        return nation == null ? 0L : ledger.get(nation.getUUID(), HonorsLedger.WAR_PARTICIPATIONS);
    }

    public synchronized long getDefensiveWarWins(Nation nation) {
        return nation == null ? 0L : ledger.get(nation.getUUID(), HonorsLedger.DEFENSIVE_WAR_WINS);
    }

    public synchronized long getHolyWarsInitiated(Nation nation) {
        return nation == null ? 0L : ledger.get(nation.getUUID(), HonorsLedger.HOLY_WARS_INITIATED);
    }

    public synchronized void warStarted(WarManager.MilitaryWarState war) {
        warStarted(war, war == null ? null : war.getAttackerNationName());
    }

    public synchronized void warStarted(WarManager.MilitaryWarState war, String declarer) {
        if (war == null) return;
        Set<UUID> participants = new LinkedHashSet<>();
        participants.addAll(resolveNationIds(war.getAttackerNationNames()));
        participants.addAll(resolveNationIds(war.getDefenderNationNames()));
        Nation initiator = plugin.getNationManager().getTownyNation(declarer);
        String warId = war.getWarKey() + ":" + war.getStartedAt();
        if (ledger.recordWarStarted(warId, participants,
                initiator == null ? null : initiator.getUUID(), war.getReason() == WarReason.HOLY_WAR)) {
            saveLedger();
        }
    }

    public synchronized void defensiveWarWon(WarManager.MilitaryWarState war) {
        if (war == null) return;
        String warId = war.getWarKey() + ":" + war.getStartedAt();
        if (ledger.recordDefensiveWin(warId, resolveNationIds(war.getDefenderNationNames()))) {
            saveLedger();
        }
    }

    public List<Award> currentAwards() {
        if (!isEnabled()) return List.of();
        List<NationMetrics> nations = nationMetrics();
        List<TownMetrics> towns = townMetrics();
        Map<UUID, Long> culturalFollowers = culturalFollowerCounts();

        List<Award> awards = new ArrayList<>();
        awards.add(new Award(MILITARY_HEGEMONY, winners(nations,
                entry -> entry.nation().getName(), entry -> entry.conscripts())));
        awards.add(new Award(CULTURE_HEGEMONY, mapWinners(culturalFollowers, this::religionName)));
        awards.add(new Award(ECONOMIC_HEGEMONY, winners(nations,
                entry -> entry.nation().getName(), entry -> entry.treasury())));
        awards.add(new Award(THEODOSIAN_WALL, winners(nations,
                entry -> entry.nation().getName(), entry -> getDefensiveWarWins(entry.nation()))));
        awards.add(new Award(HUNDRED_BATTLES_LION, winners(nations,
                entry -> entry.nation().getName(), entry -> getWarParticipationCount(entry.nation()))));
        awards.add(new Award(LORD_OF_ALL_NATIONS, winners(nations,
                entry -> entry.nation().getName(), entry -> entry.nation().getNumTowns())));
        awards.add(new Award(MASTER_OF_RACES, winners(nations,
                entry -> entry.nation().getName(), entry -> entry.residentCultures())));
        awards.add(new Award(KING_OF_CRUSADERS, winners(nations,
                entry -> entry.nation().getName(), entry -> getHolyWarsInitiated(entry.nation()))));

        List<TownMetrics> worldCities = worldDesiredCities(towns);
        awards.add(new Award(ONE_MAN_TIGER, oneManTigers(towns)));
        awards.add(new Award(WORLD_EMPORIUM, worldEmporia(towns)));
        awards.add(new Award(WORLD_DESIRED_CITY, mapHolders(worldCities,
                entry -> entry.town().getName(), TownMetrics::wealth)));
        awards.add(new Award(MELTING_POT, winners(towns,
                entry -> entry.town().getName(), entry -> distinctCultures(entry.town().getResidents()))));
        awards.add(new Award(FREE_CITY, freeCities(towns)));
        awards.add(new Award(KING_OF_KINGS, sovereignEmpires()));
        awards.add(new Award(GREAT_POWERS, greatPowers(nations)));
        return List.copyOf(awards);
    }

    public List<Holder> greatPowers() {
        if (!isEnabled()) return List.of();
        return greatPowers(nationMetrics());
    }

    private List<NationMetrics> nationMetrics() {
        List<NationMetrics> result = new ArrayList<>();
        for (Nation nation : TownyUniverse.getInstance().getNations()) {
            int conscripts = 0;
            for (Town town : nation.getTowns()) {
                WDEtown data = plugin.getTownManager().getTown(town.getName());
                if (data == null) continue;
                for (Resident resident : town.getResidents()) {
                    if (resident != null && !resident.isNPC() && data.isConscript(resident.getName())) {
                        conscripts++;
                    }
                }
            }
            result.add(new NationMetrics(nation, nonNpcResidents(nation.getResidents()),
                    conscripts, nationTreasury(nation),
                    distinctCultures(nation.getResidents())));
        }
        return result;
    }

    private List<TownMetrics> townMetrics() {
        List<TownMetrics> result = new ArrayList<>();
        for (Town town : TownyUniverse.getInstance().getTowns()) {
            if (town.isRuined()) continue;
            WDEtown data = plugin.getTownManager().getTown(town.getName());
            if (data == null) continue;
            result.add(new TownMetrics(town, data, nonNpcResidents(town.getResidents()),
                    town.getNumTownBlocks(), Math.max(0D, data.getWealth())));
        }
        return result;
    }

    private Map<UUID, Long> culturalFollowerCounts() {
        Map<UUID, Long> counts = new LinkedHashMap<>();
        ReligionManager religions = plugin.getReligionManager();
        for (Resident townyResident : TownyUniverse.getInstance().getResidents()) {
            if (townyResident == null || townyResident.isNPC()) continue;
            WDEresident resident = plugin.getResidentManager().getResident(townyResident.getUUID());
            if (resident == null) continue;
            WDEreligion religion = religions.getReligion(resident.getReligionName());
            if (religion == null || religion.isPlayerExcommunicated(resident.getUserUUID())) continue;
            counts.merge(religion.getIdeologyUuid(), 1L, Long::sum);
        }
        return counts;
    }

    private String religionName(UUID ideologyId) {
        for (WDEreligion religion : plugin.getReligionManager().getAllReligions()) {
            if (religion.getIdeologyUuid().equals(ideologyId)) return religion.getReligionName();
        }
        return ideologyId.toString();
    }

    private int distinctCultures(Collection<Resident> residents) {
        if (residents == null || residents.isEmpty()) return 0;
        Set<UUID> cultures = new LinkedHashSet<>();
        ReligionManager religions = plugin.getReligionManager();
        for (Resident resident : residents) {
            if (resident == null || resident.isNPC()) continue;
            WDEresident data = plugin.getResidentManager().getResident(resident.getUUID());
            if (data == null) continue;
            WDEreligion religion = religions.getReligion(data.getReligionName());
            if (religion != null && !religion.isPlayerExcommunicated(resident.getUUID())) {
                cultures.add(religion.getIdeologyUuid());
            }
        }
        return cultures.size();
    }

    private List<TownMetrics> worldDesiredCities(List<TownMetrics> towns) {
        if (towns.isEmpty()) return List.of();
        int mostPlots = towns.stream().mapToInt(TownMetrics::plots).max().orElse(0);
        int mostResidents = towns.stream().mapToInt(TownMetrics::residents).max().orElse(0);
        double mostWealth = towns.stream().mapToDouble(TownMetrics::wealth).max().orElse(0D);
        return towns.stream()
                .filter(town -> town.plots() == mostPlots
                        && town.residents() == mostResidents
                        && Double.compare(town.wealth(), mostWealth) == 0)
                .sorted(Comparator.comparing(entry -> entry.town().getName(),
                        String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    private List<Holder> oneManTigers(List<TownMetrics> towns) {
        List<Double> townWealths = towns.stream().map(TownMetrics::wealth).toList();
        return towns.stream()
                .filter(town -> isTownEconomyTopTen(town.wealth(), townWealths))
                .filter(town -> town.residents() == 1)
                .filter(town -> !town.town().hasUnlimitedClaims()
                        && town.town().getMaxTownBlocks() > 0
                        && town.plots() == town.town().getMaxTownBlocks())
                .map(town -> new Holder(town.town().getName(), town.wealth()))
                .sorted(Comparator.comparing(Holder::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    static boolean isTownEconomyTopTen(double wealth, Collection<Double> townWealths) {
        if (!Double.isFinite(wealth)) return false;
        return townWealths.stream()
                .filter(Double::isFinite)
                .filter(otherWealth -> otherWealth > wealth)
                .limit(10)
                .count() < 10;
    }

    private List<Holder> worldEmporia(List<TownMetrics> towns) {
        Map<String, Double> embassyNationCounts = new LinkedHashMap<>();
        for (TownMetrics town : towns) {
            Set<UUID> foreignNations = new LinkedHashSet<>();
            Nation hostNation = town.town().getNationOrNull();
            for (TownBlock block : town.town().getTownBlocks()) {
                if (!TownBlockType.EMBASSY.equals(block.getType())) continue;
                Resident owner = block.getResidentOrNull();
                Town ownerTown = owner == null ? null : owner.getTownOrNull();
                Nation ownerNation = ownerTown == null ? null : ownerTown.getNationOrNull();
                if (ownerNation != null && (hostNation == null
                        || !ownerNation.getUUID().equals(hostNation.getUUID()))) {
                    foreignNations.add(ownerNation.getUUID());
                }
            }
            if (!foreignNations.isEmpty()) {
                embassyNationCounts.put(town.town().getName(), (double) foreignNations.size());
            }
        }
        return top(embassyNationCounts);
    }

    private List<Holder> freeCities(List<TownMetrics> towns) {
        var config = plugin.getHonorsConfig();
        int minimumResidents = Math.max(1, config == null ? 10
                : config.getInt("honors.free-city.minimum-residents", 10));
        return towns.stream()
                .filter(town -> town.town().getNationOrNull() == null)
                .filter(town -> town.residents() >= minimumResidents)
                .filter(town -> TownOwnershipHistory.isHonorFreeCity(town.data()))
                .map(town -> new Holder(town.town().getName(), town.residents()))
                .sorted(Comparator.comparing(Holder::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    private List<Holder> sovereignEmpires() {
        if (!plugin.orgEnabled) return List.of();
        Map<String, Double> subjects = new LinkedHashMap<>();
        for (WDEorg organization : plugin.getOrgManager().getAllOrganizations()) {
            if (!organization.isSovereignEmpire()) continue;
            long count = organization.getMemberNationNames().stream()
                    .filter(name -> plugin.getOrgManager().isSovereignSubjectNation(organization, name))
                    .count();
            subjects.put(organization.getOrganizationName(), (double) count);
        }
        return top(subjects);
    }

    private List<Holder> greatPowers(List<NationMetrics> nations) {
        return nations.stream()
                .map(entry -> new Holder(entry.nation().getName(),
                        greatPowerScore(entry.population(), entry.treasury(),
                                entry.nation().getNumTownblocks())))
                .sorted(Comparator.comparingDouble(Holder::value).reversed()
                        .thenComparing(Holder::name, String.CASE_INSENSITIVE_ORDER))
                .limit(10)
                .toList();
    }

    public static double greatPowerScore(int residents, double treasury, int plots) {
        return Math.max(0, residents) * 1000D
                + (Double.isFinite(treasury) ? treasury : 0D)
                + Math.max(0, plots) * 50D;
    }

    private double nationTreasury(Nation nation) {
        try {
            double amount = nation.getAccount().getHoldingBalance();
            return Double.isFinite(amount) ? Math.max(0D, amount) : 0D;
        } catch (RuntimeException exception) {
            plugin.getLogger().warning("Could not read national treasury for " + nation.getName()
                    + ": " + exception.getMessage());
            return 0D;
        }
    }

    private Set<UUID> resolveNationIds(Collection<String> nationNames) {
        Set<UUID> ids = new LinkedHashSet<>();
        if (nationNames == null) return ids;
        NationManager nations = plugin.getNationManager();
        for (String name : nationNames) {
            if (name == null || name.startsWith("town:")) continue;
            Nation nation = nations.getTownyNation(name);
            if (nation != null) ids.add(nation.getUUID());
        }
        return ids;
    }

    private void saveLedger() {
        try {
            plugin.getDataStorageManager().saveEntity(LEDGER_CATEGORY, LEDGER_KEY, ledger);
        } catch (RuntimeException exception) {
            plugin.getLogger().severe("Failed to save honor history: " + exception.getMessage());
        }
    }

    private static int nonNpcResidents(Collection<Resident> residents) {
        return (int) residents.stream().filter(resident -> resident != null && !resident.isNPC()).count();
    }

    private static <T> List<Holder> winners(List<T> values,
                                            java.util.function.Function<T, String> name,
                                            java.util.function.ToDoubleFunction<T> score) {
        return holders(values, name, score);
    }

    private static <T> List<Holder> holders(List<T> values,
                                            java.util.function.Function<T, String> name,
                                            java.util.function.ToDoubleFunction<T> score) {
        double highest = values.stream().mapToDouble(score).max().orElse(Double.NEGATIVE_INFINITY);
        if (!Double.isFinite(highest) || highest <= 0D) return List.of();
        return values.stream().filter(value -> Double.compare(score.applyAsDouble(value), highest) == 0)
                .map(value -> new Holder(name.apply(value), highest))
                .sorted(Comparator.comparing(Holder::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    private static <T> List<Holder> mapHolders(List<T> values,
                                               java.util.function.Function<T, String> name,
                                               java.util.function.ToDoubleFunction<T> score) {
        return values.stream()
                .map(value -> new Holder(name.apply(value), score.applyAsDouble(value)))
                .sorted(Comparator.comparing(Holder::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    private static List<Holder> top(Map<String, Double> values) {
        double highest = values.values().stream().mapToDouble(Double::doubleValue)
                .max().orElse(Double.NEGATIVE_INFINITY);
        if (!Double.isFinite(highest) || highest <= 0D) return List.of();
        return values.entrySet().stream()
                .filter(entry -> Double.compare(entry.getValue(), highest) == 0)
                .map(entry -> new Holder(entry.getKey(), entry.getValue()))
                .sorted(Comparator.comparing(Holder::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    private static <K> List<Holder> mapWinners(Map<K, Long> values,
                                                java.util.function.Function<K, String> name) {
        long highest = values.values().stream().mapToLong(Long::longValue).max().orElse(0L);
        if (highest <= 0L) return List.of();
        return values.entrySet().stream().filter(entry -> entry.getValue() == highest)
                .map(entry -> new Holder(name.apply(entry.getKey()), highest))
                .sorted(Comparator.comparing(Holder::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }
}
