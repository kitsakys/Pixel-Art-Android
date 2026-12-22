package com.example.pixelart

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.example.pixelart.audio.PixelSoundEngine
import com.example.pixelart.ui.main.MainScreen
import com.example.pixelart.ui.theme.PixelArtTheme

class MainActivity : ComponentActivity() {
  override fun onResume() {
    super.onResume()
    PixelSoundEngine.setAppForeground(true)
  }

  override fun onPause() {
    PixelSoundEngine.setAppForeground(false)
    super.onPause()
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    PixelSoundEngine.init(this)

    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.light(
        android.graphics.Color.TRANSPARENT,
        android.graphics.Color.TRANSPARENT
      )
    )
    setContent {
      val currentDensity = LocalDensity.current
      val clampedDensity = Density(
        density = currentDensity.density,
        fontScale = currentDensity.fontScale.coerceIn(0.85f, 1.15f)
      )
      CompositionLocalProvider(LocalDensity provides clampedDensity) {
        PixelArtTheme {
          Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            MainScreen()
          }
        }
      }
    }
  }
}
