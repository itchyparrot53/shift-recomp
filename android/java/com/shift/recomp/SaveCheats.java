package com.shift.recomp;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Changes the player's own save for the cheats proved on the PC: unlimited money, every car tier unlocked, every car
 * in My Cars, the driver level, every upgrade on every car and all badges.
 * Files only and no Android, so that scripts/test-cheats.ps1 can test it on the PC (android/tests/CheatsTest.java).
 *
 * The save is EA's MC02 container: "MC02", the file size, the user header size, the body size and three checksums.
 * The checksums are EA's non-reflected CRC32 started with the complemented first big-endian dword (from
 * Experiment5X's mc02_fixer.c and the Burnout Wiki's MC02 notes). With a right checksum the game accepts an edited
 * save; with a wrong one it says the profile is damaged.
 *
 * The profile XML is the first part of the body, at 0xAC. Its size is stored at xml-4 (the XML itself), xml-16
 * (XML + 12) and at xml-36/xml-48 (both up to the next 16-byte boundary). The save the game writes is compact:
 * zeros follow the XML, so the XML can grow into that zero tail while the file keeps its 2,140,216-byte size.
 * Saves with other game data after the XML are refused, never guessed at.
 */
final class SaveCheats {
    /** Its message is for the player. */
    static final class Problem extends IOException {
        Problem(String message) {
            super(message);
        }
    }

    /** What the Career Prize Money is filled up to; the car lot shows it as $100,000,000. */
    static final long MONEY = 99999999L;

    /** The car names of the game's vehicle packs (folder names, not game code), from scripts/cars.json. */
    private static final String[] CARS = {
            "aston_martin_db9", "aston_martin_dbr9", "aston_martin_v8_vantage_n400", "audi_r8", "audi_r8_lms",
            "audi_rs4", "audi_s3", "audi_s4", "audi_tt", "bmw_135", "bmw_m3_e36", "bmw_m3_e46", "bmw_m3_e92",
            "bmw_m3_gt2", "bmw_z4_m", "bugatti_veyron", "camaro", "ccx", "chevrolet_c6z06", "chevrolet_cobalt",
            "dodge_challenger_srt8", "dodge_vipersrt10", "dodge_vipersrt10_cokezero", "ford_escort_rs",
            "ford_focusst", "ford_gt", "ford_mustang_2010", "ford_mustang_falken", "honda_civic_si", "honda_s2000",
            "infiniti_g35", "lamborghini_gallardo_lp560-4", "lamborghini_murcielago_lp640", "lamborghini_reventon",
            "lexus_lfa", "lotus_elise", "lotus_exige", "maserati_mc12", "mazda_mx5", "mazda_rx8", "mclaren_f1",
            "mercedes_sl65", "mercedes_slr722", "mitsubishi_evoix", "mitsubishi_evox", "nissan_240sx", "nissan_350z",
            "nissan_370z", "nissan_gtr", "nissan_gtr_specv", "nissan_s14a", "nissan_s15", "nissan_skyline2000gtr",
            "nissan_skyline_r34", "pagani_zonda", "pagani_zonda_r", "porsche_997gt2", "porsche_997gt3rs",
            "porsche_997gt3rsr", "porsche_carrera_gt", "porsche_cayman_s", "porsche_cayman_s_presalebonus",
            "renault_megane", "rx7", "scion_tc", "seat_leon_cupra", "shelby_terlingua", "subaru_impreza_sti",
            "toyota_corolla", "vw_golf_gti", "vw_scirocco"
    };

    /** The driver levels to choose from. */
    static final int[] LEVELS = {10, 20, 30, 40, 50};
    /** The points at which each driver level begins, from the first to the 50th. After the 20th each takes 12,000 more. */
    private static final int[] FIRST_LEVELS = {0, 2000, 4000, 6000, 8000, 10000, 12000, 15000, 18000, 22000, 27000, 34000, 43000, 53000, 65000, 77000, 89000,
            102000, 115000, 130000};
    private static final int MOST_LEVELS = 50;
    private static final int LAST_LEVEL_POINTS = 500000;

    /** Cars that the game gives as a reward and does not let anyone change: "Reward cars cannot be customized". Seen in the garage, one by one. */
    private static final Set<String> REWARD_CARS = Set.of("aston_martin_dbr9", "audi_r8_lms", "bmw_m3_gt2", "bugatti_veyron", "ccx",
            "dodge_vipersrt10_cokezero", "ford_mustang_falken", "lamborghini_reventon", "lexus_lfa", "maserati_mc12", "mclaren_f1", "mercedes_slr722",
            "pagani_zonda", "pagani_zonda_r", "porsche_997gt3rsr", "porsche_carrera_gt", "porsche_cayman_s_presalebonus", "shelby_terlingua",
            "subaru_impreza_sti");

