package com.reianix.reianix_local.data.settings

enum class ReiAnixPalette(val key: String) {
    DEFAULT("default"),
    WHITE("white"),
    CRIMSON("crimson"),
    OCEAN("ocean"),
    VIOLET("violet"),
    EMERALD("emerald"),
    AMBER("amber"),
    ROSE("rose"),
    DANDELION_YELLOW("dandelion_yellow"),
    DARK_GREEN("dark_green"),
    MAROON("maroon"),
    NAVY_BLUE("navy_blue"),
    GREY("grey"),
    BROWN("brown"),
    PERIWINKLE("periwinkle"),
    TURQUOISE("turquoise"),
    APPLE_GREEN("apple_green"),
    LAVENDER("lavender");

    companion object {
        fun fromKey(key: String?): ReiAnixPalette = entries.firstOrNull { it.key == key } ?: DEFAULT
    }
}
