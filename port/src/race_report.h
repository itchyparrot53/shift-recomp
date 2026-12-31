#pragma once

#include <rex/types.h>

// Developer aid: SHIFT_RACE_REPORT=<seconds> logs how fast the game itself runs, to compare frame rates with each other.
namespace shift {

/** Called once for each finished frame. */
void ReportFrame(u8* base);

/** Seconds since the player's car first moved in a race; below 0 before that or without SHIFT_RACE_REPORT. */
double RaceTime();

}  // namespace shift
