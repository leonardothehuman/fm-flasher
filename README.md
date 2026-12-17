# Flash Masta for Android

An app for Neo Geo Pocket and Neo Geo Pocket Color. It requires Android 11 or later, USB Host, and a USB data cable or OTG adapter. The USB filter recognizes the Neo Geo USB Flash Masta (`20A0:4256`) and Neo Geo Link Masta (`20A0:4178`).

## Getting started

1. Connect the USB device and grant access on Android. Tap the circular arrow in the top bar to repeat detection if needed.
2. Check the firmware version, number of slots, and capacities under **Cartridge Info**. A 16 Mib slot holds 2 MiB.
3. Before flashing for the first time, use **Backup Entire Cartridge**. Under **Verify Entire Cartridge**, select the resulting file to compare it with the cartridge.
4. Open **Cartridge Info** and select the desired slot. Use **Flash Game Data**, or open the side panel using the three-line icon and tap **Flash ROM**. Choose an uncompressed ROM. Check the affected slots and installed games in the confirmation dialog. If the file is too large for the selected slot, the app offers to write it starting with the first chip. Cancel if you want to keep any of the listed games.
5. Keep the app open and the USB cable connected until the final message appears. The screen stays on during reading, writing, and verification while the app is visible. Each sector is read back and compared after writing. To verify again, use **Verify Game Data** with the same ROM.

**Cancel** finishes the current sector. It does not undo sectors that have already been written. If the operation is interrupted, the game may be incomplete. A ROM backup contains the data from all selected sectors, including saves stored in those sectors.

## ROMs and saves

- The Android file picker opens binary ROMs, including `.ngp`, `.ngc`, and `.ngpc`. Verification compares the bytes in the file. Flashing erases only the sectors covered by the ROM and fills the remainder of the last sector with `FF`.
- The suggested backup filename comes from the catalog or the game's internal title. The extension is `.ngc` for Neo Geo Pocket Color, `.ngp` for Neo Geo Pocket, and `.ngf` for saves. If the entire cartridge contains two independent games, the filename includes both titles and uses the extension of the first identified game. You can edit the filename before saving.
- As in the desktop app, **Backup Save Data** is available for official cartridges with unprotected sectors. Flash Masta does not indicate which sectors contain save data. Use a ROM backup to preserve everything.
- **Restore Save Data** and **Verify Save Data** use NGF version `0x53`. Check that the save matches the game and destination. The format does not identify the game. Restoring preserves bytes outside the NGF ranges and rejects protected sectors.
- ROM flashing is disabled for official cartridges. The catalog may show **Unknown** for games without a match. The internal title appears under **Cartridge Name** when readable.
- The integrated Flash Masta is identified through USB. With the external Link Masta, the app recognizes cartridge signatures `0x83` and `0x85`. The programming mode is selected per chip.
- Starting with version 1.2, ROM flashing on Flash Masta begins at `0x0` of the selected chip, even when the chip reports protection, as in the desktop app's `restore_cartridge_game_data`. For flagged sectors, the app checks that all bytes are `FF` after erasure. If this check fails, the operation stops before programming that sector. Earlier sectors may already have been changed.

## Development

The app uses the `WAKE_LOCK` permission to keep the CPU active while reading a file and transferring data. The lock is released at the end of each stage, including on cancellation or error. A 30-minute safety limit applies to the CPU lock for each stage. Automatic cartridge detection does not acquire the lock.

Open this folder in Android Studio with SDK 37, or use the wrapper in PowerShell.

```powershell
.\gradlew.bat assembleDebug testDebugUnitTest lintDebug
```

The installable file is at `app/build/outputs/apk/debug/app-debug.apk`. The JVM tests in `CartridgeTest.kt` simulate USB packets, chips, and sectors. The Compose tests in `CartridgePanelTest.kt` use simulated data and can be run with `connectedDebugAndroidTest` on a test device. Simulated tests do not establish electrical or firmware compatibility.

## Origin

A Kotlin and Jetpack Compose port of Flash Masta by 7400 Circuits. The protocol and layouts follow `../desktop/src/linkmasta`, `../desktop/src/cartridge`, and `../desktop/src/ui/qt`. The original project's GPLv3 license is available in [LICENSE.txt](app/src/main/assets/LICENSE.txt).

The local [games.tsv](app/src/main/assets/games.tsv) catalog uses bytes 28 through 35 in hexadecimal, file size in bytes, and title from `../desktop/tools/ngpgames.xml`. When the ID and version match an entry in `ngpcartinfo.xml`, the size is the cartridge capacity. Otherwise, it is the cataloged file size. The first matching header takes precedence.
