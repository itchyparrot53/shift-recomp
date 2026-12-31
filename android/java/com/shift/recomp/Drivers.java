package com.shift.recomp;

import android.content.Context;
import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLSurface;
import android.opengl.GLES20;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Graphics drivers for Adreno chips, in the "Adreno Tools" form that emulators use: a zip with meta.json and one library.
 * The app carries none. It fetches one from its maker's own page when the player asks, and checks it, or takes a file.
 */
final class Drivers {
    /** The phone's own. */
    static final String SYSTEM = "";

    static final class Offer {
        final String id;
        final String name;
        final String about;
        final String url;
        final String sha256;
        /** The first Android version with all that the driver calls. */
        final int minSdk;

        Offer(String id, String name, String about, String url, String sha256, int minSdk) {
            this.id = id;
            this.name = name;
            this.about = about;
            this.url = url;
            this.sha256 = sha256;
            this.minSdk = minSdk;
        }
    }

    private static final String PURPLE = "https://github.com/MrPurple666/purple-turnip/releases/download/";
    private static final String STEVEN = "https://github.com/StevenMXZ/Adreno-Tools-Drivers/releases/download/";
    // Measured on an AYN Thor (Adreno 740, Android 13): the built-in driver turns races white, R2 and R4 draw them right at 30 frames a second.
    // R2 has been played with most. The others weren't tried yet. Chip.java says which one is offered first.
    static final Offer[] OFFERS = {
        new Offer(Chip.R4, "StevenMXZ Turnip v27.0.0-R4",
                "A newer version from the same maker. The game looks right with it on an AYN Thor too, and runs "
                        + "just as fast.",
                STEVEN + "v27-r4/Turnip_v27.0.0-R4.zip",
                "d4405b137f5938ee5de11f70a718bd81786d1607420e205d62ad35d63ea4aed6", 30),
        new Offer(Chip.R2, "StevenMXZ Turnip v27.0.0-R2",
                "The best choice for this game on an AYN Thor. Races look right with it.",
                STEVEN + "v39/Turnip_v27.0.0-R2.zip",
                "8d30be022582d0c03b1918c019540491d00439e14e9e5e1359fe0bb19004f781", 30),
        // Its checksum is the one that GitHub gives. Shift 2 loaded it on the Thor, with stripes in the picture; this game never ran with it.
        new Offer(Chip.R3, "StevenMXZ Turnip v27.0.0-R3",
                "For older chips, the Adreno 6xx. It stopped crashes on them in another game. Not tested with this game yet.",
                STEVEN + "v40/Turnip_v27.0.0-R3.zip",
                "3a3da776b614550fe8822363bfe7bacca8bc22a5e743d221c196333a54a07add", 30),
        new Offer("mrpurple-t31v2", "MrPurple Turnip T31v2",
                "MrPurple's newest. Not tested with this game yet.",
                PURPLE + "vturnip_mrpurple_T31v2-toasted.adpkg/turnip_mrpurple_T31v2-toasted.adpkg.zip",
                "f49f0b19e69220e7bd799094cc44c60cdea7451330c9c0ed43fb802095bfd610", 30),
        // It calls qsort_r, which Android has since version 16. On older ones the loader falls back to the phone's driver.
        new Offer("mrpurple-t31v1", "MrPurple Turnip T31v1",
                "The one MrPurple recommends for native ports like this. Not tested with this game yet.",
                PURPLE + "vturnip_mrpurple_T31-toasted.adpkg/turnip_mrpurple_T31v1-toasted.adpkg.zip",
                "2e7734b8515d012e6ebc5d74d4ca72e9daaf1b6791a4e062c0cba62dc113a755", 36),
    };

    private static final int MOST = 96 << 20;

    private Drivers() {
    }

    static final class Driver {
        final String id;
        final String name;

        Driver(String id, String name) {
            this.id = id;
            this.name = name;
        }
    }

