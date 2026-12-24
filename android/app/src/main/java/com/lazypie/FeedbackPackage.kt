package com.lazypie

import android.view.HapticFeedbackConstants
import android.media.AudioManager
import android.media.MediaPlayer
import com.facebook.react.bridge.LifecycleEventListener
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

internal class Feedback(context: ReactApplicationContext) : ReactContextBaseJavaModule(context), LifecycleEventListener {
  private var player: MediaPlayer? = null
  init { context.addLifecycleEventListener(this) }

  private fun releaseSound() {
    player?.release()
    player = null
  }

  @ReactMethod
  fun splash() {
    val context = reactApplicationContext
    context.runOnUiQueueThread {
      val audio = context.getSystemService(AudioManager::class.java)
      if (context.currentActivity?.hasWindowFocus() != true ||
          audio.ringerMode != AudioManager.RINGER_MODE_NORMAL ||
          audio.isStreamMute(AudioManager.STREAM_MUSIC) || audio.isMusicActive) return@runOnUiQueueThread
      releaseSound()
      try {
        val clip = MediaPlayer.create(context, R.raw.splash_toing) ?: return@runOnUiQueueThread
        player = clip
        clip.setVolume(.48f, .48f)
        clip.setOnCompletionListener { if (player === it) releaseSound() }
        clip.setOnErrorListener { source, _, _ ->
          if (player === source) releaseSound()
          true
        }
        clip.start()
      } catch (_: RuntimeException) { releaseSound() }
    }
  }

  @ReactMethod
  fun stopSplash() { reactApplicationContext.runOnUiQueueThread { releaseSound() } }
  override fun onHostPause() = releaseSound()
  override fun onHostDestroy() = releaseSound()
  override fun onHostResume() = Unit
  override fun invalidate() {
    reactApplicationContext.removeLifecycleEventListener(this)
    stopSplash()
    super.invalidate()
  }

  override fun getName() = NAME

  @ReactMethod
  fun tap() {
    reactApplicationContext.runOnUiQueueThread {
      reactApplicationContext.currentActivity?.window?.decorView
        ?.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
    }
  }
}
