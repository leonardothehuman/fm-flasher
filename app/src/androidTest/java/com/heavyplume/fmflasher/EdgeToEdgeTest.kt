package com.heavyplume.fmflasher

import android.graphics.Rect
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.graphics.Insets
import androidx.core.view.DisplayCutoutCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class EdgeToEdgeTest {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()

    @Test fun barsAndCutoutInsetTheContentOnceAndKeepTheDrawerUsable() {
        ui.runOnUiThread { configureEdgeToEdge(ui.activity.window) }
        ui.setContent {
            FlashMastaTheme {
                CartridgeScaffold(null, ALL, false, {}, {}) {
                    Box(Modifier.fillMaxSize().testTag("content")) {
                        Text("Last cartridge action", Modifier.align(Alignment.BottomEnd))
                    }
                }
            }
        }
        applyInsets(WindowInsetsCompat.Builder().build())
        val content = ui.onNodeWithTag("content")
        val contentWithoutInsets = content.fetchSemanticsNode().boundsInRoot
        val menu = ui.onNodeWithContentDescription("Open cartridge menu")
        val menuWithoutInsets = menu.fetchSemanticsNode().boundsInRoot
        val navigationType = WindowInsetsCompat.Type.navigationBars()
        val baseInsets = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, 32, 0, 0))
            .setDisplayCutout(DisplayCutoutCompat(Rect(48, 0, 0, 0), listOf(Rect(0, 0, 48, 90))))

        for ((right, bottom) in listOf(0 to 24, 40 to 0)) {
            applyInsets(baseInsets.setInsets(navigationType, Insets.of(0, 0, right, bottom)).build())
            val root = ui.onRoot().fetchSemanticsNode().boundsInRoot
            val safeContent = content.fetchSemanticsNode().boundsInRoot
            val menuBounds = menu.fetchSemanticsNode().boundsInRoot
            assertEquals(root.left + 48, safeContent.left, 1f)
            assertEquals(root.right - right, safeContent.right, 1f)
            assertEquals(root.bottom - bottom, safeContent.bottom, 1f)
            assertEquals(contentWithoutInsets.top + 32, safeContent.top, 1f)
            assertEquals(menuWithoutInsets.left + 48, menuBounds.left, 1f)
            assertEquals(menuWithoutInsets.top + 32, menuBounds.top, 1f)
            ui.onNodeWithText("Last cartridge action").assertIsDisplayed()
        }

        menu.performClick()
        val heading = ui.onNodeWithText("Cartridge")
        heading.assertIsDisplayed()
        val headingBounds = heading.fetchSemanticsNode().boundsInRoot
        assertTrue(headingBounds.left >= 48f && headingBounds.top >= 32f)
        ui.onNodeWithText("About & license").performScrollTo().performClick()
        ui.onNodeWithText("Read full license").assertIsDisplayed().performClick()
        ui.onNodeWithText("Back").assertIsDisplayed().performClick()
        ui.onNodeWithText("Close").assertIsDisplayed().performClick()
    }

    private fun applyInsets(insets: WindowInsetsCompat) {
        ui.runOnIdle {
            val content = ui.activity.findViewById<android.view.View>(android.R.id.content)
            ViewCompat.dispatchApplyWindowInsets(content, insets)
        }
    }
}