    /** Those of them that My Cars never shows, not even to someone who owns them. */
    private static final Set<String> HIDDEN_CARS = Set.of("aston_martin_dbr9", "audi_r8_lms", "bmw_m3_gt2", "dodge_vipersrt10_cokezero", "ford_mustang_falken",
            "maserati_mc12", "porsche_997gt3rsr", "porsche_cayman_s_presalebonus", "shelby_terlingua", "subaru_impreza_sti");

    /** What a car has at most of each upgrade. The bits are the race parts: a car has six of them, and does not look at the others. */
    private static final String[] UPGRADES = {"Engine", "DriveTrain", "Turbo", "Suspension", "Brake", "Tyre", "Nitro", "Body", "Cockpit", "WeightReduction",
            "SpecialUpgradeBits"};
    private static final int[] MOST_UPGRADES = {3, 3, 3, 3, 3, 3, 2, 3, 3, 3, 0x7FF};

    /** The badges, by the game's four groups of them: each kind and how many there are, numbered from 1. */
    private static final String[] BADGES = {
            "Track EurCleanRace 16 JapCleanRace 7 USCleanRace 14 EurCorner 15 JapCorner 6 USCorner 11",
            "Exec Difficulty 18 CleanOvertake 10 DirtyOvertake 10 Drafting 10 PerfectLaunch 10 TakeDown 10",
            "Career IronMan 10 Endurance 15 Org 23 Series 19 MultiLayout 6 Rival 10 USManuLoyalty 14 JapManuLoyalty 14 EurManuLoyalty 14",
            "Online EurTrackMaster 16 JapTrackMaster 7 USTrackMaster 14 DriftMaster 12 RaceWin 15 DuelChamp 15"};

    private static final int FIRST_XML = 0xAC;
    private static final Pattern MONEY_PROP = Pattern.compile("name=\"Career Prize Money\" data=\"([^\"]*)\"");
    private static final Pattern TIER_ENTRY = Pattern.compile(
            "<data class=\"UnlockableItems::ItemEntry\" id=\"0x[0-9A-Fa-f]+\"><prop name=\"Name\" data=\"Tier01\" /></data>");
    private static final Pattern ITEMS = Pattern.compile("<prop name=\"Items\" elements=\"(\\d+)\">");
    private static final Pattern MAX_TIER = Pattern.compile("name=\"MP_MaxCarTier\" data=\"(\\d+)\"");
    /** Precision, aggression, wins and losses of the player, who comes before the others in the save. */
    private static final Pattern POINTS = Pattern.compile("<prop name=\"Points\"><funcpropdata><data value=\"(\\d+)\" /><data value=\"(\\d+)\" />");
    private static final Pattern BADGE_LIST = Pattern.compile("<prop name=\"Badges\"><funcpropdata( />|>(.*?)</funcpropdata>)</prop>", Pattern.DOTALL);
    private static final Pattern UPGRADE_PROFILE = Pattern.compile("<data class=\"VehicleUpgradeProfile\" id=\"0x[0-9A-Fa-f]+\">.*?</data>", Pattern.DOTALL);
    private static final Pattern FILE_NAME = Pattern.compile("name=\"VehicleFileName\" data=\"([^\"]*)\"");
    private static final Pattern ANY_ID = Pattern.compile("id=\"0x([0-9A-Fa-f]+)\"");
    private static final int[] CRC = new int[256];

    static {
        for (int n = 0; n < 256; n++) {
            int c = n << 24;
            for (int bit = 0; bit < 8; bit++) {
                c = (c & 0x80000000) != 0 ? (c << 1) ^ 0x04C11DB7 : c << 1;
            }
            CRC[n] = c;
        }
    }

    private SaveCheats() {
    }

    private static int at(byte[] d, int off) {
        return ((d[off] & 0xFF) << 24) | ((d[off + 1] & 0xFF) << 16) | ((d[off + 2] & 0xFF) << 8) | (d[off + 3] & 0xFF);
    }

    private static void put(byte[] d, int off, long value) {
        d[off] = (byte) (value >>> 24);
        d[off + 1] = (byte) (value >>> 16);
        d[off + 2] = (byte) (value >>> 8);
        d[off + 3] = (byte) value;
    }

    /** EA's MC02 checksum of d[off..off+len). */
    static int checksum(byte[] d, int off, int len) {
        if (len < 4) {
            return 0;
        }
        int seed = ~at(d, off);
        for (int i = off + 4; i < off + len; i++) {
            seed = CRC[seed >>> 24] ^ (seed << 8) ^ (d[i] & 0xFF);
        }
        return ~seed;
    }

