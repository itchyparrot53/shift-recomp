package com.shift.recomp;

import java.util.Locale;
import java.util.function.IntConsumer;

/**
 * The ready made sets of picture settings, from the coolest to the best looking. Each sets the frame rate limit too, which was the
 * player's own until 0.3.0. Colours, sound and controls stay as they are.
 *
 * On an AYN Thor with StevenMXZ R2 (PROGRESS.md, "Tested on the Thor"), in a quick race without a limit: all savings 60 and more,
 * those of Medium about 50, High about 27 before there were savings, Best about 15.
 */
enum Quality {
    COOL("Cool", 30, 1, 3, false, true, false, "Keeps the device cool and the battery going. 30 frames per second, as on the console, with every speed-up on."),
    LOW("Low", 60, 1, 3, false, false, false, "As fast as it goes. Aims for 60 frames per second, which an AYN Thor reaches in a quick race. The picture is softer "
            + "and the device gets warmer."),
    MEDIUM("Medium", 40, 1, 2, true, true, true, "For everyday play. Aims for %d frames per second at the console's own detail, with smoother edges."),
    HIGH("High", 30, 2, 1, true, true, true, "Twice the console's detail, so distant cars and signs are clearer. An AYN Thor makes 20 to 28 frames per second."),
    BEST("Best", 30, 4, 0, true, true, true, "Four times the console's detail, with finer shadows. For the fastest devices only: an AYN Thor makes about 15 frames per "
            + "second.");

    final String title;
    private final String about;
    private final int limit;
    private final int detail;
    /** Which of Prefs.SAVINGS. */
    private final int saving;
    private final boolean hasBlur;
    private final boolean isUpscaled;
    private final boolean isSmooth;

    Quality(String title, int limit, int detail, int saving, boolean hasBlur, boolean isUpscaled, boolean isSmooth, String about) {
        this.title = title;
        this.limit = limit;
        this.detail = detail;
        this.saving = saving;
        this.hasBlur = hasBlur;
        this.isUpscaled = isUpscaled;
        this.isSmooth = isSmooth;
        this.about = about;
    }

    /** 40 pictures a second only look even on a screen that can show each for as long as the others, such as one with 120 Hz. */
    int limit(Prefs prefs) {
        return limit == 40 && !prefs.canShowEvenly(40) ? 30 : limit;
    }

    String about(Prefs prefs) {
        return String.format(Locale.ROOT, about, limit(prefs));
    }

    /** The one that the settings match, or null after the player changed one by hand. */
    static Quality current(Prefs prefs) {
        for (Quality one : values()) {
            if (prefs.limit() == one.limit(prefs) && prefs.detail() == one.detail && prefs.saving() == one.saving && prefs.isOn(Prefs.BLUR) == one.hasBlur
                    && prefs.isOn(Prefs.UPSCALE) == one.isUpscaled && prefs.isOn(Prefs.SMOOTH_EDGES) == one.isSmooth
                    && prefs.isOn(Prefs.FAST) && !prefs.isOn(Prefs.SHARP)) {
                return one;
            }
        }
        return null;
    }

    static String name(Prefs prefs) {
        Quality now = current(prefs);
        return now == null ? "Custom" : now.title;
    }

    void choose(Prefs prefs) {
        prefs.setLimit(limit(prefs));
        prefs.setDetail(detail);
        prefs.setSaving(saving);
        prefs.setOn(Prefs.BLUR, hasBlur);
        prefs.setOn(Prefs.SMOOTH_EDGES, isSmooth);
        prefs.setOn(Prefs.UPSCALE, isUpscaled);
        prefs.setOn(Prefs.FAST, true);
        prefs.setOn(Prefs.SHARP, false);
    }

    /** The preset that the settings of a version before 0.3.0 were, or null. Those had no say in the limit or the blur. */
    static Quality before(Prefs prefs) {
        for (Quality one : new Quality[] {LOW, MEDIUM, HIGH, BEST}) {
            if (prefs.detail() == one.detail && prefs.saving() == one.saving && prefs.isOn(Prefs.SMOOTH_EDGES) == one.isSmooth && prefs.isOn(Prefs.UPSCALE)
                    && prefs.isOn(Prefs.FAST) && !prefs.isOn(Prefs.SHARP)) {
                return one;
            }
        }
        return null;
    }

    /** The line of the game's menu. The player's own mix is among the values only while it is what counts. */
    static GameMenu.Row row(Prefs prefs, String later, Runnable then) {
        Quality[] all = values();
        Quality now = current(prefs);
        String[] names = new String[all.length + (now == null ? 1 : 0)];
        for (int i = 0; i < all.length; i++) {
            names[i] = all[i].title;
        }
        if (now == null) {
            names[all.length] = name(prefs);
        }
        IntConsumer choose = at -> {
            if (at < all.length) {
                all[at].choose(prefs);
                then.run();
            }
        };
        return GameMenu.Row.values("Quality", (now == null ? "Your own mix of settings. Press to choose a preset." : now.about(prefs)) + later, names,
                () -> current(prefs) == null ? all.length : current(prefs).ordinal(), choose);
    }

    /** What one speed test measured with a preset. */
    static final class Speed {
        final Quality tested;
        final float average;
        final float slowest;

        Speed(Quality tested, float average, float slowest) {
            this.tested = tested;
            this.average = average;
            this.slowest = slowest;
        }

        /**
         * The preset to use after this, which may be the one tested. A test runs without a lower limit than 60. What the others would make
         * follows from how much longer a frame of theirs took on an AYN Thor: Medium 1.25 times Low, High 1.7 times Medium, Best 1.8 times High.
         */
        Quality advice() {
            switch (tested) {
                case BEST:
                    return average >= 30 ? BEST : average * 1.8f >= 30 ? HIGH : MEDIUM;
                case HIGH:
                    return average >= 56 ? BEST : average >= 30 ? HIGH : average * 1.7f >= 40 ? MEDIUM : LOW;
                case MEDIUM:
                    return average >= 52 ? HIGH : average >= 40 ? MEDIUM : LOW;
                default:
                    return average >= 57 ? tested : average >= 50 ? MEDIUM : average >= 30 ? COOL : LOW;
            }
        }

        @Override
        public String toString() {
            return String.format(Locale.ROOT, "%s %.1f %.1f", tested.name(), average, slowest);
        }

        static Speed parse(String text) {
            String[] parts = text.split(" ");
            try {
                return new Speed(valueOf(parts[0]), Float.parseFloat(parts[1]), Float.parseFloat(parts[2]));
            } catch (IllegalArgumentException | ArrayIndexOutOfBoundsException e) {
                return null;
            }
        }
    }
}
