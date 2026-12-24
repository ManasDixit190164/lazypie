package com.lazypie

import android.graphics.Rect
import android.view.MotionEvent
import android.view.View
import com.facebook.react.ReactActivity
import com.facebook.react.ReactActivityDelegate
import com.facebook.react.defaults.DefaultNewArchitectureEntryPoint.fabricEnabled
import com.facebook.react.defaults.DefaultReactActivityDelegate

class MainActivity : ReactActivity() {
  private val boardBounds = Rect()

  // Reserve vertical strokes before ScrollView intercepts the first MOVE.
  // The Android view hierarchy clears this flag on UP, CANCEL or the next DOWN.
  override fun dispatchTouchEvent(event: MotionEvent): Boolean {
    val handled = super.dispatchTouchEvent(event)
    if (event.actionMasked == MotionEvent.ACTION_DOWN) {
      val board = window.decorView.findViewWithTag<View>("trace-board")
      if (board != null && board.getGlobalVisibleRect(boardBounds) &&
          boardBounds.contains(event.rawX.toInt(), event.rawY.toInt())) {
        board.parent?.requestDisallowInterceptTouchEvent(true)
      }
    }
    return handled
  }


  /**
   * Returns the name of the main component registered from JavaScript. This is used to schedule
   * rendering of the component.
   */
  override fun getMainComponentName(): String = "LazyPie"

  /**
   * Returns the instance of the [ReactActivityDelegate]. We use [DefaultReactActivityDelegate]
   * which allows you to enable New Architecture with a single boolean flags [fabricEnabled]
   */
  override fun createReactActivityDelegate(): ReactActivityDelegate =
      DefaultReactActivityDelegate(this, mainComponentName, fabricEnabled)
}
