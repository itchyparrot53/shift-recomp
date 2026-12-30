package com.shift.recomp;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.time.ZoneId;
import java.util.Locale;

/**
 * The cheats as switches, like the other games' launchers. A switch is a standing instruction, carried out just
 * before the next start of the game (Cheats.prepare); nothing in the save is changed on this screen. Money is put
 * back at every start while its switch is on; car tiers and every car are part of the save once they are in.
 */
public final class CheatsActivity extends Activity {
    private LinearLayout page;
    private Prefs prefs;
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
        prefs = new Prefs(this);
        show();
    }

    private void show() {
        File save = SaveCheats.find(Cheats.user(this));
        byte[] bytes = null;
        if (save != null) {
            try {
                bytes = Files.readAllBytes(save.toPath());
            } catch (IOException e) {
                android.util.Log.w("shift", "cheats: could not read the save", e);
            }
        }
        page.removeAllViews();
        page.addView(Ui.heading(this, "Cheats"));
        page.addView(Ui.text(this, "Switch on what you like. Cheats take effect the next time you start the game, as long as it has a save. Your "
                + "progress is kept, and neither the disc nor the game is changed.", 14, Ui.TEXT), Ui.wide(this, 4));
        String said;
        if (bytes == null) {
            said = "There's no save yet. Start a career first, and your cheats will be added the next time you start the game after it has saved.";
        } else {
            long money = SaveCheats.money(bytes);
            int cars = SaveCheats.cars(bytes);
            said = money < 0 || cars < 0 ? "This version of the app doesn't recognise your save."
                    : String.format(Locale.ROOT, "Your save: $%,d, %d %s.", money, cars, cars == 1 ? "car" : "cars");
        }
        addCard(Ui.text(this, said, 15, Ui.WHITE));
        noticeView = Ui.text(this, notice, 15, isProblem ? Ui.WARNING : Ui.AMBER);
        noticeView.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        noticeView.setVisibility(notice.isEmpty() ? View.GONE : View.VISIBLE);
        addCard(noticeView);

        Switch first = null;
        Switch money = addSwitch("Unlimited money", Cheats.MONEY, bytes);
        first = money;
        addSwitch("All car tiers", Cheats.TIERS, bytes);
        addSwitch("Every car", Cheats.CARS, bytes);

        if (!isBusy && Cheats.undoFile(this).exists()) {
            page.addView(Ui.secondary(this, "Undo the last cheat", this::askUndo), Ui.wide(this, 16));
        }
        Button back = Ui.secondary(this, "Back", this::finish);
        page.addView(back, Ui.wide(this, !isBusy && Cheats.undoFile(this).exists() ? 8 : 16));
        (first == null ? back : first).requestFocus();
    }

    private Switch addSwitch(String name, String key, byte[] bytes) {
        boolean owned = Cheats.isOwned(key, bytes);
        Switch view = Ui.toggle(this, owned ? name + " (unlocked)" : name, Cheats.isOn(prefs, key, bytes));
        view.setEnabled(!owned);
        TextView about = Ui.text(this, about(key, bytes), 13, Ui.QUIET);
        view.setOnCheckedChangeListener((button, on) -> {
            prefs.setOn(key, on);
            about.setText(about(key, bytes));
        });
        page.addView(view, Ui.wide(this, 10));
        page.addView(about);
        return view;
    }

    private String about(String key, byte[] bytes) {
        if (Cheats.MONEY.equals(key)) {
            return "Tops your cash up to $99,999,999 every time the game starts. Switch it off and you keep whatever is left.";
        }
        String what = Cheats.TIERS.equals(key) ? "Unlocks Tiers 1 to 5. "
                : "All " + SaveCheats.carCount() + " cars in the game in My Cars, with 99 garage spaces and Tiers 1 to 5 unlocked. ";
        return what + (Cheats.isOwned(key, bytes) ? "It's already unlocked and saved." : "Stays in your save.");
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
        File save = SaveCheats.find(Cheats.user(this));
        if (save == null) {
            throw new SaveCheats.Problem("There's no save on this device now, so nothing was changed.");
        }
        byte[] old = Files.readAllBytes(Cheats.undoFile(this).toPath());
        if (!SaveCheats.good(old)) {
            throw new SaveCheats.Problem("The copy from before the cheats is damaged, so nothing was changed.");
        }
        writeChecked(save, old, old);
        Files.deleteIfExists(Cheats.undoFile(this).toPath());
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
