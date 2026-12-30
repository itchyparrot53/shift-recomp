// Need for Speed: Shift - ReXGlue Recompiled Project

#include <rex/app/title_app.h>
#include <rex/filesystem/file_system.h>
#include <rex/filesystem/file_system_error.h>
#include <rex/logging/log_category.h>

#include "generated/default/shift_init.h"

class ShiftApp : public rex::app::TitleApp {
 public:
  ShiftApp() : TitleApp("shift", GetRecompiledModule()) {}

 protected:
  // The console's scratch drive "cache:" holds the game's temporary files (it opens
  // "cache:\replaycache.rep" when a race starts). The engine prepares \Device\Harddisk0\Cache0 as a
  // writable 2 GiB memory partition, but only links cache: to it when the title mounts the drive with
  // XMountUtilityDrive. This title never does (it has no such import), so the drive stayed missing and
  // the game logged "no mount covers 'cache:\...'". Link it here, after the runtime is loaded and
  // before the title starts, on PC and Android alike. A name that is already linked is fine.
  [[nodiscard]] rex::Result<void> OnTitleLaunch(rex::kernel::TitleRuntime& title) override {
    rex::Result<void> linked = title.GetFileSystem().Link("cache:", "\\Device\\Harddisk0\\Cache0");
    if (linked) {
      REXLOG_INFO("app: linked cache: to \\Device\\Harddisk0\\Cache0");
      return rex::Ok();
    }
    if (linked.error().code == static_cast<int>(rex::filesystem::FileSystemError::kExists)) {
      REXLOG_INFO("app: cache: already linked");
      return rex::Ok();
    }
    REXLOG_WARN("app: could not link cache: ({})", linked.error().GetDescription());
    return rex::Ok();
  }
};

REX_TITLE_APP(ShiftApp)
