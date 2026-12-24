package dev.example.bbdroid.domain

/**
 * BB10 home strip: [Hub] [Active Frames] [Apps 1..n]. Page indices in one place.
 */
object HomePages {
    const val HUB = 0
    const val FRAMES = 1
    const val FIRST_APPS = 2

    fun count(appPages: Int): Int = FIRST_APPS + appPages.coerceAtLeast(1)

    /** Where Home lands: Frames if any frames are open, else the first app page (BB10 behaviour). */
    fun landing(frameCount: Int): Int = if (frameCount > 0) FRAMES else FIRST_APPS

    /** Target page for a swipe-up gesture when no overlay is open. */
    fun swipeUpTarget(currentPage: Int, hasFrames: Boolean, swipeUpToApps: Boolean): Int =
        if (swipeUpToApps && currentPage == FRAMES) FIRST_APPS else landing(if (hasFrames) 1 else 0)
}