    private static File folder(Context context) {
        return new File(context.getFilesDir(), "drivers");
    }

    /** What is on the device, without the phone's own. */
    static List<Driver> installed(Context context) {
        List<Driver> list = new ArrayList<>();
        File[] folders = folder(context).listFiles();
        if (folders != null) {
            java.util.Arrays.sort(folders);
            for (File one : folders) {
                if (library(context, one.getName()) != null) {
                    list.add(new Driver(one.getName(), meta(one).optString("name", one.getName())));
                }
            }
        }
        return list;
    }

    /** The library of a driver, or null. */
    static File library(Context context, String id) {
        if (id.isEmpty() || id.contains("/") || id.startsWith(".")) {
            return null;
        }
        File one = new File(folder(context), id);
        String name = meta(one).optString("libraryName");
        File library = new File(one, name);
        return name.isEmpty() || name.contains("/") || !library.isFile() ? null : library;
    }

    private static JSONObject meta(File folder) {
        byte[] text = Prefs.readAll(new File(folder, "meta.json"));
        try {
            return new JSONObject(text == null ? "{}" : new String(text, StandardCharsets.UTF_8));
        } catch (JSONException e) {
            return new JSONObject();
        }
    }

    static void remove(Context context, String id) {
        if (library(context, id) != null) {
            GameBuild.delete(new File(folder(context), id));
        }
    }

