package com.shift.recomp;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;

/** CheatsTest COMPACT_SAVE NON-COMPACT_SAVE SCRATCH: tests SaveCheats on copies of real saves (read only). */
final class CheatsTest {
    private static int failed;

    public static void main(String[] args) throws Exception {
        byte[] compact = Files.readAllBytes(Paths.get(args[0]));
        byte[] wide = Files.readAllBytes(Paths.get(args[1]));
        Path scratch = Files.createDirectories(Paths.get(args[2]));

        check("the real compact save passes its checksums", SaveCheats.good(compact));
        check("its Career Prize Money is 99,969,999 (the test save already bought an Audi with the money cheat)",
                SaveCheats.money(compact) == 99969999);
        check("and it lists 2 cars in My Cars", SaveCheats.cars(compact) == 2);
        check("the save with other game data passes its own checksums", SaveCheats.good(wide));

        byte[] edited = SaveCheats.apply(compact);
        check("the edited save passes its checksums", SaveCheats.good(edited));
        check("the edited save keeps its size", edited.length == compact.length);
        check("the money is 99,999,999", SaveCheats.money(edited) == 99999999);
        String xml = new String(edited, 0xAC, SaveCheats.profileLength(edited), StandardCharsets.ISO_8859_1);
        // a second apply on an already edited save must also pass its checks
        byte[] again = SaveCheats.apply(edited);
        check("a second edit still passes its checksums", SaveCheats.good(again) && SaveCheats.money(again) == 99999999);
        check("it unlocked Tiers 2 to 5 once", xml.contains("data=\"Tier02\"") && xml.contains("data=\"Tier03\"")
                && xml.contains("data=\"Tier04\"") && xml.contains("data=\"Tier05\"") && count(xml, "data=\"Tier01\"") == 1);
        check("the Tiers list says 5", xml.contains("elements=\"5\""));
        check("MP_MaxCarTier is 5", xml.contains("name=\"MP_MaxCarTier\" data=\"5\""));
        check("no old three-digit money is left in the property",
                xml.contains("name=\"Career Prize Money\" data=\"99999999\""));
        Files.write(scratch.resolve("cheat-result.sav"), edited);

        byte[] all = SaveCheats.applyCars(compact);
        check("the all-cars save passes its checksums", SaveCheats.good(all));
        check("the all-cars save keeps its size", all.length == compact.length);
        check("the all-cars save leaves the money alone", SaveCheats.money(all) == SaveCheats.money(compact));
        String allXml = new String(all, 0xAC, SaveCheats.profileLength(all), StandardCharsets.ISO_8859_1);
        check("it owns every car, each once (" + SaveCheats.carCount() + ")",
                count(allXml, "<data class=\"GamerProfile::VehicleAndLiveryId\"") == SaveCheats.carCount());
        check("it has an upgrade profile for every car",
                count(allXml, "<data class=\"VehicleUpgradeProfile\"") == SaveCheats.carCount());
        check("it gives the garage 99 car slots", allXml.contains("name=\"PULCCarSlotCount\" data=\"99\""));
        check("it unlocks Tiers 1 to 5 and the highest car tier",
                allXml.contains("data=\"Tier05\"") && allXml.contains("name=\"MP_MaxCarTier\" data=\"5\""));
        check("the save lists 71 cars in My Cars", SaveCheats.cars(all) == 71);
        byte[] allAgain = SaveCheats.applyCars(all);
        check("a second all-cars edit still passes and changes nothing",
                SaveCheats.good(allAgain) && Arrays.equals(allAgain, all));
        Files.write(scratch.resolve("cheat-cars-result.sav"), all);

        check("the compact save starts with fewer than 5 tiers unlocked",
                SaveCheats.tiers(compact) >= 0 && SaveCheats.tiers(compact) < 5);
        check("the edited save has all 5 tiers", SaveCheats.tiers(edited) == 5);
        check("the all-cars save has all 5 tiers", SaveCheats.tiers(all) == 5);
        byte[] tiersOnly = SaveCheats.applyChosen(compact, false, true, false);
        check("tiers only: checksums pass and the size is kept",
                SaveCheats.good(tiersOnly) && tiersOnly.length == compact.length);
        check("tiers only: Tiers 1 to 5 are unlocked", SaveCheats.tiers(tiersOnly) == 5);
        check("tiers only: the money is unchanged", SaveCheats.money(tiersOnly) == SaveCheats.money(compact));
        check("tiers only: the cars are unchanged", SaveCheats.cars(tiersOnly) == SaveCheats.cars(compact));
        byte[] moneyOnly = SaveCheats.applyChosen(compact, true, false, false);
        check("money only: checksums pass and the size is kept",
                SaveCheats.good(moneyOnly) && moneyOnly.length == compact.length);
        check("money only: the money is 99,999,999", SaveCheats.money(moneyOnly) == 99999999);
        check("money only: the tiers are unchanged", SaveCheats.tiers(moneyOnly) == SaveCheats.tiers(compact));
        check("money only: the cars are unchanged", SaveCheats.cars(moneyOnly) == SaveCheats.cars(compact));
        byte[] everything = SaveCheats.applyChosen(compact, true, true, true);
        check("all three in one write: checksums pass, size kept, 5 tiers, 71 cars and the money",
                SaveCheats.good(everything) && everything.length == compact.length
                        && SaveCheats.tiers(everything) == 5 && SaveCheats.cars(everything) == 71
                        && SaveCheats.money(everything) == 99999999);
        check("apply() is the money and tiers choice",
                Arrays.equals(edited, SaveCheats.applyChosen(compact, true, true, false)));
        check("applyCars() is the cars choice",
                Arrays.equals(all, SaveCheats.applyChosen(compact, false, true, true)));
        check("no choice changes nothing", Arrays.equals(compact, SaveCheats.applyChosen(compact, false, false, false)));
        check("pending switches with none chosen change nothing", SaveCheats.applyPending(compact, false, false, false) == null);
        check("pending switches put in a money-only save",
                SaveCheats.money(SaveCheats.applyPending(compact, true, false, false)) == 99999999
                        && SaveCheats.tiers(SaveCheats.applyPending(compact, true, false, false)) == SaveCheats.tiers(compact));
        check("pending switches put in the tiers and cars together",
                SaveCheats.tiers(SaveCheats.applyPending(compact, false, true, true)) == 5
                        && SaveCheats.cars(SaveCheats.applyPending(compact, false, true, true)) == 71);
        check("pending switches skip what the save already has",
                SaveCheats.applyPending(edited, false, true, false) == null
                        && SaveCheats.applyPending(all, false, false, true) == null
                        && SaveCheats.applyPending(edited, true, false, false) == null);
        check("a money switch on top of the already edited save needs no change",
                SaveCheats.applyPending(edited, true, true, false) == null);

        byte[] bad = compact.clone();
        bad[0x200] ^= 1;
        check("a changed byte is caught by the checksums", !SaveCheats.good(bad));
        boolean refused = false;
        try {
            SaveCheats.apply(bad);
        } catch (SaveCheats.Problem e) {
            refused = true;
        }
        check("a damaged save is refused", refused);

        byte[] wideEdited = SaveCheats.apply(wide);
        check("a save with other data after the profile is compacted and edited",
                SaveCheats.good(wideEdited) && wideEdited.length == wide.length
                        && SaveCheats.money(wideEdited) == 99999999 && SaveCheats.tiers(wideEdited) == 5);
        check("the compacted save has no data after the profile any more", onlyZerosAfterProfile(wideEdited));
        byte[] wideCars = SaveCheats.applyCars(wide);
        check("the non-compact save gets all cars and tiers too",
                SaveCheats.good(wideCars) && SaveCheats.cars(wideCars) == 71 && SaveCheats.tiers(wideCars) == 5);

        // find() must pick the MC02 profile save and skip the all-zero downloaded-content profile
        Path user = scratch.resolve("user");
        Path good = user.resolve("B13EBABEBABEBABE/454108B4/00000001/NFS SHIFT/NFS SHIFT");
        Files.createDirectories(good.getParent());
        Files.write(good, compact);
        Path zero = user.resolve("0000000000000000/454108B4/00000002/A/NFS SHIFT");
        Files.createDirectories(zero.getParent());
        Files.write(zero, compact);
        Path header = user.resolve("B13EBABEBABEBABE/454108B4/Headers/00000001/NFS SHIFT.header");
        Files.createDirectories(header.getParent());
        Files.write(header, new byte[] {1, 2, 3, 4});
        File found = SaveCheats.find(user.toFile());
        check("find returns the player's profile save and not the downloaded-content one",
                found != null && found.toPath().equals(good));
        SaveCheats.write(good.toFile(), edited);
        check("write puts the new bytes in place", Arrays.equals(Files.readAllBytes(good), edited));
        check("no temporary file is left", !new File(good.toFile().getParentFile(), good.getFileName() + ".cheat").exists());

        System.out.println(failed == 0 ? "PASS" : failed + " FAILED");
        System.exit(failed == 0 ? 0 : 1);
    }

    private static int count(String text, String piece) {
        int n = 0;
        for (int i = text.indexOf(piece); i >= 0; i = text.indexOf(piece, i + 1)) {
            n++;
        }
        return n;
    }

    private static boolean onlyZerosAfterProfile(byte[] save) {
        int end = 0xAC + SaveCheats.profileLength(save);
        for (int i = end; i < save.length; i++) {
            if (save[i] != 0) {
                return false;
            }
        }
        return true;
    }

    private static void check(String what, boolean ok) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            failed++;
        }
    }
}
