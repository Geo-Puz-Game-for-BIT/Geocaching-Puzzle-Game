package com.bitse.geotreasure.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat
import androidx.compose.runtime.remember
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.bitse.geotreasure.core.ui.theme.AppFontStore
import com.bitse.geotreasure.core.ui.theme.GeoTreasureTheme
import com.bitse.geotreasure.navigation.GeoTreasureNavHost

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContent {
            val fontStore = remember { AppFontStore(this@MainActivity) }
            val fontKey by fontStore.selectedKey.collectAsState()
            GeoTreasureTheme(fontOptionKey = fontKey) {
                GeoTreasureNavHost()
            }
        }
    }
}