    /** Fetches a driver from its maker. Not on the main thread. */
    static void fetch(Context context, Offer offer) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(offer.url).openConnection();
        connection.setConnectTimeout(15000);
        connection.setReadTimeout(20000);
        byte[] zip;
        try (InputStream in = connection.getInputStream()) {
            zip = readUpTo(in, MOST);
        } finally {
            connection.disconnect();
        }
        if (!sha256(zip).equals(offer.sha256)) {
            throw new GameBuild.Problem("The download wasn't the driver this app expected, so it was deleted.");
        }
        install(context, zip, offer.id);
    }

    /** Takes a driver out of its zip. Returns its id. */
    static String install(Context context, byte[] zip, String wanted) throws IOException {
        JSONObject meta = null;
        try {
            byte[] text = find(zip, "meta.json");
            meta = text == null ? null : new JSONObject(new String(text, StandardCharsets.UTF_8));
        } catch (JSONException e) {
            android.util.Log.w("shift", "driver description", e);
        }
        String name = meta == null ? "" : meta.optString("libraryName");
        byte[] library = name.isEmpty() || name.contains("/") || name.contains("\\") ? null : find(zip, name);
        // An ELF file for 64 bit ARM.
        if (library == null || library.length < 64 || library[0] != 0x7F || library[1] != 'E' || library[4] != 2
                || (library[18] & 0xFF) != 0xB7) {
            throw new GameBuild.Problem("This isn't a graphics driver package. It should be a .zip with a meta.json and a .so file inside.");
        }
        if (meta.optInt("minApi", 0) > android.os.Build.VERSION.SDK_INT) {
            throw new GameBuild.Problem("This driver needs a newer version of Android than this device has.");
        }
        String id = wanted != null ? wanted : "file-" + sha256(library).substring(0, 12);
        File to = new File(folder(context), id);
        GameBuild.delete(to);
        to.mkdirs();
        File file = new File(to, name);
        Files.write(file.toPath(), library);
        file.setReadOnly();
        Files.write(new File(to, "meta.json").toPath(), meta.toString().getBytes(StandardCharsets.UTF_8));
        return id;
    }

    private static byte[] find(byte[] zip, String name) throws IOException {
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip))) {
            for (ZipEntry entry = in.getNextEntry(); entry != null; entry = in.getNextEntry()) {
                String path = entry.getName();
                if (path.substring(path.lastIndexOf('/') + 1).equals(name)) {
                    return readUpTo(in, MOST);
                }
            }
        }
        return null;
    }

    static byte[] readUpTo(InputStream in, int most) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[1 << 16];
        for (int count = in.read(buffer); count >= 0; count = in.read(buffer)) {
            out.write(buffer, 0, count);
            if (out.size() > most) {
                throw new GameBuild.Problem("This file is too big to be a graphics driver.");
            }
        }
        return out.toByteArray();
    }

    private static String sha256(byte[] data) {
        try {
            StringBuilder text = new StringBuilder();
            for (byte b : MessageDigest.getInstance("SHA-256").digest(data)) {
                text.append(String.format(Locale.ROOT, "%02x", b));
            }
            return text.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static int chip = -1;

    /** The number of this device's Adreno chip, or 0. The first call may take a moment. */
    static synchronized int chip(Context context) {
        if (chip < 0) {
            boolean isForTests = (context.getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0;
            byte[] test = isForTests ? Prefs.readAll(new File(context.getExternalFilesDir(null), "test-chip.txt")) : null;
            byte[] name = Prefs.readAll(new File("/sys/class/kgsl/kgsl-3d0/gpu_model"));
            chip = Chip.number(test != null ? new String(test, StandardCharsets.UTF_8) : name == null ? "" : new String(name, StandardCharsets.UTF_8));
            if (chip == 0 && test == null) {
                // Not every device lets apps read that file. OpenGL names the chip on all of them.
                chip = Chip.number(openGlName());
            }
        }
        return chip;
    }

    private static String openGlName() {
        EGLDisplay display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
        int[] version = new int[2];
        if (!EGL14.eglInitialize(display, version, 0, version, 1)) {
            return "";
        }
        EGLConfig[] configs = new EGLConfig[1];
        int[] count = new int[1];
        int[] wanted = {EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT, EGL14.EGL_NONE};
        if (!EGL14.eglChooseConfig(display, wanted, 0, configs, 0, 1, count, 0) || count[0] == 0) {
            return "";
        }
        // The display is the whole process's, so it stays open. Only what is made here goes again.
        EGLSurface surface = EGL14.eglCreatePbufferSurface(display, configs[0], new int[] {EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE}, 0);
        EGLContext gl = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT, new int[] {EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE}, 0);
        String name = null;
        if (EGL14.eglMakeCurrent(display, surface, surface, gl)) {
            name = GLES20.glGetString(GLES20.GL_RENDERER);
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
        }
        EGL14.eglDestroyContext(display, gl);
        EGL14.eglDestroySurface(display, surface);
        return name == null ? "" : name;
    }

    /** Whether this is the driver to try first on this device. */
    static boolean isBest(Context context, String id) {
        return !id.isEmpty() && id.equals(Chip.best(chip(context)));
    }

    /** What stands behind its name on a button. */
    static String mark(Context context, String id) {
        return !isBest(context, id) ? "" : Chip.isSure(chip(context)) ? " (recommended)" : " (try this first)";
    }

    /** The driver to try first instead of the phone's own, or null when nothing is known. */
    static Offer recommended(Context context) {
        for (Offer offer : offers(context)) {
            if (isBest(context, offer.id)) {
                return offer;
            }
        }
        return null;
    }

    /** Those for this device, with the one to try first at the top. */
    static List<Offer> offers(Context context) {
        List<Offer> list = new ArrayList<>();
        for (Offer offer : OFFERS) {
            if (android.os.Build.VERSION.SDK_INT >= offer.minSdk && !Chip.isWrong(chip(context), offer.id)) {
                list.add(isBest(context, offer.id) ? 0 : list.size(), offer);
            }
        }
        return list;
    }

    /** Whether this device can use another driver at all: the drivers are for Adreno chips. */
    static boolean isPossible(Context context) {
        return chip(context) > 0 || new File("/dev/kgsl-3d0").exists() || "qcom".equals(android.os.Build.HARDWARE)
                || android.os.Build.SOC_MANUFACTURER.toLowerCase(Locale.ROOT).startsWith("q");
    }
}
