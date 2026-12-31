// Waits that sleep. Only in the phone build (and its test build for the PC, scripts/build-test.ps1).
//
// The console gave the game all its hardware threads, so the game waits by asking again at once. On a phone that
// keeps big cores at full speed, and the heat takes the clocks away from the threads that work and from the GPU.
// Shift 2 has the same two functions, and scripts/match_reverse.py found these by them.

#include "generated/default/shift_funcs.h"

#include "app_layer.h"
#include "race_report.h"

#include <algorithm>
#include <chrono>
#include <cstdint>
#include <cstdlib>
#include <filesystem>
#include <format>
#include <fstream>
#include <map>
#include <sstream>
#include <string>
#include <vector>

#ifdef __ANDROID__
#include <sched.h>
#include <unistd.h>
#endif

#include <rex/logging/log_category.h>
#include <rex/platform/thread.h>
#include <rex/ppc/hook.h>

namespace {

// 0 turns a wait into a plain call to the game's own function. The defaults are for phones only: on the PC these
// waits are not needed, and leaving them on makes the game take longer to shut down (measured during the PC memory test).
#ifdef __ANDROID__
constexpr int kDefaultGpuWaitUs = 100;
constexpr int kDefaultIdleWaitUs = 500;
constexpr int kDefaultPollWaitUs = 150;
#else
constexpr int kDefaultGpuWaitUs = 0;
constexpr int kDefaultIdleWaitUs = 0;
constexpr int kDefaultPollWaitUs = 0;
#endif

int EnvironmentNumber(const char* variable, int fallback) {
  const char* text = std::getenv(variable);
  return text ? std::atoi(text) : fallback;
}

}  // namespace

// One round of Direct3D's waits for the GPU: (state of the wait) -> 1 to go on waiting. It checks the console's
// clock itself, so a round may take any time below its 5 s limit for a hang.
REX_EXTERN(__imp__sub_823AB5C8);
REX_HOOK_RAW(sub_823AB5C8) {
  static const int wait_us = EnvironmentNumber("SHIFT_GPU_WAIT_US", kDefaultGpuWaitUs);
  if (wait_us > 0) rex::platform::SleepFor(std::chrono::microseconds(wait_us));
  __imp__sub_823AB5C8(ctx, base);
}

// Sleep(milliseconds). Worker threads call it with 0 while they have nothing to do.
REX_EXTERN(__imp__sub_826FFEC8);
REX_HOOK_RAW(sub_826FFEC8) {
  static const int wait_us = EnvironmentNumber("SHIFT_IDLE_WAIT_US", kDefaultIdleWaitUs);
  if (ctx.r3.u32 == 0 && wait_us > 0) {
    rex::platform::SleepFor(std::chrono::microseconds(wait_us));
    return;
  }
  __imp__sub_826FFEC8(ctx, base);
}

namespace {

using Clock = std::chrono::steady_clock;

// Rounds that a waiting thread may still make at full speed, so that an answer that comes at once is not held up, and
// the longest such a round takes. More time than that between two of them means that the thread had work.
constexpr int kQuickRounds = 24;
constexpr auto kLongestEmptyRound = std::chrono::microseconds(100);

}  // namespace

// SleepEx(milliseconds, whether queued calls may run) -> 192 if one ran. The threads "Controller" ask for messages and
// look whether one of their processes is due, with this and 0 ms in between. That kept two cores of a phone busy all the
// time (600,000 rounds a second on a PC). Physics and particles have a period in milliseconds and catch up by the clock, and
// the two camera processes look at the clock themselves, so a short sleep takes nothing from any of them.
REX_EXTERN(__imp__sub_826FFE90);
REX_HOOK_RAW(sub_826FFE90) {
  static const int wait_us = EnvironmentNumber("SHIFT_POLL_WAIT_US", kDefaultPollWaitUs);
  static thread_local int empty_rounds = 0;
  static thread_local Clock::time_point last;
  const bool is_poll = wait_us > 0 && ctx.r3.u32 == 0;
  __imp__sub_826FFE90(ctx, base);
  if (!is_poll) return;
  const auto now = Clock::now();
  const bool had_work = ctx.r3.u32 != 0 || now - last > kLongestEmptyRound;
  last = now;
  if (had_work) empty_rounds = 0;
  if (++empty_rounds <= kQuickRounds) return;
  rex::platform::SleepFor(std::chrono::microseconds(wait_us));
  last = Clock::now();
}

