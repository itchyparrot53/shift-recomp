// A race frame of Shift (v3), matched from the original PAL function 0x82F45B70 (ProjectShift's notes) by
// scripts/match_original.py: exact length 1664 words, similarity 0.86, next match 0.10.

#include "generated/default/shift_funcs.h"

#include "app_layer.h"

#include <rex/ppc/hook.h>

REX_EXTERN(__imp__sub_82F6A8A0);
REX_HOOK_RAW(sub_82F6A8A0) {
  shift::OnRaceFrame();
  __imp__sub_82F6A8A0(ctx, base);
}
