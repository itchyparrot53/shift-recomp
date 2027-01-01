package com.shift.recomp;

import android.content.Context;
import android.util.Log;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/**
 * The cheat switches of the save being played. A switch is a standing instruction: the chosen cheats are put into the save in one
 * write just before the game starts (MainActivity.startGame), when the game is not running. Money and upgrades are looked after at
 * every start while their switch is on. Car tiers, every car, the driver level and the badges are part of the save once they are in
 * ("unlocked"). The career's events are open only while their switch is on, for which the game itself is asked (GameActivity).
 *
 * Each save has switches and an undo copy of its own, so that a cheat never gets into another career.
 */
final class Cheats {
    static final String MONEY = "cheat money";
    static final String TIERS = "cheat tiers";
    static final String CARS = "cheat cars";
    static final String UPGRADES = "cheat upgrades";
    static final String EVENTS = "cheat events";
    static final String BADGES = "cheat badges";
    /** Not a switch: the driver level to reach, or 0. */
    static final String LEVEL = "cheat level";
    private static final String[] SWITCHES = {MONEY, TIERS, CARS, UPGRADES, EVENTS, BADGES};

    /** The game's own start option for its developers (port/src/start_options.cpp). */
    private static final String OPEN_EVENTS = "Campaign_UnlockAllMissions";

    private final Context context;
    private final Prefs prefs;
    private final String id;

    Cheats(Context context) {
        this(context, playing(context));
    }

    private Cheats(Context context, String id) {
        this.context = context;
        this.id = id;
        prefs = new Prefs(context);
    }

    /** While the saves are not in order, the switches of none. */
    private static String playing(Context context) {
        try {
            return Prefs.saveList(context).playing().id;
        } catch (IOException e) {
            Log.w("shift", "cheats: no save is being played", e);
            return "none";
        }
    }

    /** What belongs to the first save has the names from before there were several. */
    private String of(String key) {
        return id.equals(SaveList.FIRST) ? key : key + " " + id;
    }

    /** The one copy kept for Undo: the save as it was before the last cheat was put in. */
    File undoFile() {
        return new File(context.getFilesDir(), id.equals(SaveList.FIRST) ? "cheat-undo.sav" : "cheat-undo-" + id + ".sav");
    }

    /** The file of the save being played, or null. */
    File save() {
        return SaveCheats.find(Prefs.userFolder(context));
    }

    /** What is in it, or null. */
    byte[] read() {
        File save = save();
        return save == null ? null : Prefs.readAll(save);
    }

    /** A copy of a save has the switches of the first one. */
    static void copy(Context context, String from, String to) {
        Cheats old = new Cheats(context, from);
        Cheats fresh = new Cheats(context, to);
        fresh.forget();
        for (String key : SWITCHES) {
            fresh.setOn(key, old.isOn(key));
        }
        fresh.setLevel(old.level());
    }

    /** For a save that is new or gone. */
    static void forget(Context context, String id) {
        new Cheats(context, id).forget();
    }

    private void forget() {
        for (String key : SWITCHES) {
            setOn(key, false);
        }
        setLevel(0);
        if (undoFile().exists() && !undoFile().delete()) {
            Log.w("shift", "cheats: an old undo copy is left");
        }
    }

    boolean isOn(String key) {
        return prefs.isOn(of(key));
    }

    void setOn(String key, boolean on) {
        prefs.setOn(of(key), on);
    }

    /** The driver level to reach, or 0. */
    int level() {
        return prefs.number(of(LEVEL), 0);
    }

    void setLevel(int level) {
        prefs.setNumber(of(LEVEL), level);
    }

    /** Whether something is already part of the save and can no longer be turned off. */
    static boolean isOwned(String key, byte[] save) {
        if (save == null) {
            return false;
        }
        switch (key) {
            case TIERS:
                return SaveCheats.tiers(save) >= 5;
            case CARS:
                return SaveCheats.cars(save) >= SaveCheats.carCount();
            case BADGES:
                return SaveCheats.hasBadges(save);
            case LEVEL:
                return SaveCheats.level(save) >= SaveCheats.LEVELS[SaveCheats.LEVELS.length - 1];
            default:
                return false;
        }
    }

    static String name(String key) {
        switch (key) {
            case MONEY:
                return "Unlimited money";
            case TIERS:
                return "All car tiers";
            case CARS:
                return "Every car";
            case UPGRADES:
                return "Every upgrade";
            case EVENTS:
                return "All career events";
            case BADGES:
                return "All badges";
            default:
                return "Driver level";
        }
    }

