#if defined(__ANDROID__)

#include "mali_probe.h"

#include <android/log.h>
#include <vulkan/vulkan.h>

#include <cstdint>
#include <sstream>
#include <vector>

namespace ewj::android {
namespace {

std::string Json(const char* key, bool value) {
  return std::string("\"") + key + "\":" + (value ? "true" : "false");
}

}  // namespace

MaliProbeResult RunMaliProbe() {
  MaliProbeResult out;
  std::ostringstream j;
  j << "{";

  VkApplicationInfo app{VK_STRUCTURE_TYPE_APPLICATION_INFO};
  app.pApplicationName = "ewj-mali-probe";
  app.apiVersion = VK_API_VERSION_1_1;

  VkInstanceCreateInfo ici{VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO};
  ici.pApplicationInfo = &app;

  VkInstance instance = VK_NULL_HANDLE;
  if (vkCreateInstance(&ici, nullptr, &instance) != VK_SUCCESS) {
    j << "\"error\":\"vkCreateInstance failed\"}";
    out.json = j.str();
    __android_log_print(ANDROID_LOG_WARN, "EWJ", "MALI_PROBE %s", out.json.c_str());
    return out;
  }

  uint32_t count = 0;
  vkEnumeratePhysicalDevices(instance, &count, nullptr);
  std::vector<VkPhysicalDevice> devices(count);
  if (count > 0) vkEnumeratePhysicalDevices(instance, &count, devices.data());
  if (devices.empty()) {
    j << "\"error\":\"no physical devices\"}";
    vkDestroyInstance(instance, nullptr);
    out.json = j.str();
    __android_log_print(ANDROID_LOG_WARN, "EWJ", "MALI_PROBE %s", out.json.c_str());
    return out;
  }
  out.vulkan_available = true;
  VkPhysicalDevice dev = devices[0];

  VkPhysicalDeviceProperties props{};
  vkGetPhysicalDeviceProperties(dev, &props);

  // Vulkan 1.2 features, queried through the chain so we get the real values.
  VkPhysicalDeviceDescriptorIndexingFeatures indexing{
      VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_DESCRIPTOR_INDEXING_FEATURES};
  VkPhysicalDeviceTimelineSemaphoreFeatures timeline{
      VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_TIMELINE_SEMAPHORE_FEATURES};
  VkPhysicalDeviceBufferDeviceAddressFeatures bda{
      VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_BUFFER_DEVICE_ADDRESS_FEATURES};
  indexing.pNext = &timeline;
  timeline.pNext = &bda;

  VkPhysicalDeviceFeatures2 feats{VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_FEATURES_2};
  feats.pNext = &indexing;
  vkGetPhysicalDeviceFeatures2(dev, &feats);

  const VkPhysicalDeviceLimits& lim = props.limits;
  const bool api_ok = props.apiVersion >= VK_API_VERSION_1_1;
  const bool sets_ok = lim.maxBoundDescriptorSets >= 4;
  const bool indexing_ok = indexing.runtimeDescriptorArray == VK_TRUE &&
                           indexing.descriptorBindingPartiallyBound == VK_TRUE;

  j << "\"device\":\"" << props.deviceName << "\","
    << "\"api\":\"" << VK_VERSION_MAJOR(props.apiVersion) << "."
    << VK_VERSION_MINOR(props.apiVersion) << "." << VK_VERSION_PATCH(props.apiVersion) << "\","
    << "\"driver_version\":" << props.driverVersion << ","
    << "\"vendor_id\":" << props.vendorID << ","
    << "\"maxBoundDescriptorSets\":" << lim.maxBoundDescriptorSets << ","
    << "\"maxComputeWorkGroupInvocations\":" << lim.maxComputeWorkGroupInvocations << ","
    << Json("api_1_1", api_ok) << ","
    << Json("runtimeDescriptorArray", indexing.runtimeDescriptorArray == VK_TRUE) << ","
    << Json("descriptorBindingPartiallyBound", indexing.descriptorBindingPartiallyBound == VK_TRUE) << ","
    << Json("timelineSemaphore", timeline.timelineSemaphore == VK_TRUE) << ","
    << Json("bufferDeviceAddress", bda.bufferDeviceAddress == VK_TRUE) << ","
    << Json("geometryShader", feats.features.geometryShader == VK_TRUE) << ","
    << Json("shaderClipDistance", feats.features.shaderClipDistance == VK_TRUE) << ","
    << Json("shaderInt64", feats.features.shaderInt64 == VK_TRUE) << ","
    << Json("sets_ok_4", sets_ok) << ","
    << Json("indexing_ok", indexing_ok) << ","
    << Json("meets_minimum", api_ok && sets_ok && indexing_ok);

  out.meets_minimum = api_ok && sets_ok && indexing_ok;
  j << "}";
  out.json = j.str();

  vkDestroyInstance(instance, nullptr);
  __android_log_print(ANDROID_LOG_INFO, "EWJ", "MALI_PROBE %s", out.json.c_str());
  return out;
}

}  // namespace ewj::android

#endif  // __ANDROID__
