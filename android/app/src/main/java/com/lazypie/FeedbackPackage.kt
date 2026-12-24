package com.lazypie

import android.view.HapticFeedbackConstants
import com.facebook.react.BaseReactPackage
import com.facebook.react.bridge.NativeModule
import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.bridge.ReactContextBaseJavaModule
import com.facebook.react.bridge.ReactMethod
import com.facebook.react.module.model.ReactModuleInfo
import com.facebook.react.module.model.ReactModuleInfoProvider

private const val NAME = "LazyPieFeedback"

// Use Android's own touch feedback so the system setting is always respected.
class FeedbackPackage : BaseReactPackage() {
  override fun getModule(name: String, reactContext: ReactApplicationContext): NativeModule? =
    when (name) { NAME -> Feedback(reactContext); "KiteFlight" -> KiteFlight(reactContext); else -> null }

  override fun getReactModuleInfoProvider() = ReactModuleInfoProvider {
    mapOf("KiteFlight" to ReactModuleInfo("KiteFlight", KiteFlight::class.java.name, false, false, false, false), NAME to ReactModuleInfo(
      NAME, Feedback::class.java.name, canOverrideExistingModule = false,
      needsEagerInit = false, isCxxModule = false, isTurboModule = false
    ))
  }
}

internal class Feedback(context: ReactApplicationContext) : ReactContextBaseJavaModule(context) {
  override fun getName() = NAME

  @ReactMethod
  fun tap() {
    reactApplicationContext.runOnUiQueueThread {
      reactApplicationContext.currentActivity?.window?.decorView
        ?.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
    }
  }
}
