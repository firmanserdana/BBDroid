package dev.example.bbdroid.ui

import android.app.Activity
import android.content.Intent
import android.os.Bundle

/** Receives the browser redirect after Microsoft sign-in and passes it to [HomeActivity], which finishes the sign-in. */
class OAuthRedirectActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        intent?.data?.let { uri ->
            startActivity(
                Intent(this, HomeActivity::class.java).setAction(ACTION).setData(uri)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            )
        }
        finish()
    }

    companion object { const val ACTION = "dev.example.bbdroid.MICROSOFT_SIGNED_IN" }
}
