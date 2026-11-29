package com.reianix.reianix_local.data.settings

enum class ReiAnixPalette(val key: String) {
    DEFAULT("default"),
    WHITE("white"),
    CRIMSON("crimson"),
    OCEAN("ocean"),
    VIOLET("violet"),
    EMERALD("emerald"),
    AMBER("amber"),
    ROSE("rose");

    companion object {
        fun fromKey(key: String?): ReiAnixPalette = entries.firstOrNull { it.key == key } ?: DEFAULT
    }
}
