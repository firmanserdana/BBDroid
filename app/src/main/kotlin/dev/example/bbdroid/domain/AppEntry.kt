package dev.example.bbdroid.domain

/**
 * A launchable activity. Plain data (no Android types) so it can be unit tested.
 * [userSerial] identifies the profile (personal / work) via UserManager serial numbers.
 */
data class AppEntry(
    val label: String,
    val packageName: String,
    val activityName: String,
    val userSerial: Long,
) {
    val key: String get() = "$packageName/$activityName#$userSerial"
}
