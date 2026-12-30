#pragma once

#include <string>
#include <string_view>

#include <rex/hid/pad.h>
#include <rex/types.h>

// What the app lays over the game: the touch controls and a menu. Android's side is in GameActivity.java, and
// src/android_glue.cpp passes its calls on. All of it may be called from any thread.
namespace shift {

/** The touch controls as they are now. Player 1 gets them on top of the controller. */
void SetTouch(const rex::hid::PadState& state);

/** With the menu open the game gets no input, and hears that the console's own menu is up, at which it pauses. */
void SetMenuOpen(bool is_open);

/** Called once a frame while a race is on the track. */
void OnRaceFrame();

/** Whether race frames were seen within the last second; false in menus, films and the pause screen. */
bool IsOnTrack();

/**
 * Changes a setting of the running game: "max_fps", or one of the engine's by its full name.
 *
 * @return False if there is no such setting or it refuses the value.
 */
bool ChangeSetting(std::string_view name, const std::string& value);

/** The most frames a second, 0 for no limit. */
int FrameLimit();

/** Puts the touch controls into what the game reads as a user's controller (XINPUT_STATE, console order). */
void AddTouch(u8* base, u32 user, u32 state);

}  // namespace shift
