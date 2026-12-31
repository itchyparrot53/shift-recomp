// Developer aid: SHIFT_TEST_PAD=<file> gives player 1 a controller that a script holds, so tests run
// while the window is in the background. The file has six numbers: buttons lt rt lx ly packet.
// Off unless the variable is set. scripts/drive.ps1 writes the file.
// SHIFT_TEST_APP=<file> plays the app's layer (src/app_layer.h) on a PC. Each line that is added to the file is
// "menu 0|1", "touch buttons lt rt lx ly rx ry" or "set name value".

#include <chrono>
#include <cstdio>
#include <cstdlib>
#include <fstream>
#include <sstream>
#include <string>
#include <thread>

#include <rex/ppc/hook.h>

#include "app_layer.h"
#include "race_report.h"
#include "generated/default/shift_funcs.h"

namespace {

void PlayApp(const char* path) {
  std::streamoff done = 0;
  while (true) {
    std::this_thread::sleep_for(std::chrono::milliseconds(20));
    std::ifstream file(path, std::ios::binary);
    file.seekg(done);
    for (std::string line; std::getline(file, line) && !file.eof(); done = file.tellg()) {
      std::istringstream words(line);
      std::string what, name, value;
      words >> what;
      if (what == "menu") {
        words >> value;
        shift::SetMenuOpen(value == "1");
      } else if (what == "set") {
        words >> name >> value;
        shift::ChangeSetting(name, value);
      } else if (what == "touch") {
        int n[7] = {};
        for (int& number : n) words >> number;
        shift::SetTouch({static_cast<u16>(n[0]), static_cast<u8>(n[1]), static_cast<u8>(n[2]), static_cast<i16>(n[3]),
                           static_cast<i16>(n[4]), static_cast<i16>(n[5]), static_cast<i16>(n[6])});
      }
    }
  }
}

/** Puts what the script holds in place of the real controller. */
void ReadTestPad(const char* path, u8* base, u32 state) {
  static thread_local int last[6] = {};
  if (std::FILE* file = std::fopen(path, "r")) {
    int now[6];
    // A half written file gives fewer numbers: keep the last whole state.
    if (std::fscanf(file, "%d %d %d %d %d %d", &now[0], &now[1], &now[2], &now[3], &now[4], &now[5]) == 6)
      for (int i = 0; i < 6; ++i) last[i] = now[i];
    std::fclose(file);
  }
  // SHIFT_TEST_STEER="FROM TO STICK": from and to that many seconds after the car first moved the stick is held there, on
  // full gas, so that two runs hit the same wall. Needs SHIFT_RACE_REPORT.
  static const char* const steer = std::getenv("SHIFT_TEST_STEER");
  static double from = 0, to = -1;
  static int stick = 0;
  static const bool is_steered = steer && std::sscanf(steer, "%lf %lf %d", &from, &to, &stick) == 3;
  if (const double time = is_steered ? shift::RaceTime() : -1; time >= 0) {
    last[2] = 255;
    last[3] = time >= from && time < to ? stick : 0;
    ++last[5];
  }
  REX_STORE_U32(state, static_cast<u32>(last[5]));
  REX_STORE_U16(state + 4, static_cast<u16>(last[0]));
  REX_STORE_U8(state + 6, static_cast<u8>(last[1]));
  REX_STORE_U8(state + 7, static_cast<u8>(last[2]));
  REX_STORE_U16(state + 8, static_cast<u16>(last[3]));
  REX_STORE_U16(state + 10, static_cast<u16>(last[4]));
  REX_STORE_U32(state + 12, 0);
}

}  // namespace

// XInputGetState(user, state)
REX_EXTERN(__imp__sub_82709968);
REX_HOOK_RAW(sub_82709968) {
  static const char* const path = std::getenv("SHIFT_TEST_PAD");
  static const bool is_played = [] {
    const char* app = std::getenv("SHIFT_TEST_APP");
    if (app) std::thread(PlayApp, app).detach();
    return app != nullptr;
  }();
  static_cast<void>(is_played);
  const u32 user = ctx.r3.u32, state = ctx.r4.u32;
  __imp__sub_82709968(ctx, base);
  if (path && user == 0 && state) {
    ReadTestPad(path, base, state);
    ctx.r3.u64 = 0;
  }
  if (ctx.r3.u32 == 0) shift::AddTouch(base, user, state);
}
