package com.checkyoursenior.guardian.model.power

enum class OemBatteryKiller(
    val manufacturers: Set<String>,
) {
    XIAOMI(setOf("xiaomi", "redmi", "poco")),

    HUAWEI(setOf("huawei", "honor")),

    SAMSUNG(setOf("samsung")),

    OPPO(setOf("oppo", "oneplus", "realme")),

    VIVO(setOf("vivo")),

    NONE(emptySet()),

    ;

    companion object {
        fun forManufacturer(manufacturer: String): OemBatteryKiller {
            val normalised = manufacturer.trim().lowercase()
            return entries.firstOrNull { normalised in it.manufacturers } ?: NONE
        }
    }
}
