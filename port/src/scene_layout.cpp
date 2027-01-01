// Optional game-side scene layout. ProjectShift found that Shift's 1280x720 scene uses three strips at four samples
// because of the console's video memory; without MSAA it fits in one strip and costs far fewer render passes on a phone.
// Our v3 table entry is at 0x820392CC (the original 0x820384F4 bytes were found unchanged there by
// scripts/pe_find_table.py). Off unless SHIFT_SCENE_MSAA is 0 or 2.

#include <algorithm>
#include <bit>
#include <cstdlib>
#include <vector>

#include <rex/kernel/guest_memory.h>
#include <rex/kernel/title_runtime.h>
#include <rex/ppc/hook.h>

#include "generated/default/shift_funcs.h"
#include "savings.h"

namespace {

constexpr u32 kScene = 0x820392CC;

int EnvNumber(const char* name, int fallback) {
  const char* text = std::getenv(name);
  return text ? std::atoi(text) : fallback;
}

// Returns the number of strips after the change, or 0 if nothing was changed.
u32 PatchLayout(int samples) {
  if (samples != 0 && samples != 2) return 0;  // 4 is the game's own layout.
  rex::kernel::GuestMemory* memory = REX_GUEST_MEMORY();
  if (!memory) return 0;
  const u32 height = u32(shift::SceneHeight()), width = height * 16 / 9;
  const u32 pitch_tiles = (width * (samples == 4 ? 2 : 1) + 79) / 80;
  const u32 max_height = 1024 / pitch_tiles * 16 / (samples ? 2 : 1);
  const u32 strip_count = (height + max_height - 1) / max_height;
  const u32 strip_height = ((height + strip_count - 1) / strip_count + 31) & ~31u;
  std::vector<u32> words = {width, height, u32(samples / 2), 0, strip_count};
  for (u32 top = 0; top < height; top += strip_height) {
    words.insert(words.end(), {0, top, width, std::min(top + strip_height, height)});
  }
  if (!memory->Protect(kScene, u32(words.size() * 4), rex::kernel::GuestProtect::kReadWrite)) return 0;
  for (size_t i = 0; i < words.size(); ++i) {
    if (!memory->Store(kScene + u32(i * 4), rex::be_u32(words[i]))) return 0;
  }
  (void)memory->Protect(kScene, u32(words.size() * 4), rex::kernel::GuestProtect::kReadOnly);
  return strip_count;
}

// How wide the picture is for its height, 0 for the game's own. SHIFT_SHAPE has it in thousandths.
float PictureShape() {
  const int wanted = EnvNumber("SHIFT_SHAPE", 0);
  return wanted > 1778 ? std::min(wanted, 3556) / 1000.0f : 0;
}

}  // namespace

// sub_8264C858 in the original program: chooses the screen layout. The match is 842 words and scored 0.86.
REX_EXTERN(__imp__sub_8265C690);
REX_HOOK_RAW(sub_8265C690) {
  static bool done = false;
  if (!done) {
    const int samples = EnvNumber("SHIFT_SCENE_MSAA", 4);
    const u32 strips = PatchLayout(samples);
    if (strips != 0) {
      REXLOG_INFO("app: scene layout changed: {}x MSAA in {} strip(s)", samples * 2, strips);
      done = true;
    }
  }
  const u32 display = ctx.r3.u32;
  __imp__sub_8265C690(ctx, base);
  // The game knows 4:3 and 16:9 and keeps one of them here. All that depends on it asks sub_82656CD8: how far the cameras see
  // to the sides, and the shape of gauges, texts and films. So with a wider one it shows more at the sides, nothing stretched.
  constexpr u32 kShape = 776;
  if (const float shape = PictureShape(); shape != 0 && display != 0) {
    REXLOG_INFO("app: the picture is {:.3f} times as wide as high, the game said {:.3f}", shape, std::bit_cast<float>(REX_LOAD_U32(display + kShape)));
    REX_STORE_U32(display + kShape, std::bit_cast<u32>(shape));
  }
}
