// Earthworm Jim HD on Android, on ReXGlue v0.10: the SDK fork NFSMW and Sonic 4 run on (upstream v0.10.0 with the
// Android patches of Rayman Origins, android/sdk-patches). Only the Android build compiles this file
// (ewj/android_v010/CMakeLists.txt). The desktop build is ewj/CMakeLists.txt (v0.12).
#if defined(__ANDROID__)

#include <cstdlib>
#include <filesystem>
#include <memory>

#include <rex/cvar.h>
#include <rex/filesystem.h>
#include <rex/logging.h>
#include <rex/rex_app.h>

#include "generated/v010/default/earthworm_jim_hd_init.h"  // PPCImageConfig, from the v0.10 codegen

// The full game, compiled in. XAM's license mask (kernel.license_mask, xam_content.cpp) has bit 0 set when the game
// is bought; the SDK's default is 0, which the game reads as the trial. Android has no Trial option any more, so the
// value is forced on every start rather than defaulted, and a value saved in the settings file cannot undo it.
constexpr const char* kEwjLicenseMask = "1";

class EarthwormJimHdAndroidApp : public rex::ReXApp {
 public:
  using rex::ReXApp::ReXApp;

  static std::unique_ptr<rex::ui::WindowedApp> Create(rex::ui::WindowedAppContext& ctx) {
    return std::unique_ptr<EarthwormJimHdAndroidApp>(
        new EarthwormJimHdAndroidApp(ctx, "earthworm_jim_hd", PPCImageConfig));
  }

 protected:
  // GameActivity sets REX_APP_FOLDER to files/ewj, the folder GameImporter fills with game/. On Android the SDK's
  // executable folder is not usable (app_process's folder under /system/bin), so every path is given here.
  void OnConfigurePaths(rex::PathConfig& paths) override {
    const char* folder = std::getenv("REX_APP_FOLDER");
    if (!folder || !*folder) return;  // not started by GameActivity: the SDK's defaults
    const std::filesystem::path app(folder);
    paths.game_data_root = app / "game";
    paths.user_data_root = app / "user";
    paths.cache_root = app / "cache";
    paths.config_path = app / "earthworm_jim_hd.toml";
  }

  // The port's defaults (the v0.12 port's ApplyPortDefaults, with the v0.10 names). Each one only applies when the
  // player has not set it, the same rule NFSMW uses.
  void OnPostInitLogging() override {
    SetDefault("gpu_plugin", "xenos");
    // The game binds textures whose fetch constant type is 0. Without this the runtime unbinds them: no textures.
    SetDefault("gpu_allow_invalid_fetch_constants", "true");
    // The game paces itself by real elapsed time; submitting at every primary buffer end stalls it (v0.9 notes).
    SetDefault("vulkan_submit_on_primary_buffer_end", "false");
    // The game is 720p: report that whatever the window size, so the letterbox keeps its shape.
    SetDefault("present_letterbox", "true");
    SetDefault("video_mode_width", "1280");
    SetDefault("video_mode_height", "720");
    // Forced, not defaulted: the full game is the only edition (see kEwjLicenseMask).
    ForceFlag("license_mask", kEwjLicenseMask);
  }

 private:
  static void SetDefault(const char* name, const char* value) {
    if (rex::cvar::GetFlagInfo(name) == nullptr) return;     // not registered in this build
    if (rex::cvar::HasNonDefaultValue(name)) return;         // set explicitly: keep it
    rex::cvar::SetFlagByName(name, value);
  }

  static void ForceFlag(const char* name, const char* value) {
    if (rex::cvar::GetFlagInfo(name) == nullptr) return;     // not registered in this build
    rex::cvar::SetFlagByName(name, value);
  }
};

REX_DEFINE_APP(earthworm_jim_hd, EarthwormJimHdAndroidApp::Create)

#endif  // __ANDROID__