    private static boolean container(byte[] d) {
        return d != null && d.length >= FIRST_XML + 4 && d[0] == 'M' && d[1] == 'C' && d[2] == '0' && d[3] == '2'
                && (at(d, 4) & 0xFFFFFFFFL) == d.length
                && 0x1CL + (at(d, 8) & 0xFFFFFFFFL) + (at(d, 12) & 0xFFFFFFFFL) == d.length;
    }

    /** Whether this is an MC02 save whose three checksums are right. */
    static boolean good(byte[] d) {
        if (!container(d)) {
            return false;
        }
        int headerLen = at(d, 8);
        int bodyLen = at(d, 12);
        int c0 = checksum(d, 0x1C, headerLen);
        int c1 = checksum(d, 0x1C + headerLen, bodyLen);
        if (at(d, 0x10) != c0 || at(d, 0x14) != c1) {
            return false;
        }
        byte[] head = new byte[0x18];
        System.arraycopy(d, 0, head, 0, 0x18);
        put(head, 0x10, c0);
        put(head, 0x14, c1);
        return at(d, 0x18) == checksum(head, 0, 0x18);
    }

    private static void rehash(byte[] d) {
        int headerLen = at(d, 8);
        int bodyLen = at(d, 12);
        int c0 = checksum(d, 0x1C, headerLen);
        int c1 = checksum(d, 0x1C + headerLen, bodyLen);
        put(d, 0x10, c0);
        put(d, 0x14, c1);
        put(d, 0x18, checksum(d, 0, 0x18));
    }

    /** The profile of a save, or no text when it cannot be read. */
    private static String text(byte[] save) {
        int length = at(save, FIRST_XML - 4);
        return length <= 0 || FIRST_XML + length > save.length ? "" : new String(save, FIRST_XML, length, StandardCharsets.ISO_8859_1);
    }

    /** The driver level, or -1 when it cannot be read. */
    static int level(byte[] save) {
        try {
            Matcher m = POINTS.matcher(text(save));
            return m.find() ? levelOf(Long.parseLong(m.group(1)) + Long.parseLong(m.group(2))) : -1;
        } catch (RuntimeException e) {
            return -1;
        }
    }

    private static int levelOf(long points) {
        int level = 1;
        while (level < MOST_LEVELS && points >= pointsFor(level + 1)) {
            level++;
        }
        return level;
    }

    /** The points at which a level begins. */
    static int pointsFor(int level) {
        if (level >= MOST_LEVELS) {
            return LAST_LEVEL_POINTS;
        }
        return level <= FIRST_LEVELS.length ? FIRST_LEVELS[level - 1] : FIRST_LEVELS[FIRST_LEVELS.length - 1] + 12000 * (level - FIRST_LEVELS.length);
    }

