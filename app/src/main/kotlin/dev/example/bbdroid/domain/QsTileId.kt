package dev.example.bbdroid.domain

/** Available tiles in the pull-down Quick Settings panel (Settings > Quick Settings). */
enum class QsTileId(val id: String, val label: String) {
    WIFI("wifi", "Wi-Fi"),
    BLUETOOTH("bluetooth", "Bluetooth"),
    AIRPLANE("airplane", "Airplane"),
    FLASHLIGHT("flashlight", "Flashlight"),
    ROTATION("rotation", "Rotation"),
    DND("dnd", "Do not disturb"),
    VOLUME("volume", "Volume"),
    SETTINGS("settings", "Settings"),
    HOTSPOT("hotspot", "Hotspot"),
    DISPLAY("display", "Display"),
    BATTERY("battery", "Battery"),
    ;

    companion object {
        val DEFAULT_ORDER: List<QsTileId> = listOf(
            WIFI, BLUETOOTH, AIRPLANE, FLASHLIGHT,
            ROTATION, DND, VOLUME, SETTINGS,
        )

        fun fromId(id: String): QsTileId? = entries.firstOrNull { it.id == id }

        fun parseOrder(raw: String?): List<QsTileId> {
            if (raw.isNullOrBlank()) return DEFAULT_ORDER
            val parsed = raw.split(',')
                .mapNotNull { fromId(it.trim()) }
                .distinct()
            return parsed.ifEmpty { DEFAULT_ORDER }
        }

        fun serialize(tiles: List<QsTileId>): String = tiles.joinToString(",") { it.id }

        fun move(tiles: List<QsTileId>, id: QsTileId, delta: Int): List<QsTileId> {
            val idx = tiles.indexOf(id)
            if (idx < 0) return tiles
            val target = (idx + delta).coerceIn(0, tiles.lastIndex)
            if (target == idx) return tiles
            return tiles.toMutableList().apply {
                removeAt(idx)
                add(target, id)
            }
        }
    }
}
