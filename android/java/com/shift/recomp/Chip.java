package com.shift.recomp;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** What is known about the graphics chips: which driver to try on which, and what the game's log says of the one that ran. */
final class Chip {
    static final String R2 = "stevenmxz-27-r2";
    static final String R3 = "stevenmxz-27-r3";
    static final String R4 = "stevenmxz-27-r4";

    /** "Adreno740v2", "Adreno (TM) 740", "Turnip Adreno (TM) 740". */
    private static final Pattern NAME = Pattern.compile("adreno\\D{0,8}(\\d{3})(?!\\d)", Pattern.CASE_INSENSITIVE);
    private static final Pattern DRIVER = Pattern.compile("Vulkan driver: \\S*?/drivers/([^/\\s]+)/");
    private static final Pattern DEVICE = Pattern.compile("Vulkan device '([^']+)': API (\\S+) .*?(driver version \\S+)");

    private Chip() {
    }

    /** The number of an Adreno chip in any of its names, or 0. */
    static int number(String name) {
        Matcher found = NAME.matcher(name == null ? "" : name);
        return found.find() ? Integer.parseInt(found.group(1)) : 0;
    }

    /**
     * The driver to try first, or "" when nothing is known. Only the 740 was measured with this game. For the 6xx, the 720 and the
     * 8xx it comes from other ports and from players (DRIVERS.md of the three ports has the sources).
     */
    static String best(int chip) {
        if (chip / 100 == 6 || chip == 720) {
            return R3;
        }
        return chip / 100 == 7 ? R2 : chip / 100 == 8 ? R4 : "";
    }

    /** Whether the best one is known to help with this game, on this chip or on its nearest relatives. */
    static boolean isSure(int chip) {
        return chip / 100 == 7 && chip != 720;
    }

    /** Whether to propose the best one before the game starts. On the 8xx some do better with the built-in one, so there the player decides. */
    static boolean isWorthAsking(int chip) {
        return isSure(chip) || best(chip).equals(R3);
    }

    /** Shift 2 had stripes with R3 on the 740, and another port was nearly black. */
    static boolean isWrong(int chip, String driver) {
        return chip == 740 && driver.equals(R3);
    }

    /** Where Turnip draws better straight to memory than in tiles, as far as other ports found. Not on the 7xx, which was measured with tiles. */
    static boolean needsMemory(int chip) {
        return chip / 100 == 6 || chip / 100 == 8;
    }

    /** Why, for the player. */
    static String why(int chip) {
        if (chip == 740) {
            return "With the built-in driver, races turned white on this kind of chip. The recommended driver fixes that.";
        }
        if (isSure(chip)) {
            return "With the built-in driver, races turned white on an AYN Thor, which has a chip much like this one. The recommended driver "
                    + "fixed that.";
        }
        if (best(chip).equals(R3)) {
            return "We haven't tried this game on your device's chip, the Adreno " + chip + ". The driver marked \"try this first\" "
                    + "worked best on chips like it in another game.";
        }
        if (best(chip).equals(R4)) {
            return "We haven't tried this game on your device's chip, the Adreno " + chip + ", and what works best differs from game to "
                    + "game. Start with the driver marked \"try this first\", and go back to the built-in one if that's better.";
        }
        return "A different one can be much faster, or worse, so try a race with each.";
    }

    /** What the log of a run says about the driver that really ran, for the support pack. */
    static String loaded(String log) {
        String driver = "built-in";
        String problem = "";
        String device = "";
        for (String line : log.split("\n")) {
            Matcher found = DRIVER.matcher(line);
            if (found.find()) {
                driver = found.group(1);
            }
            if (line.contains("did not load, taking the system's")) {
                problem = ", because the chosen one did not load";
            } else if (line.contains("finds no device here, taking the system's")) {
                driver = "built-in";
                problem = ", because the chosen one found no graphics chip that it knows";
            }
            found = DEVICE.matcher(line);
            if (found.find()) {
                device = ": " + found.group(1) + ", Vulkan " + found.group(2) + ", " + found.group(3);
            }
        }
        return device.isEmpty() ? "not in the log" : driver + problem + device;
    }
}
