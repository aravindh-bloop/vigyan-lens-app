package `in`.synacle.vigyanlens

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import dagger.hilt.android.AndroidEntryPoint
import `in`.synacle.vigyanlens.navigation.VigyanLensNavHost

/** Single activity; every screen is a Compose destination in [VigyanLensNavHost]. */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent { VigyanLensNavHost() }
  }
}
