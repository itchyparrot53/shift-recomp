#include "savings.h"

#include "generated/default/shift_funcs.h"

#include <atomic>
#include <bit>
#include <chrono>
#include <cstdlib>
#include <unordered_map>

#include <rex/logging/log_category.h>
#include <rex/ppc/hook.h>
#include <rex/ppc/midasm.h>

// Where these places are in the original program, and what they do, was found by ProjectShift (MIT, Copyright (c) 2026
// Punit Ranjan, https://github.com/punitr2007/ProjectShift). The addresses here are those of title update 3.

namespace {

int EnvironmentNumber(const char* variable, int fallback) {
  const char* text = std::getenv(variable);
  return text ? std::atoi(text) : fallback;
}

struct Saving {
  std::string_view name;
  std::atomic<int> value;
};
Saving g_mirrors{"game.mirrors", EnvironmentNumber("SHIFT_MIRRORS", 1)};
Saving g_reflections{"game.reflections", EnvironmentNumber("SHIFT_REFLECTIONS", 1)};
Saving g_race_blur{"game.race_blur", EnvironmentNumber("SHIFT_RACE_BLUR", 1)};
Saving g_focus_blur{"game.focus_blur", EnvironmentNumber("SHIFT_FOCUS_BLUR", 1)};
Saving g_gauges{"game.gauges", EnvironmentNumber("SHIFT_GAUGES", 1)};
Saving g_shadow_size{"game.shadow_size", EnvironmentNumber("SHIFT_SHADOW_SIZE", 1024)};

constexpr u32 kRenderer = 0x83148D9C;
constexpr int kGameHeight = 720;

/** The turns of one thing that is drawn every Nth time. */
struct Turns {
  using Clock = std::chrono::steady_clock;
  u32 count = 0;
  Clock::time_point last;

  /** Whether to draw it now. It never waits longer than it did on the console, which drew everything 30 times a second. */
  bool IsNext(const Saving& saving) {
    constexpr auto kLongestWait = std::chrono::milliseconds(30);
    const int nth = saving.value.load(std::memory_order_relaxed);
    if (nth <= 0) return false;
    const Clock::time_point now = Clock::now();
    if (count++ % u32(nth) != 0 && now - last < kLongestWait) return false;
    last = now;
    return true;
  }
};

}  // namespace

bool shift::ChangeSaving(std::string_view name, const std::string& value) {
  for (Saving* saving : {&g_mirrors, &g_reflections, &g_gauges, &g_race_blur, &g_focus_blur, &g_shadow_size}) {
    if (saving->name != name) continue;
    saving->value = std::atoi(value.c_str());
    return true;
  }
  return false;
}

int shift::SceneHeight() {
  static const int height = EnvironmentNumber("SHIFT_SCENE_HEIGHT", kGameHeight);
  return height;
}

// The mirrors' picture, one job of the renderer. A job that draws nothing leaves the last picture in the mirrors.
REX_EXTERN(__imp__sub_82F94BA0);
REX_HOOK_RAW(sub_82F94BA0) {
  static Turns turns;
  if (turns.IsNext(g_mirrors)) __imp__sub_82F94BA0(ctx, base);
}

// Draws some sides of the cube that the cars reflect (r3). The first time it draws all six, for which +536 is set.
REX_EXTERN(__imp__sub_824A8B18);
REX_HOOK_RAW(sub_824A8B18) {
  static thread_local std::unordered_map<u32, Turns> turns;
  const u32 cube = ctx.r3.u32;
  if (REX_LOAD_U32(cube + 536) != 0 || turns[cube].IsNext(g_reflections)) __imp__sub_824A8B18(ctx, base);
}

// The parts of the display in a race (gauge, map, positions...) are each drawn into a picture of their own when they are marked
// as changed, which they are in every frame. One that is passed over stays marked and keeps its last picture. They take turns, so
// that no frame has all of them, and the first drawing always counts. picture is which part it is, changed its mark.
REX_MIDASM_HOOK(GaugeChanged, (u32 picture, PPCRegister& changed)) {
  static thread_local std::unordered_map<u32, Turns> turns;
  if (changed.u32 == 0) return;
  const auto [of_this, is_new] = turns.try_emplace(picture, Turns{u32(turns.size())});
  if (!is_new && !of_this->second.IsNext(g_gauges)) changed.u64 = 0;
}
REX_MIDASM_AT(GaugeChanged, 0x82F98BE4, after, r11, r10);

// The hot air behind a standing car, the blur at speed and the filters over the whole picture (the grey one after a crash) keep a
// copy of the picture in one and the same texture. The hot air fills it from the 3D picture, the others from the output. With a
// smaller 3D picture they need different sizes, so the texture is made as large as the output (BlurCopySize) and called as large
// as the 3D picture, except while one of the others is drawn.
namespace {

u32 g_shared_copy = 0;  // The renderer's object for it, whose texture (+72) has its size at +36: width and height, less one.

void SetSharedCopySize(u8* base, bool as_output) {
  if (shift::SceneHeight() == kGameHeight || g_shared_copy == 0) return;
  const u32 layout = REX_LOAD_U32(REX_LOAD_U32(kRenderer) + 1020) + (as_output ? 0 : 92);
  const u32 texture = REX_LOAD_U32(g_shared_copy + 72);
  if (texture != 0) REX_STORE_U32(texture + 36, (REX_LOAD_U32(layout) - 1) | (REX_LOAD_U32(layout + 4) - 1) << 13);
}

/** Calls a function of the game that fills the shared copy from the output. */
void DrawFromOutput(PPCFunc* draw, PPCContext& ctx, u8* base) {
  SetSharedCopySize(base, true);
  draw(ctx, base);
  SetSharedCopySize(base, false);
}

}  // namespace

