package ir.sofrehyar.app

import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.activity.ComponentActivity
import dagger.hilt.android.AndroidEntryPoint

/** Placeholder until the Compose screens from the phase 2 design are built. */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(
            TextView(this).apply {
                text = getString(R.string.phase3_placeholder)
                textDirection = View.TEXT_DIRECTION_RTL
                setPadding(48, 96, 48, 48)
                textSize = 18f
            },
        )
    }
}
