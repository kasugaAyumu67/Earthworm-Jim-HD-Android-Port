// Vulkan capability probe for Mali / Immortalis GPUs on Android.
// Reports what the port needs before the runtime starts: Vulkan 1.1+,
// maxBoundDescriptorSets (4 vs 5+), descriptor indexing features and the
// shader features ReXGlue relies on. Output is a JSON line for logcat.
#pragma once

#include <string>

namespace ewj::android {

struct MaliProbeResult {
  bool vulkan_available = false;   // vkCreateInstance + a physical device worked
  bool meets_minimum = false;      // Vulkan 1.1+, descriptor indexing, 4 sets
  std::string json;                // full report, one line
};

// Runs the probe. Safe to call from any thread; creates and destroys its own
// VkInstance, so it does not touch the game's renderer.
MaliProbeResult RunMaliProbe();

}  // namespace ewj::android
