package dev.example.bbdroid.domain

/** Hub filter buckets. */
enum class HubKind { MESSAGES, MAIL, OTHER;
    companion object {
        /** Classify from the notification category / style (strings so this stays Android-free). */
        fun classify(category: String?, isMessagingStyle: Boolean): HubKind = when {
            isMessagingStyle || category == "msg" || category == "call" -> MESSAGES
            category == "email" -> MAIL
            else -> OTHER
        }
    }
}
