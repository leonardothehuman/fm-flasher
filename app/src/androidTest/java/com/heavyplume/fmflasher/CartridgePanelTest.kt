package com.heavyplume.fmflasher

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class CartridgePanelTest {
    @get:Rule val ui = createComposeRule()

    private fun chip(index: Int) = Chip(
        0x98, 0x2f, 0x85, layout(index, 0x2f), "", "TEST", Game("Game ${index + 1}", 2097152), isColor = true
    )

    @Test fun refreshAndDrawerUseTheSameCartridgeActions() {
        val cart = Cartridge(listOf(chip(0), chip(1)), true)
        var refreshed = false
        var action: Action? = null
        ui.setContent {
            FlashMastaTheme {
                CartridgeScaffold(cart, 1, false, { refreshed = true }, { action = it }) {}
            }
        }
        ui.onNodeWithText("FM Flasher").assertIsDisplayed()
        ui.onNodeWithContentDescription("Refresh").performClick()
        ui.runOnIdle { assertEquals(true, refreshed) }
        ui.onNodeWithContentDescription("Open cartridge menu").performClick()
        ui.onNodeWithText("Slot 2").assertIsDisplayed()
        for (entry in Action.entries) {
            val item = ui.onNodeWithText(entry.label)
            if (entry == Action.BACKUP_SAVE) item.assertIsNotEnabled() else item.assertIsEnabled()
        }
        ui.onNodeWithText("Flash ROM").performScrollTo().performClick()
        ui.runOnIdle { assertEquals(Action.FLASH, action) }
        ui.onNodeWithText("Flash ROM").assertIsNotDisplayed()
    }

    @Test fun drawerDisablesActionsWhenDisconnected() {
        ui.setContent {
            FlashMastaTheme {
                CartridgeScaffold(null, ALL, false, {}, {}) {}
            }
        }
        ui.onNodeWithContentDescription("Open cartridge menu").performClick()
        for (entry in Action.entries) ui.onNodeWithText(entry.label).assertIsNotEnabled()
    }

    @Test fun privacyPolicyIsAvailableWithoutUsb() {
        ui.setContent {
            FlashMastaTheme {
                CartridgeScaffold(null, ALL, false, {}, {}) {}
            }
        }
        ui.onNodeWithContentDescription("Open cartridge menu").performClick()
        ui.onNodeWithText("Privacy policy").performScrollTo().performClick()
        ui.onNodeWithText("Information the app handles").assertIsDisplayed()
        ui.onNodeWithText("Close").performClick()
        ui.onNodeWithText("Information the app handles").assertDoesNotExist()
    }

    @Test fun bundledLicenseIsAvailableWithoutUsb() {
        ui.setContent {
            FlashMastaTheme {
                CartridgeScaffold(null, ALL, false, {}, {}) {}
            }
        }
        ui.onNodeWithContentDescription("Open cartridge menu").performClick()
        ui.onNodeWithText("About & license").performScrollTo().performClick()
        ui.onNodeWithText("Read full license").performClick()
        ui.onNodeWithText("GNU General Public License v3").assertIsDisplayed()
        ui.onNodeWithText("Version 3, 29 June 2007", substring = true).assertIsDisplayed()
        ui.onNodeWithText("Back").performClick()
        ui.onNodeWithText("Close").performClick()
        ui.onNodeWithText("Read full license").assertDoesNotExist()
    }

    @Test fun selectSecondSlotAndRequestFlash() {
        val cart = Cartridge(listOf(chip(0), chip(1)), true)
        val slot = mutableIntStateOf(ALL)
        var request: Pair<Int, Action>? = null
        ui.setContent {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                CartridgePanel(cart, true, slot.intValue, { slot.intValue = it }) {
                    request = slot.intValue to it
                }
            }
        }
        ui.onNodeWithText("32 Mib").assertExists()
        ui.onNodeWithText("Backup Save Data").assertIsNotEnabled()
        ui.onNodeWithText("Cartridge Info").performClick()
        ui.onNodeWithText("Slot 2 - Game 2").performClick()
        ui.onNodeWithText("Flash Game Data").performScrollTo().performClick()
        ui.runOnIdle { assertEquals(1 to Action.FLASH, request) }
    }

    @Test fun officialCartridgeDisablesRomWrites() {
        val cart = Cartridge(listOf(chip(0).copy(factory = 0)), false)
        ui.setContent {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                CartridgePanel(cart, false, ALL, {}, {})
            }
        }
        ui.onNodeWithText("Flash Entire Cartridge").assertIsNotEnabled()
        ui.onNodeWithText("Backup Save Data").assertIsEnabled()
        ui.onNodeWithText("Cartridge Info").assertDoesNotExist()
    }
}
