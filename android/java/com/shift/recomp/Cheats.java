package com.shift.recomp;

import android.content.Context;
import android.util.Log;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

/**
 * The launcher's cheat switches. A switch is a standing instruction: the chosen cheats are put into the player's save
 * in one write just before the game starts (MainActivity.startGame), when the game is not running. Money is put back at
 * every start while its switch is on; car tiers and every car are part of the save once they are in ("unlocked").
 */
final class Cheats {
    /** Prefs keys of the three switches. */
    static final String MONEY = "cheat money";
    static final String TIERS = "cheat tiers";
    static final String CARS = "cheat cars";

    private Cheats() {
    }

    static File user(Context context) {
        return Prefs.userFolder(context);
    }

    /** The one copy kept for Undo: the save as it was before the last cheat was put in. */
    static File undoFile(Context context) {
        return new File(context.getFilesDir(), "cheat-undo.sav");
    }

    /** Whether the save already has all five career car tiers. */
    static boolean ownsTiers(byte[] save) {
        return save != null && SaveCheats.tiers(save) >= 5;
    }

    /** Whether the save already lists every car in My Cars. */
    static boolean ownsCars(byte[] save) {
        return save != null && SaveCheats.cars(save) >= SaveCheats.carCount();
    }

    /** Whether a switch is on, or its thing is already part of the save. */
    static boolean isOn(Prefs prefs, String key, byte[] save) {
        if (TIERS.equals(key)) {
            return prefs.isOn(TIERS) || ownsTiers(save);
        }
        if (CARS.equals(key)) {
            return prefs.isOn(CARS) || ownsCars(save);
        }
        return prefs.isOn(MONEY);
    }

    /** Whether a switch's thing is already part of the save and can no longer be turned off. */
    static boolean isOwned(String key, byte[] save) {
        if (TIERS.equals(key)) {
            return ownsTiers(save);
        }
        if (CARS.equals(key)) {
            return ownsCars(save);
        }
        return false;
    }

    /**
     * Puts the cheats whose switches are on into the save, in one write, keeping the save as it was in the Undo copy.
     * Returns what stood in the way, for the player, or null. Not on the screen's own thread.
     */
    static String prepare(Context context, Prefs prefs) {
        File save = SaveCheats.find(user(context));
        boolean money = prefs.isOn(MONEY);
        boolean tiers = prefs.isOn(TIERS);
        boolean cars = prefs.isOn(CARS);
        if (!money && !tiers && !cars) {
            return null;
        }
        if (save == null) {
            return "There's no save yet. Your cheats will be added the next time you start the game after it has saved.";
        }
        try {
            byte[] before = Files.readAllBytes(save.toPath());
            boolean hasTiers = ownsTiers(before);
            boolean hasCars = ownsCars(before);
            // A permanent cheat that is already part of the save is done, so its switch can rest.
            if (hasTiers) {
                prefs.setOn(TIERS, false);
            }
            if (hasCars) {
                prefs.setOn(CARS, false);
            }
            byte[] after = SaveCheats.applyPending(before, money, tiers, cars);
            if (after == null) {
                return null;
            }
            Files.write(undoFile(context).toPath(), before);
            SaveCheats.write(save, after);
            if (ownsTiers(after)) {
                prefs.setOn(TIERS, false);
            }
            if (ownsCars(after)) {
                prefs.setOn(CARS, false);
            }
            return null;
        } catch (SaveCheats.Problem e) {
            return e.getMessage() + " Your save hasn't been changed.";
        } catch (IOException | RuntimeException e) {
            Log.w("shift", "cheats: could not put them in before the game started", e);
            return "The cheats couldn't be added. Check that you have enough free storage. Your save hasn't been changed.";
        }
    }
}
