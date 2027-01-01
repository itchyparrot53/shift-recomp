package com.shift.recomp;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Locale;

/**
 * The cheats as switches, like the other games' launchers. A switch is a standing instruction, carried out just
 * before the next start of the game (Cheats.prepare); nothing in the save is changed on this screen.
 */
public final class CheatsActivity extends Activity {
    private LinearLayout page;
    private Cheats cheats;
    private String notice = "";
    private boolean isProblem;
    private boolean isBusy;
    private TextView noticeView;

    private interface Work {
        /** Returns what to tell the player. */
        String run() throws IOException;
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        page = Ui.column(this);
        int side = Ui.dp(this, 32);
        page.setPadding(side, Ui.dp(this, 20), side, Ui.dp(this, 20));
        ScrollView scroll = new ScrollView(this);
        scroll.setFocusable(false);
        scroll.addView(page);
        Ui.showPage(this, scroll);
    }

    @Override
    protected void onResume() {
        super.onResume();
        show();
    }

    private void show() {
        cheats = new Cheats(this);
        byte[] bytes = cheats.read();
        page.removeAllViews();
        page.addView(Ui.heading(this, "Cheats"));
        page.addView(Ui.text(this, "Switch on what you like. Cheats take effect the next time you start the game, as long as it has a save. Your "
                + "progress is kept, and neither the disc nor the game is changed.", 14, Ui.TEXT), Ui.wide(this, 4));
        String name = "Your save";
        try {
            SaveList list = Prefs.saveList(this);
            if (list.list().size() > 1) {
                name = list.playing().name;
            }
        } catch (IOException e) {
            android.util.Log.w("shift", "cheats: could not read the list of saves", e);
        }
        String said;
        if (bytes == null) {
            said = "There's no save yet. Start a career first, and your cheats will be added the next time you start the game after it has saved.";
        } else {
            long money = SaveCheats.money(bytes);
            int cars = SaveCheats.shownCars(bytes);
            said = money < 0 || cars < 0 ? "This version of the app doesn't recognise your save."
                    : String.format(Locale.ROOT, "%s: $%,d, %d %s, driver level %d.", name, money, cars, cars == 1 ? "car" : "cars", SaveCheats.level(bytes));
        }
        addCard(Ui.text(this, said + "\nWant to keep your career as it is? Make a copy under Saves first. Cheats only change the save you're playing.", 15, Ui.WHITE));
        noticeView = Ui.text(this, notice, 15, isProblem ? Ui.WARNING : Ui.AMBER);
        noticeView.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        noticeView.setVisibility(notice.isEmpty() ? View.GONE : View.VISIBLE);
        addCard(noticeView);

        Switch first = addSwitch(Cheats.MONEY, bytes);
        addSwitch(Cheats.TIERS, bytes);
        addSwitch(Cheats.CARS, bytes);
        addSwitch(Cheats.UPGRADES, bytes);
        addLevel(bytes);
        addSwitch(Cheats.EVENTS, bytes);
        addSwitch(Cheats.BADGES, bytes);

        boolean canUndo = !isBusy && cheats.undoFile().exists();
        if (canUndo) {
            page.addView(Ui.secondary(this, "Undo the last cheat", this::askUndo), Ui.wide(this, 16));
        }
        page.addView(Ui.secondary(this, "Back", this::finish), Ui.wide(this, canUndo ? 8 : 16));
        first.requestFocus();
    }

    private Switch addSwitch(String key, byte[] bytes) {
        boolean owned = Cheats.isOwned(key, bytes);
        Switch view = Ui.toggle(this, owned ? Cheats.name(key) + " (unlocked)" : Cheats.name(key), owned || cheats.isOn(key));
        view.setEnabled(!owned);
        view.setOnCheckedChangeListener((button, on) -> cheats.setOn(key, on));
        page.addView(view, Ui.wide(this, 10));
        page.addView(Ui.text(this, Cheats.about(key, bytes), 13, Ui.QUIET));
        return view;
    }

    private void addLevel(byte[] bytes) {
        if (Cheats.isOwned(Cheats.LEVEL, bytes)) {
            addSwitch(Cheats.LEVEL, bytes);
            return;
        }
        page.addView(Ui.text(this, Cheats.name(Cheats.LEVEL), 18, Ui.WHITE), Ui.wide(this, 16));
        LinearLayout row = Ui.row(this);
        Ui.choices(this, row, Cheats.levels(), cheats::levelAt, cheats::chooseLevel);
        page.addView(row, Ui.wide(this, 6));
        page.addView(Ui.text(this, Cheats.about(Cheats.LEVEL, bytes), 13, Ui.QUIET), Ui.wide(this, 6));
    }

    private void addCard(TextView view) {
        view.setBackground(Ui.card(this));
        int inside = Ui.dp(this, 12);
        view.setPadding(inside, inside, inside, inside);
        page.addView(view, Ui.wide(this, 10));
    }

    private void askUndo() {
        Ui.ask(this, "Undo the last cheat?",
                "Your save goes back to how it was before the last cheat was added. Anything you've played since then will be lost. "
                        + "Any cheat that's still switched on is added again the next time you start the game.",
                new Ui.Answer("Undo", () -> work("Putting your save back…", this::undo)),
                new Ui.Answer("Cancel", null));
    }

    private String undo() throws IOException {
        if (Prefs.isGameRunning(this)) {
            throw new SaveCheats.Problem("The game is still running. Exit it first.");
        }
        File save = cheats.save();
        if (save == null) {
            throw new SaveCheats.Problem("There's no save on this device now, so nothing was changed.");
        }
        byte[] old = Files.readAllBytes(cheats.undoFile().toPath());
        if (!SaveCheats.good(old)) {
            throw new SaveCheats.Problem("The copy from before the cheats is damaged, so nothing was changed.");
        }
        writeChecked(save, old, old);
        Files.deleteIfExists(cheats.undoFile().toPath());
        return "Done. Your save is back to how it was before the last cheat.";
    }

    /**
     * Writes the save and reads it back. If the bytes do not match (a shared-storage write that did not stick), put
     * back the bytes given as fallback and fail, so the screen never reports a change that is not there.
     */
    private static void writeChecked(File save, byte[] fallback, byte[] wanted) throws IOException {
        SaveCheats.write(save, wanted);
        if (!java.util.Arrays.equals(Files.readAllBytes(save.toPath()), wanted)) {
            SaveCheats.write(save, fallback);
            throw new IOException("The save did not read back as it was written; the change was put back.");
        }
    }

    /** Work on the save file can take a moment, so never on the screen's own thread. */
    private void work(String what, Work work) {
        if (isBusy) {
            return;
        }
        isBusy = true;
        notice = what;
        isProblem = false;
        show();
        new Thread(() -> {
            String said = "";
            boolean failed = false;
            try {
                said = work.run();
            } catch (SaveCheats.Problem e) {
                said = e.getMessage();
                failed = true;
            } catch (IOException | RuntimeException e) {
                android.util.Log.w("shift", "cheats", e);
                said = "That didn't work. Check that you have enough free storage. Your save hasn't been changed.";
                failed = true;
            }
            String last = said;
            boolean isBad = failed;
            runOnUiThread(() -> {
                isBusy = false;
                if (isDestroyed()) {
                    return;
                }
                notice = last;
                isProblem = isBad;
                show();
            });
        }, "cheats").start();
    }
}