namespace {

int ReadNumber(const char* variable) {
  const char* text = std::getenv(variable);
  return text ? std::atoi(text) : 0;
}

#ifdef __ANDROID__
// Logs which threads used the processor, as percent of one core. The names are the engine's.
void ReportThreads() {
  static std::map<int, long> before;
  static Clock::time_point since;
  const auto now = Clock::now();
  const double ticks = std::chrono::duration<double>(now - since).count() * double(sysconf(_SC_CLK_TCK));
  std::vector<std::pair<long, std::string>> used;
  std::map<int, long> seen;
  long all = 0;
  std::error_code error;
  for (const auto& entry : std::filesystem::directory_iterator("/proc/self/task", error)) {
    std::ifstream file(entry.path() / "stat");
    std::string line;
    if (!std::getline(file, line)) continue;
    const size_t open = line.find('('), close = line.rfind(')');
    if (open == std::string::npos || close == std::string::npos) continue;
    std::istringstream rest(line.substr(close + 2));
    std::string skipped;
    for (int i = 0; i < 11; ++i) rest >> skipped;
    long user = 0, system = 0;
    rest >> user >> system;
    const int id = std::atoi(line.c_str());
    seen[id] = user + system;
    const auto old = before.find(id);
    const long spent = user + system - (old == before.end() ? 0 : old->second);
    all += spent;
    used.emplace_back(spent, line.substr(open + 1, close - open - 1));
  }
  before = std::move(seen);
  const bool is_first = since == Clock::time_point{};
  since = now;
  if (is_first) return;
  std::sort(used.rbegin(), used.rend());
  std::string text;
  for (size_t i = 0; i < used.size() && i < 10 && used[i].first * 100 >= ticks; ++i)
    text += std::format(" [{}] {:.0f}", used[i].second, used[i].first * 100 / ticks);
  REXLOG_INFO("threads: {:.0f} % of one core in all:{}", all * 100 / ticks, text);
}

// The processor's cores by speed. Phones have slow cores that Android likes to give to a game's threads, and one or two
// that are faster than all others.
struct Cores {
  cpu_set_t best, good, all_but_best;
  int best_count = 0, good_count = 0;

  Cores() {
    CPU_ZERO(&best);
    CPU_ZERO(&good);
    CPU_ZERO(&all_but_best);
    std::vector<std::pair<int, int>> speeds;
    for (int core = 0; core < int(sysconf(_SC_NPROCESSORS_CONF)); ++core) {
      std::ifstream file(std::format("/sys/devices/system/cpu/cpu{}/cpufreq/cpuinfo_max_freq", core));
      int speed = 0;
      if (file >> speed) speeds.emplace_back(speed, core);
    }
    if (speeds.empty()) return;
    const int fastest = std::max_element(speeds.begin(), speeds.end())->first;
    const int slowest = std::min_element(speeds.begin(), speeds.end())->first;
    if (fastest == slowest) return;
    for (const auto& [speed, core] : speeds) {
      if (speed != fastest) CPU_SET(core, &all_but_best);
      if (speed == fastest) {
        CPU_SET(core, &best);
        ++best_count;
      } else if (speed != slowest) {
        CPU_SET(core, &good);
        ++good_count;
      }
    }
    // Two kinds of cores only: the fast ones are for everything.
    if (good_count < 2) good = best, good_count = best_count;
  }
};

// Gives the thread that reads the console's drawing commands the fastest core for itself, as every frame waits for it,
// and the game's other threads the fast ones. The threads that prepare new graphics may use the slow ones too, so that
// a new track is complete sooner. New threads start where the one that made them is, and Android puts every thread back
// when it moves the app between groups of cores (another app or the second screen comes to the front), so this looks again.
void PlaceThreads() {
  static const Cores cores;
  if (!cores.good_count) return;
  int put_back = 0;
  static std::map<int, const cpu_set_t*> placed;
  std::error_code error;
  for (const auto& entry : std::filesystem::directory_iterator("/proc/self/task", error)) {
    const int id = std::atoi(entry.path().filename().c_str());
    std::ifstream file(entry.path() / "comm");
    std::string name;
    if (id == getpid() || !std::getline(file, name)) continue;
    const cpu_set_t* const place = name.starts_with("GPU Commands")      ? &cores.best
                                   : name.starts_with("Vulkan Pipeline") ? &cores.all_but_best
                                                                          : &cores.good;
    if (const auto known = placed.find(id); known != placed.end() && known->second == place) {
      cpu_set_t now;
      if (sched_getaffinity(id, sizeof(now), &now) != 0 || CPU_EQUAL(&now, place)) continue;
      ++put_back;
    }
    if (sched_setaffinity(id, sizeof(cpu_set_t), place) == 0) placed[id] = place;
  }
  if (put_back) REXLOG_INFO("cores: Android had moved {} threads, they are back", put_back);
  static bool is_logged = false;
  if (!is_logged) REXLOG_INFO("cores: {} for drawing, {} for the game", cores.best_count, cores.good_count);
  is_logged = true;
}
#endif

}  // namespace