REX_MIDASM_HOOK(SharedCopyMade, (u32 copy, u32 owner, u8* owner_here)) {
  g_shared_copy = copy;
  SetSharedCopySize(owner_here - owner, false);
}
REX_MIDASM_AT(SharedCopyMade, 0x82668C04, after, r3, r26, r26);

// Draws the blur at speed. The game's own answer for "nothing to blur" is 0.
REX_EXTERN(__imp__sub_82664F68);
REX_HOOK_RAW(sub_82664F68) {
  if (g_race_blur.value.load(std::memory_order_relaxed) != 0) {
    DrawFromOutput(__imp__sub_82664F68, ctx, base);
  } else {
    ctx.r3.u64 = 0;
  }
}

// The filters of PostProcessingFilters.xml over the whole picture: at the end of a frame, and where the game asks for them.
REX_EXTERN(__imp__sub_826678D0);
REX_HOOK_RAW(sub_826678D0) { DrawFromOutput(__imp__sub_826678D0, ctx, base); }
REX_EXTERN(__imp__sub_82667818);
REX_HOOK_RAW(sub_82667818) { DrawFromOutput(__imp__sub_82667818, ctx, base); }
REX_EXTERN(__imp__sub_826679A8);
REX_HOOK_RAW(sub_826679A8) { DrawFromOutput(__imp__sub_826679A8, ctx, base); }

// The blur by distance, with the same answer.
REX_EXTERN(__imp__sub_826A41A8);
REX_HOOK_RAW(sub_826A41A8) {
  if (g_focus_blur.value.load(std::memory_order_relaxed) != 0) {
    __imp__sub_826A41A8(ctx, base);
  } else {
    ctx.r3.u64 = 0;
  }
}

// The shadow maps' size, which the game sets up once as a whole number and once as a float.
REX_MIDASM_HOOK(ShadowSize, (PPCRegister& size)) { size.u64 = u64(g_shadow_size.value.load()); }
REX_MIDASM_AT(ShadowSize, 0x8268EB2C, after, r10);
REX_MIDASM_HOOK(ShadowSizeAsFloat, (PPCRegister& size)) { size.f64 = g_shadow_size.value.load(); }
REX_MIDASM_AT(ShadowSizeAsFloat, 0x8268EB44, after, f0);

// A smaller 3D picture. The renderer's layout (+1020) has the size of the output, and at +92 that of the 3D picture, which
// scene_layout.cpp lowers. The game draws the 3D picture through the output's target, so what it draws into it has to
// shrink by the same measure. r31 is the drawing context, r3 the device and r4 the rectangle in pixels.
REX_MIDASM_HOOK(SceneViewport, (u32 context, u32 device, u32 rectangle, u8* rectangle_here)) {
  if (shift::SceneHeight() == kGameHeight) return;
  u8* const base = rectangle_here - rectangle;  // The rectangle is on the game's stack, where the two differ by this only.
  const u32 renderer = REX_LOAD_U32(kRenderer);
  const u32 effects = REX_LOAD_U32(renderer + 764);
  if (effects == 0 || REX_LOAD_U32(context + 4532) != REX_LOAD_U32(renderer + 748) ||
      REX_LOAD_U32(device + 12448) != REX_LOAD_U32(effects + 104)) {
    return;
  }
  const u32 layout = REX_LOAD_U32(renderer + 1020);
  for (u32 i = 0; i < 4; ++i) {
    const u32 at = rectangle + 4 * i, axis = 4 * (i % 2);
    REX_STORE_U32(at, REX_LOAD_U32(at) * REX_LOAD_U32(layout + 92 + axis) / REX_LOAD_U32(layout + axis));
  }
}
REX_MIDASM_AT(SceneViewport, 0x82657700, after, r31, r3, r4, r4);
REX_MIDASM_AT(SceneViewport, 0x826577B8, after, r31, r3, r4, r4);

// A value that the renderer hands to an effect (r3 is which). 25 is the size by which effects divide a place in the 3D
// picture, so it has to be the 3D picture's.
REX_EXTERN(__imp__sub_8266D2B0);
REX_HOOK_RAW(sub_8266D2B0) {
  const bool is_size = ctx.r3.u32 == 25;
  __imp__sub_8266D2B0(ctx, base);
  if (!is_size || shift::SceneHeight() == kGameHeight) return;
  const u32 layout = REX_LOAD_U32(REX_LOAD_U32(kRenderer) + 1020);
  for (u32 i = 0; i < 8; i += 4)
    REX_STORE_U32(ctx.r3.u32 + i, std::bit_cast<u32>(float(REX_LOAD_U32(layout + 92 + i))));
}

// The copy that the blur at speed and the hot air share is made as large as the 3D picture. See SetSharedCopySize().
REX_MIDASM_HOOK(BlurCopySize, (const rex::be_u32* layout, PPCRegister& width, PPCRegister& height)) {
  if (shift::SceneHeight() == kGameHeight) return;
  width.u64 = u32(layout[0]);
  height.u64 = u32(layout[1]);
}
REX_MIDASM_AT(BlurCopySize, 0x82668BB4, after, r28, r10, r9);