    /** Whether all badges are in the save. */
    static boolean hasBadges(byte[] save) {
        try {
            Matcher m = BADGE_LIST.matcher(text(save));
            return m.find() && badges(m.group(2)).containsAll(allBadges());
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** How many cars My Cars shows to someone who owns them all. */
    static int mostShown() {
        return carCount() - HIDDEN_CARS.size();
    }

    /** How many of the cars in a save My Cars shows, or -1. */
    static int shownCars(byte[] save) {
        int cars = cars(save);
        if (cars > 0) {
            Matcher m = Pattern.compile("name=\"VehicleName\" data=\"([^\"]*)\"").matcher(new String(save, FIRST_XML, at(save, FIRST_XML - 4), StandardCharsets.ISO_8859_1));
            while (m.find()) {
                cars -= HIDDEN_CARS.contains(m.group(1)) ? 1 : 0;
            }
        }
        return cars;
    }

    /** How many cars are rewards, which take no upgrades. */
    static int rewardCars() {
        return REWARD_CARS.size();
    }

    /** How many badges there are. */
    static int badgeCount() {
        return allBadges().size();
    }

    private static Set<String> badges(String list) {
        Set<String> names = new java.util.LinkedHashSet<>();
        Matcher m = Pattern.compile("<data value=\"([^\"]*)\" />").matcher(list == null ? "" : list);
        while (m.find()) {
            names.add(m.group(1));
        }
        return names;
    }

    private static List<String> allBadges() {
        List<String> names = new ArrayList<>();
        for (String group : BADGES) {
            String[] words = group.split(" ");
            for (int i = 1; i < words.length; i += 2) {
                for (int number = 1; number <= Integer.parseInt(words[i + 1]); number++) {
                    names.add(words[0] + "_" + words[i] + "_" + number);
                }
            }
        }
        return names;
    }

    /** The Career Prize Money in a save, or -1 when it cannot be read. */
    static long money(byte[] save) {
        try {
            int x = FIRST_XML;
            int len = at(save, x - 4);
            if (len <= 0 || x + len > save.length) {
                return -1;
            }
            String xml = new String(save, x, len, StandardCharsets.ISO_8859_1);
            Matcher m = MONEY_PROP.matcher(xml);
            return m.find() ? Long.parseLong(m.group(1)) : -1;
        } catch (RuntimeException e) {
            return -1;
        }
    }

    /** Bytes of the Profile XML part (for tests). */
    static int profileLength(byte[] save) {
        return at(save, FIRST_XML - 4);
    }

    /** How many cars My Cars lists in the save, or -1 when it cannot be read. */
    static int cars(byte[] save) {
        try {
            int x = FIRST_XML;
            int len = at(save, x - 4);
            if (len <= 0 || x + len > save.length) {
                return -1;
            }
            String xml = new String(save, x, len, StandardCharsets.ISO_8859_1);
            Matcher m = Pattern.compile("<prop name=\"VehicleLiveryList\" elements=\"(\\d+)\"><funcpropdata>").matcher(xml);
            return m.find() ? Integer.parseInt(m.group(1)) : -1;
        } catch (RuntimeException e) {
            return -1;
        }
    }

    /** How many car names the game's vehicle packs hold (for the confirmation text). */
    static int carCount() {
        return CARS.length;
    }

    /** The number of career car tiers the save's Tiers list has unlocked, or -1 when it cannot be read. */
    static int tiers(byte[] save) {
        try {
            int x = FIRST_XML;
            int len = at(save, x - 4);
            if (len <= 0 || x + len > save.length) {
                return -1;
            }
            String xml = new String(save, x, len, StandardCharsets.ISO_8859_1);
            int mark = xml.indexOf("<prop name=\"Name\" data=\"Tiers\" />");
            if (mark < 0) {
                return -1;
            }
            Matcher m = ITEMS.matcher(xml);
            m.region(mark, xml.length());
            return m.find() ? Integer.parseInt(m.group(1)) : -1;
        } catch (RuntimeException e) {
            return -1;
        }
    }

    /** Fills the points up to the start of a level, half in precision and half in aggression. Never takes any away. */
    private static String changeLevel(String xml, int level) throws Problem {
        Matcher m = POINTS.matcher(xml);
        if (!m.find()) {
            throw new Problem("This version of the app doesn't recognise the driver level in this save.");
        }
        long precision = Long.parseLong(m.group(1));
        long aggression = Long.parseLong(m.group(2));
        long missing = pointsFor(level) - precision - aggression;
        if (missing <= 0) {
            return xml;
        }
        return xml.substring(0, m.start(1)) + (precision + missing - missing / 2) + xml.substring(m.end(1), m.start(2)) + (aggression + missing / 2)
                + xml.substring(m.end(2));
    }

    private static String addBadges(String xml) throws Problem {
        Matcher m = BADGE_LIST.matcher(xml);
        if (!m.find()) {
            throw new Problem("This version of the app doesn't recognise the badges in this save.");
        }
        Set<String> names = badges(m.group(2));
        names.addAll(allBadges());
        StringBuilder list = new StringBuilder("<prop name=\"Badges\"><funcpropdata>");
        for (String name : names) {
            list.append("<data value=\"").append(name).append("\" />");
        }
        return xml.substring(0, m.start()) + list + "</funcpropdata></prop>" + xml.substring(m.end());
    }

    /** Every upgrade on every car in the save, but not on the reward cars, which the game does not let anyone change. */
    private static String addUpgrades(String xml) {
        Matcher m = UPGRADE_PROFILE.matcher(xml);
        StringBuilder out = new StringBuilder();
        int from = 0;
        while (m.find()) {
            Matcher name = FILE_NAME.matcher(m.group());
            boolean isCar = name.find() && !name.group(1).isEmpty() && !REWARD_CARS.contains(name.group(1));
            out.append(xml, from, m.start()).append(isCar ? withUpgrades(m.group(), MOST_UPGRADES) : m.group());
            from = m.end();
        }
        return out.append(xml, from, xml.length()).toString();
    }

    /** An upgrade profile with these numbers, in the order of {@link #UPGRADES}. The bits it has stay. */
    private static String withUpgrades(String profile, int[] numbers) {
        for (int i = 0; i < UPGRADES.length; i++) {
            Matcher m = Pattern.compile("name=\"" + UPGRADES[i] + "\" data=\"(\\d+)\"").matcher(profile);
            if (m.find()) {
                long now = numbers[i] == 0 ? 0 : Long.parseLong(m.group(1));
                profile = profile.substring(0, m.start(1)) + (i == UPGRADES.length - 1 ? now | numbers[i] : Math.max(now, numbers[i])) + profile.substring(m.end(1));
            }
        }
        return profile;
    }

    /** The money edit: one property value, no other change. */
    private static String changeMoney(String xml) throws Problem {
        Matcher m = MONEY_PROP.matcher(xml);
        int count = 0;
        int start = -1;
        int stop = -1;
        while (m.find()) {
            count++;
            start = m.start(1);
            stop = m.end(1);
        }
        if (count != 1) {
            throw new Problem("This version of the app doesn't recognise the money in this save.");
        }
        return xml.substring(0, start) + MONEY + xml.substring(stop);
    }

    private static String newId(Set<Integer> used, int[] next) {
        while (used.contains(next[0])) {
            next[0] += 0x40;
        }
        int value = next[0];
        used.add(value);
        next[0] += 0x40;
        return String.format(Locale.ROOT, "0x%08X", value);
    }

    private static final class Edit {
        final int start;
        final int end;
        final String text;

        Edit(int start, int end, String text) {
            this.start = start;
            this.end = end;
            this.text = text;
        }
    }

    /** Tiers 1 to 5 as unlocked career items; the highest car tier follows them. */
    private static String unlockTiers(String xml) throws Problem {
        Matcher tier = TIER_ENTRY.matcher(xml);
        if (!tier.find()) {
            throw new Problem("This version of the app doesn't recognise the car tiers in this save.");
        }
        int tierEnd = tier.end();
        int mark = xml.indexOf("<prop name=\"Name\" data=\"Tiers\" />");
        if (mark < 0) {
            throw new Problem("This version of the app doesn't recognise the car tiers in this save.");
        }
        Matcher items = ITEMS.matcher(xml);
        items.region(mark, xml.length());
        if (!items.find()) {
            throw new Problem("This version of the app doesn't recognise the car tiers in this save.");
        }
        int have = Integer.parseInt(items.group(1));
        Set<Integer> used = new HashSet<>();
        Matcher ids = ANY_ID.matcher(xml);
        while (ids.find()) {
            used.add((int) Long.parseLong(ids.group(1), 16));
        }
        int[] next = {0xBF600000}; // the save's own ids lie in 0xBFxxxxxx
        StringBuilder extra = new StringBuilder();
        for (int i = have + 1; i <= 5; i++) {
            extra.append("<data class=\"UnlockableItems::ItemEntry\" id=\"").append(newId(used, next))
                    .append("\"><prop name=\"Name\" data=\"")
                    .append(String.format(Locale.ROOT, "Tier%02d", i)).append("\" /></data>");
        }
        List<Edit> edits = new ArrayList<>();
        edits.add(new Edit(items.start(1), items.end(1), "5"));
        edits.add(new Edit(tierEnd, tierEnd, extra.toString()));
        Matcher mp = MAX_TIER.matcher(xml);
        if (mp.find() && Integer.parseInt(mp.group(1)) < 5) {
            edits.add(new Edit(mp.start(1), mp.end(1), "5"));
        }
        edits.sort(Comparator.comparingInt((Edit e) -> e.start).reversed());
        StringBuilder out = new StringBuilder(xml);
        for (Edit e : edits) {
            out.replace(e.start, e.end, e.text);
        }
        return out.toString();
    }

    /**
     * Returns the save with 99,999,999 in Career Prize Money, Tiers 1 to 5 unlocked and the highest car tier at 5,
     * with every size and checksum repaired. The save given is not changed.
     */
    static byte[] apply(byte[] save) throws Problem {
        return applyChosen(save, true, true, false);
    }

    /**
     * Returns the save with every car in {@link #CARS} owned (and its upgrade profile), 99 car slots, Tiers 1 to 5
     * unlocked and the highest car tier at 5. Money is not changed. The save given is not changed.
     */
    static byte[] applyCars(byte[] save) throws Problem {
        return applyChosen(save, false, true, true);
    }

    /**
     * What to put into a save: money, tiers and cars as before, a driver level or 0, every upgrade, all badges.
     */
    static final class Wish {
        boolean money;
        boolean tiers;
        boolean cars;
        int level;
        boolean upgrades;
        boolean badges;
    }

    /**
     * Returns the save with the chosen cheats applied in one write: Career Prize Money at 99,999,999 for {@code money},
     * Tiers 1 to 5 (and the highest car tier at 5) for {@code tiers}, and every car in {@link #CARS} with 99 car slots
     * for {@code cars} (cars also unlocks the tiers). Every size and checksum is repaired. The save given is not changed.
     */
    static byte[] applyChosen(byte[] save, boolean money, boolean tiers, boolean cars) throws Problem {
        Wish wish = new Wish();
        wish.money = money;
        wish.tiers = tiers;
        wish.cars = cars;
        return applyChosen(save, wish);
    }

    static byte[] applyChosen(byte[] save, Wish wish) throws Problem {
        if (!wish.money && !wish.tiers && !wish.cars && wish.level == 0 && !wish.upgrades && !wish.badges) {
            return save.clone();
        }
        save = compacted(save);
        String xml = profile(save);
        if (wish.cars) {
            xml = addAllCars(xml);
        }
        if (wish.money && money(save) < MONEY) {
            xml = changeMoney(xml);
        }
        if (wish.tiers || wish.cars) {
            xml = unlockTiers(xml);
        }
        if (wish.level > 0) {
            xml = changeLevel(xml, wish.level);
        }
        if (wish.upgrades) {
            xml = addUpgrades(xml);
        }
        if (wish.badges) {
            xml = addBadges(xml);
        }
        return build(save, xml);
    }

    /**
     * Returns the save with the extra game data that a played save can hold after the profile cleared, in the compact
     * form the game itself also writes (zeros after the profile XML). The data is the game's serialized shader and
     * material block; the game loaded a compacted copy of a played save on the PC (main menu, Car Lot money and tiers
     * right) and rebuilds it when it needs it. The file size and all checksums are kept. An already compact save comes
     * back unchanged.
     */
    private static byte[] compacted(byte[] save) throws Problem {
        if (!good(save)) {
            throw new Problem("This save is damaged, or this version of the app doesn't recognise it.");
        }
        int x = FIRST_XML;
        int xmlLen = at(save, x - 4);
        int end = x + xmlLen;
        if (xmlLen < 8 || end > save.length || save[x] != '<' || save[x + 1] != '?') {
            throw new Problem("This version of the app doesn't recognise this save.");
        }
        if (at(save, x - 16) != xmlLen + 12) {
            throw new Problem("This version of the app doesn't recognise this save.");
        }
        boolean hasTail = false;
        for (int i = end; i < save.length; i++) {
            if (save[i] != 0) {
                hasTail = true;
                break;
            }
        }
        if (!hasTail) {
            return save;
        }
        int blockEnd = (end + 15) & ~15;
        byte[] out = save.clone();
        put(out, x - 4, xmlLen);
        put(out, x - 16, xmlLen + 12);
        put(out, x - 36, blockEnd - (x - 36));
        put(out, x - 48, blockEnd - (x - 48));
        put(out, 0x20, blockEnd - (x - 48));
        for (int i = 0x4C; i < 0x78; i++) {
            out[i] = 0;
        }
        // In some played saves the extra data starts inside the 16-byte alignment after the XML, so clear from
        // the very end of the XML (the padding included), not only from the next block boundary.
        for (int i = end; i < out.length; i++) {
            out[i] = 0;
        }
        rehash(out);
        if (!good(out)) {
            throw new Problem("The changed save didn't pass its check, so your own save was left alone.");
        }
        return out;
    }

    /**
     * Returns the save with the chosen switches put in, skipping what is already part of the save: {@code money} sets
     * Career Prize Money to 99,999,999 if there is less, {@code tiers} unlocks Tiers 1 to 5, {@code cars} owns every car (and unlocks
     * the tiers). Returns null when nothing needs changing. The save given is not changed.
     */
    static byte[] applyPending(byte[] save, boolean money, boolean tiers, boolean cars) throws Problem {
        Wish wish = new Wish();
        wish.money = money;
        wish.tiers = tiers;
        wish.cars = cars;
        return applyPending(save, wish);
    }

    /** The same for all cheats. Money and points are only ever filled up. */
    static byte[] applyPending(byte[] save, Wish wish) throws Problem {
        Wish left = new Wish();
        left.money = wish.money && money(save) < MONEY;
        left.cars = wish.cars && cars(save) < CARS.length;
        left.tiers = (wish.tiers || wish.cars) && tiers(save) < 5 || left.cars;
        left.level = wish.level > level(save) ? wish.level : 0;
        left.badges = wish.badges && !hasBadges(save);
        // Cars that are added now or were bought since the last start need them too.
        left.upgrades = wish.upgrades && (left.cars || !addUpgrades(text(save)).equals(text(save)));
        if (!left.money && !left.tiers && !left.cars && left.level == 0 && !left.upgrades && !left.badges) {
            return null;
        }
        return applyChosen(save, left);
    }

    /** Checks the save and returns its Profile XML text, or explains why the cheat cannot change it. */
    private static String profile(byte[] save) throws Problem {
        if (!good(save)) {
            throw new Problem("This save is damaged, or this version of the app doesn't recognise it.");
        }
        int x = FIRST_XML;
        int xmlLen = at(save, x - 4);
        int end = x + xmlLen;
        if (xmlLen < 8 || end > save.length || save[x] != '<' || save[x + 1] != '?') {
            throw new Problem("This version of the app doesn't recognise this save.");
        }
        if (at(save, x - 16) != xmlLen + 12) {
            throw new Problem("This version of the app doesn't recognise this save.");
        }
        long blockEnd = (x - 48) + (at(save, x - 48) & 0xFFFFFFFFL);
        if ((blockEnd & 15) != 0 || at(save, x - 36) != blockEnd - (x - 36)) {
            throw new Problem("This version of the app doesn't recognise this save.");
        }
        for (int i = end; i < save.length; i++) {
            if (save[i] != 0) {
                throw new Problem("This save can't be changed safely as it is. Buy or sell a car so that the game saves again, exit the game, then "
                        + "try again.");
            }
        }
        return new String(save, x, xmlLen, StandardCharsets.ISO_8859_1);
    }

    /** Puts edited XML into the save, fixes all sizes and checksums, keeps the file size, and checks the result. */
    static byte[] build(byte[] save, String xml) throws Problem {
        int x = FIRST_XML;
        byte[] bytes = xml.getBytes(StandardCharsets.ISO_8859_1);
        long newEnd = (long) x + bytes.length;
        long newBlockEnd = (newEnd + 15) & ~15L;
        if (newBlockEnd > save.length) {
            throw new Problem("This save is too full to add the cheats.");
        }
        byte[] out = new byte[save.length];
        System.arraycopy(save, 0, out, 0, x);
        System.arraycopy(bytes, 0, out, x, bytes.length);
        put(out, x - 4, bytes.length);
        put(out, x - 16, bytes.length + 12L);
        put(out, x - 36, newBlockEnd - (x - 36));
        put(out, x - 48, newBlockEnd - (x - 48));
        rehash(out);
        if (!good(out)) {
            throw new Problem("The changed save didn't pass its check, so your own save was left alone.");
        }
        return out;
    }

    /**
     * Every car in CARS that is not owned yet gets a VehicleLiveryList entry and a VehicleUpgradeProfile entry, and
     * the car slot count goes to 99. (The game refused a purchase with 5 entries and 0 slots; with 9 slots a third
     * car could be bought, and its entries resolved only once slots existed. A blank livery name proved fine.)
     * The Tiers list is left to unlockTiers.
     */
    private static String addAllCars(String xml) throws Problem {
        Matcher list = Pattern.compile("<prop name=\"VehicleLiveryList\" elements=\"(\\d+)\"><funcpropdata>").matcher(xml);
        if (!list.find()) {
            throw new Problem("This version of the app doesn't recognise the cars in this save.");
        }
        int listClose = xml.indexOf("</funcpropdata></prop>", list.end());
        if (listClose < 0) {
            throw new Problem("This version of the app doesn't recognise the cars in this save.");
        }
        String owned = xml.substring(list.end(), listClose);
        Set<String> have = new HashSet<>();
        Matcher names = Pattern.compile("VehicleName\" data=\"([^\"]*)\"").matcher(owned);
        while (names.find()) {
            have.add(names.group(1));
        }
        Matcher ups = Pattern.compile("<prop name=\"VehicleUpgrades\" elements=\"(\\d+)\"><funcpropdata>").matcher(xml);
        int upStart = -1;
        int upCount = 0;
        int upCountStart = -1;
        int upCountEnd = -1;
        while (ups.find()) {
            if (Integer.parseInt(ups.group(1)) > 0) {
                upStart = ups.end();
                upCount = Integer.parseInt(ups.group(1));
                upCountStart = ups.start(1);
                upCountEnd = ups.end(1);
                break;
            }
        }
        if (upStart < 0) {
            throw new Problem("This version of the app doesn't recognise the car upgrades in this save.");
        }
        int upClose = xml.indexOf("</funcpropdata></prop>", upStart);
        if (upClose < 0) {
            throw new Problem("This version of the app doesn't recognise the car upgrades in this save.");
        }
        Matcher t = Pattern.compile("<data class=\"VehicleUpgradeProfile\" id=\"0x[0-9A-Fa-f]+\">.*?</data>").matcher(xml);
        t.region(upStart, upClose);
        if (!t.find()) {
            throw new Problem("This version of the app doesn't recognise the car upgrades in this save.");
        }
        // The first car's profile, without what that car has.
        String template = withUpgrades(t.group(0), new int[UPGRADES.length]).replaceFirst("name=\"Price\" data=\"\\d+\"", "name=\"Price\" data=\"0\"");
        Set<String> haveUp = new HashSet<>();
        Matcher un = Pattern.compile("VehicleFileName\" data=\"([^\"]*)\"").matcher(xml.substring(upStart, upClose));
        while (un.find()) {
            haveUp.add(un.group(1));
        }
        Set<Integer> used = new HashSet<>();
        Matcher ids = ANY_ID.matcher(xml);
        while (ids.find()) {
            used.add((int) Long.parseLong(ids.group(1), 16));
        }
        int[] next = {0xBF600000};
        StringBuilder liveryEntries = new StringBuilder();
        StringBuilder upgradeEntries = new StringBuilder();
        int added = 0;
        for (String car : CARS) {
            if (have.contains(car)) {
                continue;
            }
            if (haveUp.contains(car)) {
                throw new Problem("This save already has an upgrade profile for " + car + " without owning it.");
            }
            liveryEntries.append("<data class=\"GamerProfile::VehicleAndLiveryId\" id=\"").append(newId(used, next))
                    .append("\"><prop name=\"Name\" data=\"VehicleAndLiveryId\" /><prop name=\"VehicleName\" data=\"")
                    .append(car).append("\" /><prop name=\"LiveryId\" data=\"0\" /></data>");
            String entry = template;
            entry = entry.replaceFirst("<data class=\"VehicleUpgradeProfile\" id=\"0x[0-9A-Fa-f]+\">",
                    Matcher.quoteReplacement("<data class=\"VehicleUpgradeProfile\" id=\"" + newId(used, next) + "\">"));
            entry = entry.replaceFirst("<prop name=\"VehicleFileName\" data=\"[^\"]*\" />",
                    Matcher.quoteReplacement("<prop name=\"VehicleFileName\" data=\"" + car + "\" />"));
            entry = entry.replaceFirst("<prop name=\"VehicleLiveryName\" data=\"[^\"]*\" />",
                    "<prop name=\"VehicleLiveryName\" data=\"\" />");
            upgradeEntries.append(entry);
            added++;
        }
        List<Edit> edits = new ArrayList<>();
        edits.add(new Edit(list.start(1), list.end(1), Integer.toString(have.size() + added)));
        edits.add(new Edit(listClose, listClose, liveryEntries.toString()));
        edits.add(new Edit(upCountStart, upCountEnd, Integer.toString(upCount + added)));
        edits.add(new Edit(upClose, upClose, upgradeEntries.toString()));
        Matcher slot = Pattern.compile("name=\"PULCCarSlotCount\" data=\"(\\d+)\"").matcher(xml);
        if (!slot.find()) {
            throw new Problem("This version of the app doesn't recognise the garage in this save.");
        }
        edits.add(new Edit(slot.start(1), slot.end(1), "99"));
        edits.sort(Comparator.comparingInt((Edit e) -> e.start).reversed());
        StringBuilder out = new StringBuilder(xml);
        for (Edit e : edits) {
            out.replace(e.start, e.end, e.text);
        }
        return out.toString();
    }

    /** Writes the bytes beside the save first and then puts them in its place, so a cut-off write cannot break it. */
    static void write(File save, byte[] bytes) throws IOException {
        File temp = new File(save.getParentFile(), save.getName() + ".cheat");
        try (java.io.FileOutputStream out = new java.io.FileOutputStream(temp)) {
            out.write(bytes);
            out.getFD().sync(); // on the phone's shared storage a write can sit in memory until the app is killed
        }
        try {
            Files.move(temp.toPath(), save.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            Files.deleteIfExists(temp.toPath());
            throw e;
        }
    }

    /** The newest save of the player's profile that starts with MC02, or null. */
    static File find(File user) {
        File newest = null;
        File[] profiles = user.listFiles();
        if (profiles == null) {
            return null;
        }
        for (File profile : profiles) {
            if (!profile.isDirectory() || profile.getName().equals("0000000000000000")
                    || !profile.getName().matches("[0-9A-F]{16}")) {
                continue;
            }
            File[] packs = new File(profile, "454108B4/00000001").listFiles();
            if (packs == null) {
                continue;
            }
            for (File pack : packs) {
                File[] files = pack.listFiles();
                if (files == null) {
                    continue;
                }
                for (File file : files) {
                    if (file.isFile() && startsWithMc02(file)
                            && (newest == null || file.lastModified() > newest.lastModified())) {
                        newest = file;
                    }
                }
            }
        }
        return newest;
    }

    private static boolean startsWithMc02(File file) {
        byte[] head = new byte[4];
        try (InputStream in = new FileInputStream(file)) {
            if (in.read(head) != 4) {
                return false;
            }
        } catch (IOException e) {
            return false;
        }
        return head[0] == 'M' && head[1] == 'C' && head[2] == '0' && head[3] == '2';
    }
}