    /** What it does, for the app's page and the game's menu alike. */
    static String about(String key, byte[] save) {
        String stays = isOwned(key, save) ? " It's already in your save." : " Stays in your save.";
        switch (key) {
            case MONEY:
                return "Tops your cash up to $99,999,999 every time the game starts, and never takes any away. Switch it off and you keep whatever is left.";
            case TIERS:
                return "Unlocks Tiers 1 to 5." + stays;
            case CARS:
                return "All " + SaveCheats.mostShown() + " cars that My Cars can hold, with 99 garage spaces and Tiers 1 to 5 unlocked." + stays;
            case UPGRADES:
                return "Fits every upgrade to every car you own, and to cars you buy later the next time the game starts. Body kits change the look of many cars. "
                        + "Reward cars can't be upgraded. Upgrades stay in your save.";
            case EVENTS:
                return "Opens every tier of the career without the stars for it, up to the World Tour, for as long as it's switched on. Some events still open "
                        + "one after another. It unlocks Tiers 1 to 5 as well, and those stay in your save.";
            case BADGES:
                return "All " + SaveCheats.badgeCount() + " badges, including the online ones. They're only for show." + stays;
            default:
                int level = save == null ? -1 : SaveCheats.level(save);
                return "Raises your driver level, and never lowers it. Paint types, rims and vinyls unlock with it, and level 50 has them all."
                        + (level < 0 ? "" : " You're at level " + level + ".") + " Stays in your save.";
        }
    }

    /** The driver levels to choose from, with Off before them. */
    static String[] levels() {
        String[] names = new String[SaveCheats.LEVELS.length + 1];
        names[0] = "Off";
        for (int i = 1; i < names.length; i++) {
            names[i] = String.valueOf(SaveCheats.LEVELS[i - 1]);
        }
        return names;
    }

    int levelAt() {
        for (int i = 0; i < SaveCheats.LEVELS.length; i++) {
            if (SaveCheats.LEVELS[i] == level()) {
                return i + 1;
            }
        }
        return 0;
    }

    void chooseLevel(int at) {
        setLevel(at == 0 ? 0 : SaveCheats.LEVELS[at - 1]);
    }

    /** The lines of the game's menu. The save is read once, when the page opens. */
    List<GameMenu.Row> rows() {
        byte[] save = read();
        List<GameMenu.Row> rows = new ArrayList<>();
        for (String key : new String[] {MONEY, TIERS, CARS, UPGRADES, LEVEL, EVENTS, BADGES}) {
            boolean owned = isOwned(key, save);
            String about = about(key, save) + (owned ? "" : " From the next start of the game.");
            if (owned) {
                rows.add(GameMenu.Row.values(name(key), about, new String[] {"Unlocked"}, () -> 0, at -> { }));
            } else if (key.equals(LEVEL)) {
                rows.add(GameMenu.Row.values(name(key), about, levels(), this::levelAt, this::chooseLevel));
            } else {
                rows.add(GameMenu.Row.values(name(key), about, new String[] {"Off", "On"}, () -> isOn(key) ? 1 : 0, at -> setOn(key, at == 1)));
            }
        }
        return rows;
    }

    /** The start options for the game, or an empty text. */
    String startOptions() {
        return isOn(EVENTS) ? OPEN_EVENTS : "";
    }

    /**
     * Puts the cheats whose switches are on into the save, in one write, keeping the save as it was in the Undo copy.
     * Returns what stood in the way, for the player, or null. Not on the screen's own thread.
     */
    String prepare() {
        SaveCheats.Wish wish = new SaveCheats.Wish();
        wish.money = isOn(MONEY);
        // Without the tiers the career stays at the first one, whatever the start option says (seen on the PC).
        wish.tiers = isOn(TIERS) || isOn(EVENTS);
        wish.cars = isOn(CARS);
        wish.upgrades = isOn(UPGRADES);
        wish.badges = isOn(BADGES);
        wish.level = level();
        if (!wish.money && !wish.tiers && !wish.cars && !wish.upgrades && !wish.badges && wish.level == 0) {
            return null;
        }
        File save = save();
        if (save == null) {
            return "There's no save yet. Your cheats will be added the next time you start the game after it has saved.";
        }
        try {
            byte[] before = Files.readAllBytes(save.toPath());
            byte[] after = SaveCheats.applyPending(before, wish);
            if (after != null) {
                Files.write(undoFile().toPath(), before);
                SaveCheats.write(save, after);
            }
            rest(after == null ? before : after);
            return null;
        } catch (SaveCheats.Problem e) {
            return e.getMessage() + " Your save hasn't been changed.";
        } catch (IOException | RuntimeException e) {
            Log.w("shift", "cheats: could not put them in before the game started", e);
            return "The cheats couldn't be added. Check that you have enough free storage. Your save hasn't been changed.";
        }
    }

    /** What is part of the save for good is done, so its switch can rest. */
    private void rest(byte[] save) {
        for (String key : new String[] {TIERS, CARS, BADGES}) {
            if (isOn(key) && isOwned(key, save)) {
                setOn(key, false);
            }
        }
        if (level() > 0 && SaveCheats.level(save) >= level()) {
            setLevel(0);
        }
    }
}
