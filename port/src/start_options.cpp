// The game asks for its developers' start options by name, about 60 in all. In the shop version the answer is always no.
// SHIFT_START_OPTIONS answers yes to those it names, with commas between them. The app uses it for the cheat that opens
// every event of the career (Campaign_UnlockAllMissions).

#include "generated/default/shift_funcs.h"

#include <cstdlib>
#include <mutex>
#include <set>
#include <string>
#include <string_view>

#include <rex/logging/log_category.h>
#include <rex/ppc/hook.h>

namespace {

/** The names between commas, each with a comma on both sides so that one name is not found in another. */
const std::string& ChosenOptions() {
  static const std::string options = [] {
    const char* text = std::getenv("SHIFT_START_OPTIONS");
    return text && *text ? std::string(",") + text + "," : std::string();
  }();
  return options;
}

/** Says once for each name that it was asked for, so that a log shows whether an option did anything. */
void LogOnce(const std::string& name) {
  static std::mutex lock;
  static std::set<std::string> known;
  std::lock_guard guard(lock);
  if (known.insert(name).second) REXLOG_INFO("app: start option {} is on", name);
}

}  // namespace

// (name of a start option) -> whether it was given
REX_EXTERN(__imp__sub_822D75A0);
REX_HOOK_RAW(sub_822D75A0) {
  const u32 name = ctx.r3.u32;
  __imp__sub_822D75A0(ctx, base);
  const std::string& chosen = ChosenOptions();
  if (chosen.empty() || name == 0) return;
  const std::string asked = reinterpret_cast<const char*>(REX_RAW_ADDR(name));
  if (chosen.find("," + asked + ",") == std::string::npos) return;
  LogOnce(asked);
  ctx.r3.u64 = 1;
}
