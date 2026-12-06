// Where the game keeps everything it writes: one folder, never the player's
// AppData, Documents or ~/.config (the port is portable).
//
// The SDK keeps its config file, logs, saves (app.user_root) and shader cache
// (app.cache_root, set in settings.cpp) under app.root, which defaults to the
// program's own folder. That is right on Windows, where the launcher puts the
// game in games/earthworm_jim_hd/ beside itself. Two cases need another folder:
//
//  - RecompLauncher passes RECOMPLAUNCHER_DATA ({install}/recompdata), the one
//    place it moves, backs up and keeps through updates. On Linux the program
//    is in {install}/usr/bin, which every update replaces.
//  - A Linux AppImage runs from a read only mount; the SDK would fall back to
//    ~/.config. The data goes in a folder beside the AppImage instead (or,
//    unpacked, in the folder AppRun names as APPDIR).
//
// TRG Launcher always passes --app.root, which wins over both (command line).

#include "paths.h"

#include <cstdlib>
#include <filesystem>
#include <string>

#include <rex/logging/logger.h>

#if defined(__ANDROID__)
#include <android/log.h>
#endif

namespace ewj {
namespace {

std::string Env(const char* name) {
  const char* v = std::getenv(name);
  return v && *v ? std::string(v) : std::string();
}

}  // namespace

std::filesystem::path PortableRoot() {
  namespace fs = std::filesystem;
  if (const std::string data = Env("RECOMPLAUNCHER_DATA"); !data.empty())
    return fs::path(data) / "games" / "earthworm_jim_hd";
#if defined(__ANDROID__)
  // GameActivity names the app's own folder (files/ewj) in REX_APP_FOLDER before the game starts. On Android the
  // SDK's executable folder is app_process's folder under /system/bin, which the app can neither read nor write,
  // so the game, the settings and the saves must come from this folder (as NFSMW's SDK patch does).
  if (const std::string app_folder = Env("REX_APP_FOLDER"); !app_folder.empty())
    return fs::path(app_folder);
#endif
#if !defined(_WIN32)
  if (const std::string appimage = Env("APPIMAGE"); !appimage.empty())
    return fs::path(appimage).parent_path() / "EarthwormJimHD" / "games" / "earthworm_jim_hd";
  // Unpacked (the tarball): AppRun sets APPDIR to the folder; the data goes in it, as the launcher's does.
  if (const std::string appdir = Env("APPDIR"); !appdir.empty())
    return fs::path(appdir) / "EarthwormJimHD" / "games" / "earthworm_jim_hd";
#endif
  return {};  // the SDK's default: the program's folder
}

void ApplyPortableRoot(rex::SettingsRegistry& registry) {
  const std::filesystem::path root = PortableRoot();
  if (root.empty()) return;
  std::error_code ec;
  std::filesystem::create_directories(root, ec);
  // Title layer: an --app.root from the launcher still wins.
  if (auto r = registry.SetText(rex::SettingLayer::kTitle, "app.root", root.generic_string()); !r)
    REXLOG_WARN("EWJ: could not use {} as the data folder", root.generic_string());
}

}  // namespace ewj

namespace ewj {

void ApplyAndroidGameRoot(rex::SettingsRegistry& registry) {
#if defined(__ANDROID__)
  // The game folder is <app folder>/game, where GameImporter puts default.xex and data*.dat (EwjPaths.gameDir).
  // Set on the title layer, so --game_data_root from a command line still wins. Without it, title.game_root is
  // empty: the game refuses to start and the activity closes at once when Jugar is pressed.
  const std::filesystem::path root = PortableRoot();
  if (root.empty()) return;
  const std::filesystem::path game = root / "game";
  __android_log_print(ANDROID_LOG_INFO, "EWJTRACE", "app folder: %s, game folder: %s",
                      root.generic_string().c_str(), game.generic_string().c_str());
  if (auto r = registry.SetText(rex::SettingLayer::kTitle, "title.game_root", game.generic_string()); !r)
    REXLOG_WARN("EWJ: could not use {} as the game folder", game.generic_string());
#else
  (void)registry;
#endif
}

}  // namespace ewj
