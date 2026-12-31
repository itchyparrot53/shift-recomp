// Optional game-side scene layout. ProjectShift found that Shift's 1280x720 scene uses three strips at four samples
// because of the console's video memory; without MSAA it fits in one strip and costs far fewer render passes on a phone.
// Our v3 table entry is at 0x820392CC (the original 0x820384F4 bytes were found unchanged there by
// scripts/pe_find_table.py). Off unless SHIFT_SCENE_MSAA is 0 or 2.

#include <algorithm>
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
  __imp__sub_8265C690(ctx, base);
}
