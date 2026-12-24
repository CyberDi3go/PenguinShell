// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.system

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** The flash as a torch. Android asks for no permission and the camera itself is never opened. */
internal object Torch {
    /** The new state, or null if this phone has no torch or another app is using the camera. */
    suspend fun toggle(context: Context): Boolean? = withContext(Dispatchers.Default) {
        val cameras = context.getSystemService(CameraManager::class.java) ?: return@withContext null
        try {
            val flashes = cameras.cameraIdList.filter {
                cameras.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
            val id = flashes.firstOrNull {
                cameras.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            } ?: flashes.firstOrNull() ?: return@withContext null
            // The torch may have been lit from the system panel. Ask first and keep no listener.
            val state = CompletableDeferred<Boolean?>()
            val callback = object : CameraManager.TorchCallback() {
                override fun onTorchModeChanged(camera: String, enabled: Boolean) {
                    if (camera == id) state.complete(enabled)
                }
                override fun onTorchModeUnavailable(camera: String) {
                    if (camera == id) state.complete(null)
                }
            }
            cameras.registerTorchCallback(callback, Handler(Looper.getMainLooper()))
            val lit = try {
                withTimeoutOrNull(800) { state.await() }
            } finally {
                cameras.unregisterTorchCallback(callback)
            } ?: return@withContext null
            cameras.setTorchMode(id, !lit)
            !lit
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
    }
}
