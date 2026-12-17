package com.leonardothehuman.flashmasta_flasher

import android.os.PowerManager
import android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class TransferPowerTest {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()

    @Test fun screenStaysOnOnlyWhileTransferIsActive() {
        val busy = mutableStateOf(false)
        val window = ui.activity.window
        fun keepsScreenOn() = window.attributes.flags and FLAG_KEEP_SCREEN_ON != 0

        ui.setContent { if (busy.value) KeepScreenOn(window) }
        ui.runOnIdle {
            assertFalse(keepsScreenOn())
            busy.value = true
        }
        ui.runOnIdle {
            assertTrue(keepsScreenOn())
            busy.value = false
        }
        ui.runOnIdle { assertFalse(keepsScreenOn()) }
    }

    private fun transferLock() = ui.activity.getSystemService(PowerManager::class.java)
        .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "FlashMasta:TransferTest")

    @Test fun releasesLockAfterSuccess() {
        val lock = transferLock()
        val result = runBlocking {
            lock.duringTransfer {
                assertTrue(lock.isHeld)
                42
            }
        }
        assertEquals(42, result)
        assertFalse(lock.isHeld)
    }

    @Test fun releasesLockOnUsbErrorAndCancellation() {
        val lock = transferLock()
        for (failure in listOf(IOException("USB disconnected"), CancellationException("Cancelled"))) {
            assertThrows(failure.javaClass) {
                runBlocking {
                    lock.duringTransfer {
                        assertTrue(lock.isHeld)
                        throw failure
                    }
                }
            }
            assertFalse(lock.isHeld)
        }
    }
}
