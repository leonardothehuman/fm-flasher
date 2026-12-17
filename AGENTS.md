# Working on FM Flasher

## Scope

This directory is the root of the public Android repository. Build and test from here. The original desktop implementation is available in [Flash-Masta-Desktop](https://github.com/TheFlav/Flash-Masta-Desktop), and is useful when checking protocol behavior. The Android build must work without a desktop checkout.

Use Kotlin and Compose for the app. Keep the package `com.heavyplume.fmflasher`, existing USB identifiers, file formats, and read/write behavior stable unless the task explicitly changes them.

## Where to work

- `Cartridge.kt` defines flash geometry, file naming, ROM and save formats, and the rules for writing a cartridge.
- `LinkMasta.kt` implements the device protocol. `UsbPort.kt` handles Android USB access.
- `FlashViewModel.kt` owns selection, transfer state, cancellation, and wake locks.
- `MainActivity.kt` and `DesktopWindow.kt` contain the activity and Compose interface. Put new user-facing strings in Android resources.
- `PRIVACY_POLICY.md` is packaged into the app. Keep the public HTML in `google-play/privacy/` in sync when the policy changes. Store-listing and submission material lives in `google-play/`.

## Changes and verification

- Read the relevant code and tests before editing. Keep changes focused and preserve release and upstream attribution.
- For changes to flashing, verify target selection, validation before erasure, read-back, and how errors or cancellation affect the current sector. Use synthetic data and the existing fake USB port for automated checks. Use a test cartridge with a confirmed backup for physical write tests.
- Run `./gradlew assembleDebug testDebugUnitTest lintDebug` on Unix, or `.\gradlew.bat assembleDebug testDebugUnitTest lintDebug` on Windows. Run `connectedDebugAndroidTest` for UI changes when a device or emulator is available. Report exactly what ran and distinguish simulated results from physical hardware tests.
- Keep local SDK paths, signing material, ROMs, personal saves, and identifying USB logs out of the repository. Publishing on GitHub or Play Console requires an explicit request.
- Treat AI-generated code and claims as drafts. Verify device protocol changes against source or fixtures, verify dependencies against their documentation, and state unresolved assumptions in the pull request. Follow [CONTRIBUTING.md](CONTRIBUTING.md) when preparing a change for review.
