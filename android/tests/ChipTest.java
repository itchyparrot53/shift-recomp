package com.shift.recomp;

/** The chips' names, the driver for each, and what the log says. A real log may be given: its driver's id and chip must come out. */
public final class ChipTest {
    private static int wrong;

    private static void same(Object is, Object should, String what) {
        boolean isRight = is.equals(should);
        wrong += isRight ? 0 : 1;
        System.out.println((isRight ? "ok    " : "WRONG ") + what + ": " + is + (isRight ? "" : ", not " + should));
    }

    public static void main(String[] args) throws Exception {
        String[] names = {"Adreno740v2\n", "740", "Turnip Adreno (TM) 740", "740", "Adreno (TM) 650", "650", "Adreno650v3", "650", "Adreno (TM) 830", "830",
            "Mali-G715", "0", "", "0", "Android Emulator OpenGL ES Translator (NVIDIA GeForce RTX 4070)", "0", "Adreno (TM) 7401", "0", "Adreno X1-85", "0"};
        for (int i = 0; i < names.length; i += 2) {
            same(String.valueOf(Chip.number(names[i])), names[i + 1], "number of " + names[i].trim());
        }
        same(Chip.number(null), 0, "number of nothing");
        Object[] best = {740, Chip.R2, 730, Chip.R2, 750, Chip.R2, 720, Chip.R3, 640, Chip.R3, 650, Chip.R3, 660, Chip.R3, 830, Chip.R4, 840, Chip.R4, 0, "", 540, ""};
        for (int i = 0; i < best.length; i += 2) {
            same(Chip.best((Integer) best[i]), best[i + 1], "driver for " + best[i]);
            same(Chip.isWrong((Integer) best[i], Chip.best((Integer) best[i])), false, "not a wrong one for " + best[i]);
        }
        same(Chip.isWrong(740, Chip.R3), true, "R3 kept from the 740");
        same(Chip.needsMemory(740) || Chip.needsMemory(750) || Chip.needsMemory(0), false, "tiles on the 7xx and unknown");
        same(Chip.needsMemory(650) && Chip.needsMemory(830), true, "memory on the 6xx and 8xx");
        same(Chip.isWorthAsking(740) && Chip.isWorthAsking(650) && !Chip.isWorthAsking(830) && !Chip.isWorthAsking(0), true, "asks on 7xx and 6xx only");

        String device = "2026-12-31 16:20:43.578 I ui  t1 Vulkan device 'Adreno (TM) 650': API 1.1.128 (1.1 used), vendor 0x5143, device 0x6050002, driver version 0x801EA000\n";
        String chosen = "I ui  t1 Vulkan driver: /data/user/0/com.shift.recomp/files/drivers/stevenmxz-27-r3/libvulkan_freedreno.so\n";
        same(Chip.loaded("I ui t1 SDL video driver: android\n" + device), "built-in: Adreno (TM) 650, Vulkan 1.1.128, driver version 0x801EA000", "built-in");
        same(Chip.loaded("W ui t1 The Vulkan driver /a/drivers/x/y.so did not load, taking the system's\n" + device),
                "built-in, because the chosen one did not load: Adreno (TM) 650, Vulkan 1.1.128, driver version 0x801EA000", "did not load");
        same(Chip.loaded(chosen + "W ui t1 The Vulkan driver /a/drivers/x/y.so finds no device here, taking the system's\n" + device),
                "built-in, because the chosen one found no graphics chip that it knows: Adreno (TM) 650, Vulkan 1.1.128, driver version 0x801EA000", "no device");
        same(Chip.loaded("nothing"), "not in the log", "empty log");
        if (args.length > 0) {
            String real = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(args[0])), java.nio.charset.StandardCharsets.UTF_8);
            same(Chip.loaded(real), "stevenmxz-27-r2: Turnip Adreno (TM) 740, Vulkan 1.4.367, driver version 0x6863063", "a real log from the Thor");
        }
        System.out.println(wrong == 0 ? "PASS" : wrong + " WRONG");
        System.exit(wrong == 0 ? 0 : 1);
    }
}
