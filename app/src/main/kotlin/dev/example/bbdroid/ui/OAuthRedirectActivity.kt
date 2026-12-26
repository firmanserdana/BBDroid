package dev.example.bbdroid.ui

import android.app.Activity
import android.os.Bundle

/** Receives the browser redirect after Microsoft sign-in and passes it to [HomeActivity], which finishes the sign-in. */
class OAuthRedirectActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        intent?.data?.let { uri ->
            startActivity(HomeActivity.microsoftIntent(this, uri))
        }
        finish()
    }
}
