package moe.cloudy.android.ui.theme

/** Light, dark, or following the system, as the desktop 外观 setting offers. */
enum class Appearance(val id: String) {
    LIGHT("light"),
    DARK("dark"),
    SYSTEM("system");

    companion object {
        fun fromString(value: String?): Appearance =
            entries.firstOrNull { it.id == value } ?: SYSTEM
    }
}

/** The theme colors of the 主题色 row. [SYSTEM] follows Material You on Android 12+. */
enum class Accent(val id: String, val color: Long) {
    CLOUDY("cloudy", 0xFFE0606A),
    BLUE("blue", 0xFF3B82F6),
    GREEN("green", 0xFF22C55E),
    PURPLE("purple", 0xFF8B5CF6),
    ORANGE("orange", 0xFFF97316),
    SYSTEM("system", 0L);

    companion object {
        fun fromString(value: String?): Accent =
            entries.firstOrNull { it.id == value } ?: CLOUDY
    }
}
