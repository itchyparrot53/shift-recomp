// The menus look a picture up each time they draw a shape that has none yet. While a page changes, the list they look in can
// answer with what is left of an entry that is gone (0x0000000F, seen twice when the car lot opened from the empty space in My
// Cars after a look at many cars), and the game then took that for a picture and stopped. An address that low is never a
// picture. The game already has a way for "that picture is not there": it draws the shape without one and asks again next time.

#include "generated/default/shift_funcs.h"

#include <atomic>

#include <rex/logging/log_category.h>
#include <rex/ppc/midasm.h>

namespace {
constexpr u32 kLowestPicture = 0x10000;
std::atomic<bool> g_is_told{false};
}  // namespace

REX_MIDASM_BRANCH(MenuPictureGone, (u32 picture)) {
  if (picture >= kLowestPicture) return false;
  if (!g_is_told.exchange(true)) REXLOG_WARN("app: a menu asked for a picture that is gone ({:08X})", picture);
  return true;
}
REX_MIDASM_AT(MenuPictureGone, 0x8239C364, before, 0x8239C3C8, r30);
