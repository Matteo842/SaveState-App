package com.savestate.app.data.model

/**
 * Represents a game profile in SaveState
 * Matches the structure from the desktop application
 */
data class GameProfile(
    val id: String,
    val name: String,
    val emulator: String,
    val savePath: String,           // URI (SAF) or file path (protected folder) to save folder
    val parentPath: String? = null, // URI/path to parent folder - for restore
    val backupCount: Int = 0,
    val lastBackup: String? = null, // Format: "DD/MM/YYYY HH:mm"
    val isFavorite: Boolean = false,
    val iconResId: Int? = null,
    val gameFilePrefix: String? = null, // Base ROM name for file-level filtering (RetroArch)
    /**
     * When true, savePath is a file path in a protected folder, reached through ProtectedAccess
     * (Shizuku, Shevery or root). The name is older than Shizuku support and is kept because
     * it is written in profiles.json.
     */
    val requiresRoot: Boolean = false,
    /** Of which game the folder is, for the emulators that only give it a number (NumberedFolders). */
    val saveOwner: String? = null
) {
    /**
     * True when both profiles save the same files. The folder alone is not enough: many
     * emulators keep all the games in one folder, and only [gameFilePrefix] is different.
     */
    fun savesTheSameAs(other: GameProfile): Boolean =
        emulator == other.emulator && savePath == other.savePath && gameFilePrefix == other.gameFilePrefix
}

/**
 * Supported emulators for Android
 * Based on desktop app's emulator list, adapted for mobile
 */
enum class Emulator(val displayName: String) {
    RETROARCH("RetroArch"),
    DOLPHIN("Dolphin"),
    DUCKSTATION("DuckStation"),
    PPSSPP("PPSSPP"),
    CITRA("Citra"),
    AZAHAR("Azahar"),
    DRASTIC("DraStic"),
    MELONDS("melonDS"),
    WATERMELONDS("WatermelonDS"),
    FLYCAST("Flycast"),
    MGBA("mGBA"),
    LEMUROID("Lemuroid"),
    M64PLUS_FZ("M64Plus FZ"),
    PIZZA_BOY("Pizza Boy"),
    AETHERSX2("AetherSX2"),
    NETHERSX2("NetherSX2"),
    ARMSX2("ARMSX2"),
    APS3E("aPS3e"),
    ARMSX3("ARMSX3"),
    VITA3K("Vita3K"),
    SKYLINE("Skyline"),
    YUZU("Yuzu"),
    CITRON("Citron"),
    EDEN("Eden"),
    CEMU("Cemu"),
    KENJI_NX("Kenji-NX"),
    PEANUTS_NATIVE("Peanuts Native"),
    BANANA_NATIVE("Banana Native"),
    XENDROID("XenDroid"),
    AX360E("aX360e"),
    SNES9X_EX("Snes9x EX+"),
    GBA_EMU("GBA.emu"),
    GBC_EMU("GBC.emu"),
    NES_EMU("NES.emu"),
    MD_EMU("MD.emu"),
    PCE_EMU("PCE.emu"),
    SATURN_EMU("Saturn.emu"),
    NEO_EMU("NEO.emu"),
    NGP_EMU("NGP.emu"),
    SWAN_EMU("Swan.emu"),
    LYNX_EMU("Lynx.emu"),
    A2600_EMU("2600.emu"),
    MSX_EMU("MSX.emu"),
    C64_EMU("C64.emu"),
    OTHER("Other")
}
