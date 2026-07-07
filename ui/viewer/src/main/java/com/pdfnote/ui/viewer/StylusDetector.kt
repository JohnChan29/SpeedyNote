package com.pdfnote.ui.viewer

import android.content.Context
import android.hardware.input.InputManager
import android.os.Build
import android.view.InputDevice
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Composable
fun StylusStatusBar(
    isStylusConnected: Boolean,
    currentTool: com.pdfnote.annotations.ToolType,
    capabilities: StylusCapabilities = StylusCapabilities(),
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = isStylusConnected,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
    ) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f),
            modifier = Modifier.animateContentSize()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.Edit, contentDescription = null,
                    modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = buildString {
                        append(when (currentTool) {
                            com.pdfnote.annotations.ToolType.PEN -> "画笔"
                            com.pdfnote.annotations.ToolType.HIGHLIGHTER -> "高亮"
                            com.pdfnote.annotations.ToolType.ERASER -> "橡皮擦"
                            com.pdfnote.annotations.ToolType.TEXT -> "文本"
                            com.pdfnote.annotations.ToolType.SHAPE -> "形状"
                            com.pdfnote.annotations.ToolType.STICKY_NOTE -> "便签"
                            com.pdfnote.annotations.ToolType.SELECT -> "选择"
                        })
                        when {
                            capabilities.isXiaomiFocus -> append(" · 焦点触控笔 · ↑↓切换 · 激光隐藏")
                            capabilities.isXiaomiDevice -> append(" · 小米触控笔")
                            else -> append(" · 触控笔")
                        }
                        if (capabilities.hasPressure) append(" · ${capabilities.maxPressure}级压感")
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }
}

@Composable
fun rememberStylusState(): StylusState {
    val context = LocalContext.current
    var isStylusConnected by remember { mutableStateOf(false) }
    var hasPressureSupport by remember { mutableStateOf(false) }
    var capabilities by remember { mutableStateOf(StylusCapabilities()) }

    LaunchedEffect(Unit) {
        val inputManager = context.getSystemService(Context.INPUT_SERVICE) as? InputManager
        inputManager?.inputDeviceIds?.forEach { deviceId ->
            val device = inputManager.getInputDevice(deviceId)
            if (device != null && isStylusDevice(device)) {
                isStylusConnected = true
                hasPressureSupport = device.supportsSource(InputDevice.SOURCE_STYLUS)
                capabilities = getDeviceCapabilities(device)
            }
        }
    }

    DisposableEffect(Unit) {
        val listener = object : InputManager.InputDeviceListener {
            override fun onInputDeviceAdded(deviceId: Int) {
                val device = (context.getSystemService(Context.INPUT_SERVICE) as? InputManager)
                    ?.getInputDevice(deviceId)
                if (device != null && isStylusDevice(device)) {
                    isStylusConnected = true
                    hasPressureSupport = device.supportsSource(InputDevice.SOURCE_STYLUS)
                    capabilities = getDeviceCapabilities(device)
                }
            }

            override fun onInputDeviceRemoved(deviceId: Int) {
                val device = (context.getSystemService(Context.INPUT_SERVICE) as? InputManager)
                    ?.getInputDevice(deviceId)
                if (device != null && isStylusDevice(device)) {
                    isStylusConnected = false
                    hasPressureSupport = false
                    capabilities = StylusCapabilities()
                }
            }

            override fun onInputDeviceChanged(deviceId: Int) {}
        }

        val inputManager = context.getSystemService(Context.INPUT_SERVICE) as? InputManager
        inputManager?.registerInputDeviceListener(listener, null)

        onDispose {
            inputManager?.unregisterInputDeviceListener(listener)
        }
    }

    return StylusState(isStylusConnected, hasPressureSupport, capabilities)
}

data class StylusState(
    val isConnected: Boolean,
    val hasPressureSupport: Boolean,
    val capabilities: StylusCapabilities = StylusCapabilities()
)

private fun isStylusDevice(device: InputDevice): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
        if (device.supportsSource(InputDevice.SOURCE_STYLUS)) return true
        if (device.supportsSource(InputDevice.SOURCE_TOUCHSCREEN) && device.isExternal) {
            val name = device.name.lowercase()
            if (name.contains("xiaomi") && (name.contains("pen") || name.contains("stylus") || name.contains("focus"))) return true
        }
    }

    val name = device.name.lowercase()
    return name.contains("stylus") || name.contains("pen") ||
            name.contains("s-pen") || name.contains("apple pencil") ||
            name.contains("wacom") || name.contains("huion") ||
            name.contains("xiaomi") || name.contains("mi pen") ||
            name.contains("小米") || name.contains("触控笔") ||
            name.contains("smart pen") || name.contains("bluetooth stylus") ||
            name.contains("microsoft pen") || name.contains("surface pen") ||
            name.contains("hp pen") || name.contains("lenovo pen") ||
            name.contains("oppo pen") || name.contains("vivo pen") ||
            name.contains("huawei pen") || name.contains("matepen") ||
            name.contains("focus pen") || name.contains("焦点")
}

fun getDeviceCapabilities(device: InputDevice): StylusCapabilities {
    val name = device.name.lowercase()
    val isXiaomi = name.contains("xiaomi") || name.contains("mi") || name.contains("小米")
    val isFocus = name.contains("focus") || name.contains("焦点")

    val hasButtonPrimary = device.isMotionInRange(MotionEvent.BUTTON_STYLUS_PRIMARY)
    val hasButtonSecondary = device.isMotionInRange(MotionEvent.BUTTON_STYLUS_SECONDARY)
    val hasButtonEraser = device.isMotionInRange(MotionEvent.BUTTON_STYLUS_ERASER)

    return StylusCapabilities(
        hasPressure = device.motionRanges.any { it.axis == MotionEvent.AXIS_PRESSURE },
        hasTilt = device.motionRanges.any { it.axis == MotionEvent.AXIS_TILT_X || it.axis == MotionEvent.AXIS_TILT_Y },
        hasButtonPrimary = hasButtonPrimary,
        hasButtonSecondary = hasButtonSecondary,
        hasButtonEraser = hasButtonEraser,
        hasLaserButton = hasButtonEraser || isFocus,
        maxPressure = if (isXiaomi) 4096 else 2048,
        isXiaomiDevice = isXiaomi,
        isXiaomiFocus = isFocus,
        deviceName = device.name
    )
}

data class StylusCapabilities(
    val hasPressure: Boolean = false,
    val hasTilt: Boolean = false,
    val hasButtonPrimary: Boolean = false,
    val hasButtonSecondary: Boolean = false,
    val hasButtonEraser: Boolean = false,
    val hasLaserButton: Boolean = false,
    val maxPressure: Int = 2048,
    val isXiaomiDevice: Boolean = false,
    val isXiaomiFocus: Boolean = false,
    val deviceName: String = ""
)
