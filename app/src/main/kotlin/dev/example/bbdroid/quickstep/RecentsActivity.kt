package dev.example.bbdroid.quickstep

import android.app.Activity
import android.content.Intent
import android.os.Bundle

/**
 * The system's recents component on priv-app installs (`config_recentsComponentName` in rom/privapp/recents-overlay).
 * Android grants the recents permissions to its package and treats the named activity as a "recents" screen, so it must
 * not be HomeActivity itself: that gave two copies of the home screen. Active Frames are the recents list, so if the
 * system ever opens this, it just goes Home.
 */
class RecentsActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startActivity(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage(packageName)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        finish()
    }
}
