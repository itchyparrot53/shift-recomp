#pragma once

#include <string>
#include <string_view>

// SHIFT_SHAPE (scene_layout.cpp) makes the view wider for long screens; the engine needs --gpu.xenos.present_aspect with it.
//
// Parts of the picture that the game may draw smaller or less often, for phones. All are off unless a variable or
// ChangeSetting() asks for them. Each has a variable for the start; those marked "live" can also change in a race.
//   SHIFT_MIRRORS=N       live, "game.mirrors": draw the mirrors every Nth frame, 0 never. The game's own is 1.
//                         Nothing waits longer than 30 ms for its turn, so at 30 frames a second all are drawn in each.
//   SHIFT_REFLECTIONS=N   live, "game.reflections": the same for what shines in the cars.
//   SHIFT_GAUGES=N        live, "game.gauges": the same for the gauges, the map and the other parts of the display in a race.
//   SHIFT_RACE_BLUR=0     live, "game.race_blur": no blur at speed.
//   SHIFT_FOCUS_BLUR=0    live, "game.focus_blur": no blur of what is far away or very near.
//   SHIFT_SHADOW_SIZE=N   columns and lines of each shadow map, from the next loading screen on. The game's own is 1024.
//   SHIFT_SCENE_HEIGHT=N  lines of the 3D picture, with the text and gauges still at 720. Counts at the start only.
namespace shift {

/** Changes one of the live settings above. @return False if the name is none of them. */
bool ChangeSaving(std::string_view name, const std::string& value);

/** Lines of the 3D picture, 720 if nothing else was asked for. */
int SceneHeight();

}  // namespace shift