// SHIFT_MAX_FPS holds it to that many a second, because a phone that draws
// more than the eye needs is only hotter. SHIFT_REPORT is how often to log the threads, in seconds.
static void FinishFrame(u8* base) {
  shift::ReportFrame(base);
  const int limit = shift::FrameLimit();
  if (limit > 0) {
    static Clock::time_point next = Clock::now();
    const auto step = std::chrono::nanoseconds(1'000'000'000 / limit);
    const auto now = Clock::now();
    next += step;
    if (next > now) {
      rex::platform::SleepFor(std::chrono::duration_cast<std::chrono::microseconds>(next - now));
    } else if (now - next > step) {
      next = now;  // too late to catch up
    }
  }
#ifdef __ANDROID__
  static const bool does_place = ReadNumber("SHIFT_PLACE_THREADS") > 0;
  static Clock::time_point placed;
  if (does_place && Clock::now() - placed >= std::chrono::seconds(3)) {
    placed = Clock::now();
    PlaceThreads();
  }
  static const int every = ReadNumber("SHIFT_REPORT");
  static Clock::time_point last;
  if (every > 0 && Clock::now() - last >= std::chrono::seconds(every)) {
    last = Clock::now();
    ReportThreads();
  }
#endif
}

// Direct3D writes the swap into the GPU's list of commands. The game asks for one picture every second refresh of the
// console's 60 Hz, which holds it at 30. For a limit above that the swap has to come at once, and FinishFrame() keeps the
// time. The game must not see the change, as it compares the value with its own wish every frame.
constexpr u32 kDevicePresentInterval = 13596;
constexpr u32 kPresentAtOnce = 0x80000000;
constexpr int kGameFrameRate = 30;
REX_EXTERN(__imp__sub_823AFBC0);
REX_HOOK_RAW(sub_823AFBC0) {
  static const bool is_allowed = EnvironmentNumber("SHIFT_SWAP_AT_ONCE", 1) > 0;
  if (!is_allowed || shift::FrameLimit() <= kGameFrameRate) {
    __imp__sub_823AFBC0(ctx, base);
    return;
  }
  const u32 interval = ctx.r3.u32 + kDevicePresentInterval;
  const u32 wish = REX_LOAD_U32(interval);
  REX_STORE_U32(interval, kPresentAtOnce);
  __imp__sub_823AFBC0(ctx, base);
  REX_STORE_U32(interval, wish);
}

// Direct3D's swap, the one place that hands a finished frame to the console's VdSwap.
REX_EXTERN(__imp__sub_823B0100);
REX_HOOK_RAW(sub_823B0100) {
  __imp__sub_823B0100(ctx, base);
  FinishFrame(base);
}
