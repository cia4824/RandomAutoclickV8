package com.randomautoclicker

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.PointF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.provider.OpenableColumns
import android.provider.Settings
import android.text.InputFilter
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

object ClickerPreferences {
    private const val PREFS_NAME = "random_auto_clicker_prefs_v2"
    private const val KEY_APP_MODE = "app_mode"
    private const val KEY_MACRO_STEPS = "macro_steps"
    private const val KEY_MIN_INTERVAL = "min_interval_ms"
    private const val KEY_MAX_INTERVAL = "max_interval_ms"
    private const val KEY_RADIUS = "random_radius_px"
    private const val KEY_MIN_HOLD = "min_hold_ms"
    private const val KEY_MAX_HOLD = "max_hold_ms"
    private const val KEY_RANDOM_ORDER = "random_point_order"
    private const val KEY_STOP_MODE = "stop_mode"
    private const val KEY_START_DELAY = "start_delay_sec"
    private const val KEY_RUN_DURATION = "run_duration_sec"
    private const val KEY_STOP_CYCLES = "stop_cycles"
    private const val KEY_ANTI_DETECT = "anti_detection_enabled"
    private const val KEY_ANTI_INT_JITTER = "anti_detect_interval_jitter_ms"
    private const val KEY_ANTI_RADIUS = "anti_detect_radius_px"
    private const val KEY_ANTI_HOLD_JITTER = "anti_detect_hold_jitter_ms"
    private const val KEY_TRIGGER_ENABLED = "floating_trigger_enabled"
    private const val KEY_TRIGGER_SIZE = "floating_trigger_size_dp"
    private const val KEY_TRIGGER_MODE = "floating_trigger_mode"
    private const val KEY_TRIGGER_LOCKED = "floating_trigger_locked"
    private const val KEY_TRIGGERS_JSON = "floating_triggers_json_v1"
    private const val KEY_BAR_VISIBLE = "floating_bar_visible"
    private const val KEY_BAR_COLLAPSED = "floating_bar_collapsed"
    private const val KEY_RECORD_ON_RUN = "record_on_run_enabled"

    const val APP_MODE_STANDARD = "standard"
    const val APP_MODE_MACRO = "macro"

    const val TRIGGER_MODE_HOLD = "hold"
    const val TRIGGER_MODE_TAP = "tap"
    const val TRIGGER_MODE_TOGGLE = "toggle"

    const val MODE_INFINITE = "infinite"
    const val MODE_DURATION = "duration"
    const val MODE_CYCLES = "cycles"

    const val MIN_INTERVAL_MS = 0L
    const val MIN_HOLD_MS = 10L
    const val MAX_STEPS = 15
    const val MAX_TRIGGERS = 4
    const val MIN_TRIGGER_SIZE_DP = 40
    const val MAX_TRIGGER_SIZE_DP = 130

    const val DEFAULT_APP_MODE = "standard"
    const val DEFAULT_MACRO_STEPS_RAW = "105,105,10,18"
    const val DEFAULT_MIN_INTERVAL = 105L
    const val DEFAULT_MAX_INTERVAL = 105L
    const val DEFAULT_RADIUS = 0f
    const val DEFAULT_MIN_HOLD = 15L
    const val DEFAULT_MAX_HOLD = 15L
    const val DEFAULT_RANDOM_ORDER = false
    const val DEFAULT_STOP_MODE = "infinite"
    const val DEFAULT_START_DELAY = 2L
    const val DEFAULT_RUN_DURATION = 300L
    const val DEFAULT_STOP_CYCLES = 10L
    const val DEFAULT_ANTI_DETECT = true
    const val DEFAULT_ANTI_INT_JITTER = 2L
    const val DEFAULT_ANTI_RADIUS = 3f
    const val DEFAULT_ANTI_HOLD_JITTER = 2L
    const val DEFAULT_TRIGGER_ENABLED = false
    const val DEFAULT_TRIGGER_SIZE = 64
    const val DEFAULT_TRIGGER_MODE = "hold"
    const val DEFAULT_TRIGGER_LOCKED = true
    const val DEFAULT_TRIGGERS_JSON = "[{\"id\":\"trig-1\",\"name\":\"MACRO\",\"enabled\":false,\"sizePx\":64,\"mode\":\"hold\",\"locked\":true,\"macroProfileId\":null}]"
    const val DEFAULT_BAR_VISIBLE = true
    const val DEFAULT_BAR_COLLAPSED = false
    const val DEFAULT_RECORD_ON_RUN = false

    data class NormalizedPoint(
        val x: Float,
        val y: Float
    ) {
        fun clamped(): NormalizedPoint = NormalizedPoint(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f))
    }

    data class TriggerSlot(
        val id: String,
        val name: String,
        val enabled: Boolean,
        val sizeDp: Int,
        val mode: String,
        val locked: Boolean,
        val macroProfileId: String? = null,
        val posX: Int = -1,
        val posY: Int = -1
    ) {
        fun normalized(index: Int): TriggerSlot {
            val safeId = id.trim().ifEmpty { "trig-${index + 1}" }
            val fallbackName = if (index == 0) "MACRO" else "NUT ${index + 1}"
            val safeName = name.trim().ifEmpty { fallbackName }.take(12)
            val safeSize = sizeDp.coerceIn(MIN_TRIGGER_SIZE_DP, MAX_TRIGGER_SIZE_DP)
            val safeMode = when (mode) {
                TRIGGER_MODE_TAP, TRIGGER_MODE_TOGGLE -> mode
                else -> TRIGGER_MODE_HOLD
            }
            val safeProfileId = macroProfileId?.trim()?.takeIf { it.isNotEmpty() }
            return TriggerSlot(safeId, safeName, enabled, safeSize, safeMode, locked, safeProfileId, posX, posY)
        }
    }

    data class MacroStep(
        val minDelayMs: Long,
        val maxDelayMs: Long,
        val minHoldMs: Long,
        val maxHoldMs: Long
    ) {
        fun normalized(): MacroStep {
            val minD = minDelayMs.coerceIn(MIN_INTERVAL_MS, 60000L)
            val maxD = maxDelayMs.coerceIn(minD, 60000L)
            val minH = minHoldMs.coerceIn(MIN_HOLD_MS, 2000L)
            val maxH = maxHoldMs.coerceIn(minH, 2000L)
            return MacroStep(minD, maxD, minH, maxH)
        }
    }

    data class Config(
        val appMode: String,
        val macroSteps: List<MacroStep>,
        val minIntervalMs: Long,
        val maxIntervalMs: Long,
        val radiusPx: Float,
        val minHoldMs: Long,
        val maxHoldMs: Long,
        val randomPointOrder: Boolean,
        val stopMode: String,
        val startDelaySec: Long,
        val runDurationSec: Long,
        val stopCycles: Long,
        val antiDetectionEnabled: Boolean,
        val antiDetectIntervalJitterMs: Long,
        val antiDetectRadiusPx: Float,
        val antiDetectHoldJitterMs: Long,
        val floatingTriggerEnabled: Boolean,
        val floatingTriggerSizeDp: Int,
        val floatingTriggerMode: String,
        val floatingTriggerLocked: Boolean,
        val floatingBarVisible: Boolean,
        val floatingBarCollapsed: Boolean,
        val floatingTriggers: List<TriggerSlot>,
        val recordOnRunEnabled: Boolean
    ) {
        fun isMacroMode(): Boolean = appMode == APP_MODE_MACRO
        fun effectiveRadiusPx(): Float =
            if (antiDetectionEnabled) max(radiusPx, antiDetectRadiusPx) else radiusPx
    }

    fun defaultMacroSteps(): List<MacroStep> = parseMacroSteps(DEFAULT_MACRO_STEPS_RAW)

    fun parseMacroSteps(raw: String): List<MacroStep> {
        val parsed = raw.split(";").mapNotNull { token ->
            val parts = token.trim().split(",")
            if (parts.size < 4) return@mapNotNull null
            val minD = parts[0].toLongOrNull() ?: return@mapNotNull null
            val maxD = parts[1].toLongOrNull() ?: minD
            val minH = parts[2].toLongOrNull() ?: 15L
            val maxH = parts[3].toLongOrNull() ?: max(minH, 25L)
            MacroStep(minD, maxD, minH, maxH).normalized()
        }.take(MAX_STEPS)
        return if (parsed.isNotEmpty()) parsed else listOf(
            MacroStep(15L, 15L, 15L, 25L),
            MacroStep(110L, 110L, 15L, 25L)
        )
    }

    fun serializeMacroSteps(steps: List<MacroStep>): String {
        val safe = (if (steps.isEmpty()) defaultMacroSteps() else steps).take(MAX_STEPS)
        return safe.joinToString(";") { s ->
            val n = s.normalized()
            "${n.minDelayMs},${n.maxDelayMs},${n.minHoldMs},${n.maxHoldMs}"
        }
    }

    private fun triggersToJson(list: List<TriggerSlot>): String {
        val arr = JSONArray()
        list.take(MAX_TRIGGERS).forEachIndexed { idx, raw ->
            val s = raw.normalized(idx)
            arr.put(JSONObject().apply {
                put("id", s.id)
                put("name", s.name)
                put("enabled", s.enabled)
                put("sizePx", s.sizeDp)
                put("mode", s.mode)
                put("locked", s.locked)
                if (s.macroProfileId != null) put("macroProfileId", s.macroProfileId)
                put("posX", s.posX)
                put("posY", s.posY)
            })
        }
        return arr.toString()
    }

    private fun parseTriggersJson(raw: String, fallbackSlot: TriggerSlot): List<TriggerSlot> {
        val parsed = runCatching {
            val arr = JSONArray(raw)
            val list = mutableListOf<TriggerSlot>()
            for (i in 0 until minOf(arr.length(), MAX_TRIGGERS)) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id", "trig-${i + 1}")
                val name = o.optString("name", if (i == 0) "MACRO" else "NUT ${i + 1}")
                val enabled = o.optBoolean("enabled", true)
                val sizeDp = o.optInt("sizePx", o.optInt("sizeDp", DEFAULT_TRIGGER_SIZE))
                val mode = o.optString("mode", TRIGGER_MODE_HOLD)
                val locked = o.optBoolean("locked", false)
                val macroId = if (o.isNull("macroProfileId")) null else o.optString("macroProfileId", "").ifBlank { null }
                val posX = o.optInt("posX", -1)
                val posY = o.optInt("posY", -1)
                list.add(TriggerSlot(id, name, enabled, sizeDp, mode, locked, macroId, posX, posY).normalized(i))
            }
            list
        }.getOrElse { emptyList() }
        return if (parsed.isNotEmpty()) parsed else listOf(fallbackSlot.normalized(0))
    }

    private fun ensureAtLeastOneEnabled(list: List<TriggerSlot>, barVisible: Boolean): List<TriggerSlot> {
        if (list.isEmpty()) return listOf(TriggerSlot("trig-1", "MACRO", true, DEFAULT_TRIGGER_SIZE, TRIGGER_MODE_HOLD, false))
        if (!barVisible && list.none { it.enabled }) {
            return list.mapIndexed { idx, slot -> if (idx == 0) slot.copy(enabled = true) else slot }
        }
        return list
    }

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun safeLong(p: SharedPreferences, key: String, def: Long): Long =
        runCatching { p.getLong(key, def) }.getOrElse { def }

    private fun safeFloat(p: SharedPreferences, key: String, def: Float): Float =
        runCatching { p.getFloat(key, def) }.getOrElse { def }

    private fun safeBool(p: SharedPreferences, key: String, def: Boolean): Boolean =
        runCatching { p.getBoolean(key, def) }.getOrElse { def }

    private fun safeInt(p: SharedPreferences, key: String, def: Int): Int =
        runCatching { p.getInt(key, def) }.getOrElse { def }

    private fun safeStr(p: SharedPreferences, key: String, def: String): String =
        runCatching { p.getString(key, def) ?: def }.getOrElse { def }

    fun load(context: Context): Config {
        val p = prefs(context)
        val appMode = if (safeStr(p, KEY_APP_MODE, DEFAULT_APP_MODE) == APP_MODE_MACRO) APP_MODE_MACRO else APP_MODE_STANDARD
        val macroSteps = parseMacroSteps(safeStr(p, KEY_MACRO_STEPS, DEFAULT_MACRO_STEPS_RAW))
        val minInt = safeLong(p, KEY_MIN_INTERVAL, DEFAULT_MIN_INTERVAL).coerceAtLeast(MIN_INTERVAL_MS)
        val maxInt = safeLong(p, KEY_MAX_INTERVAL, DEFAULT_MAX_INTERVAL).coerceAtLeast(minInt)
        val minHold = safeLong(p, KEY_MIN_HOLD, DEFAULT_MIN_HOLD).coerceAtLeast(MIN_HOLD_MS)
        val maxHold = safeLong(p, KEY_MAX_HOLD, DEFAULT_MAX_HOLD).coerceAtLeast(minHold)
        val radius = safeFloat(p, KEY_RADIUS, DEFAULT_RADIUS).coerceIn(0f, 250f)
        val order = safeBool(p, KEY_RANDOM_ORDER, DEFAULT_RANDOM_ORDER)
        val stopMode = safeStr(p, KEY_STOP_MODE, DEFAULT_STOP_MODE)
        val startDelay = safeLong(p, KEY_START_DELAY, DEFAULT_START_DELAY).coerceIn(0L, 3600L)
        val duration = safeLong(p, KEY_RUN_DURATION, DEFAULT_RUN_DURATION).coerceIn(1L, 86400L)
        val cycles = safeLong(p, KEY_STOP_CYCLES, DEFAULT_STOP_CYCLES).coerceIn(1L, 99999L)
        val antiDetect = safeBool(p, KEY_ANTI_DETECT, DEFAULT_ANTI_DETECT)
        val antiIntJitter = safeLong(p, KEY_ANTI_INT_JITTER, DEFAULT_ANTI_INT_JITTER).coerceIn(0L, 500L)
        val antiRad = safeFloat(p, KEY_ANTI_RADIUS, DEFAULT_ANTI_RADIUS).coerceIn(0f, 100f)
        val antiHoldJitter = safeLong(p, KEY_ANTI_HOLD_JITTER, DEFAULT_ANTI_HOLD_JITTER).coerceIn(0L, 300L)
        val triggerEnabled = safeBool(p, KEY_TRIGGER_ENABLED, DEFAULT_TRIGGER_ENABLED)
        val triggerSize = safeInt(p, KEY_TRIGGER_SIZE, DEFAULT_TRIGGER_SIZE).coerceIn(MIN_TRIGGER_SIZE_DP, MAX_TRIGGER_SIZE_DP)
        val rawTriggerMode = safeStr(p, KEY_TRIGGER_MODE, DEFAULT_TRIGGER_MODE)
        val triggerMode = when (rawTriggerMode) {
            TRIGGER_MODE_TAP, TRIGGER_MODE_TOGGLE -> rawTriggerMode
            else -> TRIGGER_MODE_HOLD
        }
        val triggerLocked = safeBool(p, KEY_TRIGGER_LOCKED, DEFAULT_TRIGGER_LOCKED)
        val barVisible = safeBool(p, KEY_BAR_VISIBLE, DEFAULT_BAR_VISIBLE)
        val barCollapsed = safeBool(p, KEY_BAR_COLLAPSED, DEFAULT_BAR_COLLAPSED)
        val recordOnRun = safeBool(p, KEY_RECORD_ON_RUN, DEFAULT_RECORD_ON_RUN)

        val fallbackSlot = TriggerSlot("trig-1", "MACRO", triggerEnabled, triggerSize, triggerMode, triggerLocked)
        val rawTriggersJson = safeStr(p, KEY_TRIGGERS_JSON, DEFAULT_TRIGGERS_JSON)
        val triggers = ensureAtLeastOneEnabled(parseTriggersJson(rawTriggersJson, fallbackSlot), barVisible)
        val first = triggers.first()

        return Config(
            appMode, macroSteps,
            minInt, maxInt, radius, minHold, maxHold, order,
            stopMode, startDelay, duration, cycles,
            antiDetect, antiIntJitter, antiRad, antiHoldJitter,
            first.enabled, first.sizeDp, first.mode, first.locked,
            barVisible, barCollapsed, triggers, recordOnRun
        )
    }

    fun save(
        context: Context,
        rawAppMode: String,
        rawMacroSteps: List<MacroStep>,
        rawMinInt: Long,
        rawMaxInt: Long,
        rawRadius: Float,
        rawMinHold: Long,
        rawMaxHold: Long,
        randomOrder: Boolean,
        rawStopMode: String,
        rawStartDelaySec: Long,
        rawDurationSec: Long,
        rawStopCycles: Long,
        antiDetect: Boolean,
        rawAntiIntJitter: Long,
        rawAntiRadius: Float,
        rawAntiHoldJitter: Long,
        triggerEnabled: Boolean,
        rawTriggerSizeDp: Int,
        rawTriggerMode: String,
        triggerLocked: Boolean,
        barVisible: Boolean = true,
        barCollapsed: Boolean = false,
        rawTriggers: List<TriggerSlot>? = null,
        recordOnRun: Boolean? = null
    ): Config {
        val prev = load(context)
        val appMode = if (rawAppMode == APP_MODE_MACRO) APP_MODE_MACRO else APP_MODE_STANDARD
        val cleanSteps = (if (rawMacroSteps.isEmpty()) defaultMacroSteps() else rawMacroSteps)
            .take(MAX_STEPS)
            .map { it.normalized() }
        val minInt = rawMinInt.coerceAtLeast(MIN_INTERVAL_MS)
        val maxInt = rawMaxInt.coerceAtLeast(minInt)
        val minHold = rawMinHold.coerceAtLeast(MIN_HOLD_MS)
        val maxHold = rawMaxHold.coerceAtLeast(minHold)
        val radius = rawRadius.coerceIn(0f, 250f)
        val stopMode = when (rawStopMode) {
            MODE_DURATION, MODE_CYCLES -> rawStopMode
            else -> MODE_INFINITE
        }
        val startDelay = rawStartDelaySec.coerceIn(0L, 3600L)
        val duration = rawDurationSec.coerceIn(1L, 86400L)
        val cycles = rawStopCycles.coerceIn(1L, 99999L)
        val antiIntJitter = rawAntiIntJitter.coerceIn(0L, 500L)
        val antiRad = rawAntiRadius.coerceIn(0f, 100f)
        val antiHoldJitter = rawAntiHoldJitter.coerceIn(0L, 300L)
        val cleanTriggersSource = rawTriggers ?: prev.floatingTriggers.mapIndexed { idx, slot ->
            if (idx == 0) slot.copy(
                enabled = triggerEnabled,
                sizeDp = rawTriggerSizeDp,
                mode = rawTriggerMode,
                locked = triggerLocked
            ) else slot
        }
        val cleanTriggers = ensureAtLeastOneEnabled(
            cleanTriggersSource.take(MAX_TRIGGERS).mapIndexed { idx, s -> s.normalized(idx) },
            barVisible
        )
        val first = cleanTriggers.first()
        val finalRecordOnRun = recordOnRun ?: prev.recordOnRunEnabled

        prefs(context).edit()
            .putString(KEY_APP_MODE, appMode)
            .putString(KEY_MACRO_STEPS, serializeMacroSteps(cleanSteps))
            .putLong(KEY_MIN_INTERVAL, minInt)
            .putLong(KEY_MAX_INTERVAL, maxInt)
            .putFloat(KEY_RADIUS, radius)
            .putLong(KEY_MIN_HOLD, minHold)
            .putLong(KEY_MAX_HOLD, maxHold)
            .putBoolean(KEY_RANDOM_ORDER, randomOrder)
            .putString(KEY_STOP_MODE, stopMode)
            .putLong(KEY_START_DELAY, startDelay)
            .putLong(KEY_RUN_DURATION, duration)
            .putLong(KEY_STOP_CYCLES, cycles)
            .putBoolean(KEY_ANTI_DETECT, antiDetect)
            .putLong(KEY_ANTI_INT_JITTER, antiIntJitter)
            .putFloat(KEY_ANTI_RADIUS, antiRad)
            .putLong(KEY_ANTI_HOLD_JITTER, antiHoldJitter)
            .putBoolean(KEY_TRIGGER_ENABLED, first.enabled)
            .putInt(KEY_TRIGGER_SIZE, first.sizeDp)
            .putString(KEY_TRIGGER_MODE, first.mode)
            .putBoolean(KEY_TRIGGER_LOCKED, first.locked)
            .putString(KEY_TRIGGERS_JSON, triggersToJson(cleanTriggers))
            .putBoolean(KEY_BAR_VISIBLE, barVisible)
            .putBoolean(KEY_BAR_COLLAPSED, barCollapsed)
            .putBoolean(KEY_RECORD_ON_RUN, finalRecordOnRun)
            .apply()

        return Config(
            appMode, cleanSteps,
            minInt, maxInt, radius, minHold, maxHold, randomOrder,
            stopMode, startDelay, duration, cycles,
            antiDetect, antiIntJitter, antiRad, antiHoldJitter,
            first.enabled, first.sizeDp, first.mode, first.locked,
            barVisible, barCollapsed, cleanTriggers, finalRecordOnRun
        )
    }

    fun saveTriggersOnly(context: Context, triggers: List<TriggerSlot>, barVisible: Boolean? = null): Config {
        val c = load(context)
        val nextBarVisible = barVisible ?: c.floatingBarVisible
        return save(
            context, c.appMode, c.macroSteps,
            c.minIntervalMs, c.maxIntervalMs, c.radiusPx,
            c.minHoldMs, c.maxHoldMs, c.randomPointOrder,
            c.stopMode, c.startDelaySec, c.runDurationSec, c.stopCycles,
            c.antiDetectionEnabled, c.antiDetectIntervalJitterMs,
            c.antiDetectRadiusPx, c.antiDetectHoldJitterMs,
            c.floatingTriggerEnabled, c.floatingTriggerSizeDp,
            c.floatingTriggerMode, c.floatingTriggerLocked,
            nextBarVisible, c.floatingBarCollapsed, triggers, c.recordOnRunEnabled
        )
    }

    fun updateTriggerSlot(context: Context, slotId: String, updater: (TriggerSlot) -> TriggerSlot): Config {
        val c = load(context)
        val next = c.floatingTriggers.mapIndexed { idx, s ->
            if (s.id == slotId) updater(s).normalized(idx) else s
        }
        return saveTriggersOnly(context, next)
    }

    fun saveTriggerPosition(context: Context, slotId: String, x: Int, y: Int) {
        val c = load(context)
        val next = c.floatingTriggers.map { s ->
            if (s.id == slotId) s.copy(posX = x, posY = y) else s
        }
        prefs(context).edit().putString(KEY_TRIGGERS_JSON, triggersToJson(next)).apply()
    }

    fun saveRecordOnRun(context: Context, enabled: Boolean): Config {
        val c = load(context)
        return save(
            context, c.appMode, c.macroSteps,
            c.minIntervalMs, c.maxIntervalMs, c.radiusPx,
            c.minHoldMs, c.maxHoldMs, c.randomPointOrder,
            c.stopMode, c.startDelaySec, c.runDurationSec, c.stopCycles,
            c.antiDetectionEnabled, c.antiDetectIntervalJitterMs,
            c.antiDetectRadiusPx, c.antiDetectHoldJitterMs,
            c.floatingTriggerEnabled, c.floatingTriggerSizeDp,
            c.floatingTriggerMode, c.floatingTriggerLocked,
            c.floatingBarVisible, c.floatingBarCollapsed, c.floatingTriggers, enabled
        )
    }

    fun saveMacroStepsOnly(context: Context, steps: List<MacroStep>): Config {
        val c = load(context)
        return save(
            context, c.appMode, steps,
            c.minIntervalMs, c.maxIntervalMs, c.radiusPx,
            c.minHoldMs, c.maxHoldMs, c.randomPointOrder,
            c.stopMode, c.startDelaySec, c.runDurationSec, c.stopCycles,
            c.antiDetectionEnabled, c.antiDetectIntervalJitterMs,
            c.antiDetectRadiusPx, c.antiDetectHoldJitterMs,
            c.floatingTriggerEnabled, c.floatingTriggerSizeDp,
            c.floatingTriggerMode, c.floatingTriggerLocked,
            c.floatingBarVisible, c.floatingBarCollapsed, c.floatingTriggers, c.recordOnRunEnabled
        )
    }

    fun saveBarVisibleOnly(context: Context, barVisible: Boolean): Config {
        val c = load(context)
        val nextTriggers = ensureAtLeastOneEnabled(c.floatingTriggers, barVisible)
        return save(
            context, c.appMode, c.macroSteps,
            c.minIntervalMs, c.maxIntervalMs, c.radiusPx,
            c.minHoldMs, c.maxHoldMs, c.randomPointOrder,
            c.stopMode, c.startDelaySec, c.runDurationSec, c.stopCycles,
            c.antiDetectionEnabled, c.antiDetectIntervalJitterMs,
            c.antiDetectRadiusPx, c.antiDetectHoldJitterMs,
            nextTriggers.first().enabled, nextTriggers.first().sizeDp,
            nextTriggers.first().mode, nextTriggers.first().locked,
            barVisible, c.floatingBarCollapsed, nextTriggers, c.recordOnRunEnabled
        )
    }

    fun saveBarCollapsedOnly(context: Context, collapsed: Boolean): Config {
        val c = load(context)
        return save(
            context, c.appMode, c.macroSteps,
            c.minIntervalMs, c.maxIntervalMs, c.radiusPx,
            c.minHoldMs, c.maxHoldMs, c.randomPointOrder,
            c.stopMode, c.startDelaySec, c.runDurationSec, c.stopCycles,
            c.antiDetectionEnabled, c.antiDetectIntervalJitterMs,
            c.antiDetectRadiusPx, c.antiDetectHoldJitterMs,
            c.floatingTriggerEnabled, c.floatingTriggerSizeDp,
            c.floatingTriggerMode, c.floatingTriggerLocked,
            c.floatingBarVisible, collapsed, c.floatingTriggers, c.recordOnRunEnabled
        )
    }

    private const val KEY_MACRO_LIBRARY = "saved_macro_profiles_json_v1"

    data class SavedMacroProfile(
        val id: String,
        val name: String,
        val appMode: String,
        val macroSteps: List<MacroStep>,
        val minIntervalMs: Long,
        val maxIntervalMs: Long,
        val minHoldMs: Long,
        val maxHoldMs: Long,
        val radiusPx: Float,
        val antiDetectionEnabled: Boolean,
        val floatingTriggerSizeDp: Int,
        val floatingTriggerMode: String,
        val orientation: String = "portrait",
        val normalizedPoints: List<NormalizedPoint> = emptyList()
    ) {
        fun summary(): String {
            val orient = if (orientation == "landscape") "Ngang" else "Doc"
            val m = when (floatingTriggerMode) {
                TRIGGER_MODE_TAP -> "1x"
                TRIGGER_MODE_TOGGLE -> "B/T"
                else -> "GIU"
            }
            return if (appMode == APP_MODE_MACRO) {
                val seq = macroSteps.take(3).joinToString("->") { s ->
                    if (s.minDelayMs == s.maxDelayMs) "${s.minDelayMs}ms" else "${s.minDelayMs}-${s.maxDelayMs}ms"
                }
                val more = if (macroSteps.size > 3) "->..." else ""
                val ptTag = if (normalizedPoints.isNotEmpty()) " · ${orient}" else ""
                "${macroSteps.size} buoc (${seq}${more})${ptTag} · ${m}"
            } else {
                "Auto ${minIntervalMs}-${maxIntervalMs}ms · ${m}"
            }
        }
    }

    private fun defaultLibrary(): List<SavedMacroProfile> = listOf(
        SavedMacroProfile(
            id = "preset-15-110",
            name = "15ms -> 110ms (FPS chuan)",
            appMode = APP_MODE_MACRO,
            macroSteps = listOf(
                MacroStep(15L, 15L, 15L, 25L),
                MacroStep(110L, 110L, 15L, 25L)
            ),
            minIntervalMs = 104L,
            maxIntervalMs = 104L,
            minHoldMs = 15L,
            maxHoldMs = 25L,
            radiusPx = 0f,
            antiDetectionEnabled = true,
            floatingTriggerSizeDp = 68,
            floatingTriggerMode = TRIGGER_MODE_HOLD
        ),
        SavedMacroProfile(
            id = "preset-105-10",
            name = "105-10 (Tap nhanh)",
            appMode = APP_MODE_MACRO,
            macroSteps = listOf(MacroStep(105L, 105L, 10L, 18L)),
            minIntervalMs = 105L,
            maxIntervalMs = 105L,
            minHoldMs = 10L,
            maxHoldMs = 18L,
            radiusPx = 0f,
            antiDetectionEnabled = true,
            floatingTriggerSizeDp = 64,
            floatingTriggerMode = TRIGGER_MODE_HOLD
        )
    )

    private fun profileToJson(p: SavedMacroProfile): JSONObject {
        val stepsArr = JSONArray()
        p.macroSteps.take(MAX_STEPS).forEach { s ->
            val n = s.normalized()
            stepsArr.put(JSONObject().apply {
                put("minDelayMs", n.minDelayMs)
                put("maxDelayMs", n.maxDelayMs)
                put("minHoldMs", n.minHoldMs)
                put("maxHoldMs", n.maxHoldMs)
            })
        }
        val ptsArr = JSONArray()
        p.normalizedPoints.take(MAX_STEPS).forEach { pt ->
            val c = pt.clamped()
            ptsArr.put(JSONObject().apply {
                put("x", c.x.toDouble())
                put("y", c.y.toDouble())
            })
        }
        return JSONObject().apply {
            put("id", p.id)
            put("name", p.name)
            put("appMode", p.appMode)
            put("macroSteps", stepsArr)
            put("minIntervalMs", p.minIntervalMs)
            put("maxIntervalMs", p.maxIntervalMs)
            put("minHoldMs", p.minHoldMs)
            put("maxHoldMs", p.maxHoldMs)
            put("radiusPx", p.radiusPx.toDouble())
            put("antiDetectionEnabled", p.antiDetectionEnabled)
            put("floatingTriggerSizePx", p.floatingTriggerSizeDp)
            put("floatingTriggerMode", p.floatingTriggerMode)
            put("orientation", if (p.orientation == "landscape") "landscape" else "portrait")
            if (p.normalizedPoints.isNotEmpty()) put("normalizedPoints", ptsArr)
        }
    }

    private fun jsonToProfile(obj: JSONObject, fallbackName: String): SavedMacroProfile {
        val name = obj.optString("name", fallbackName).trim().ifEmpty { fallbackName }.take(48)
        val appMode = if (obj.optString("appMode", APP_MODE_MACRO) == APP_MODE_STANDARD) APP_MODE_STANDARD else APP_MODE_MACRO
        val stepsList = mutableListOf<MacroStep>()
        val stepsArr = obj.optJSONArray("macroSteps")
        if (stepsArr != null) {
            for (i in 0 until minOf(stepsArr.length(), MAX_STEPS)) {
                val s = stepsArr.optJSONObject(i) ?: continue
                val minD = s.optLong("minDelayMs", s.optLong("delayMs", s.optLong("delay", 110L)))
                val maxD = s.optLong("maxDelayMs", minD)
                val minH = s.optLong("minHoldMs", s.optLong("holdMs", s.optLong("durationMs", 15L)))
                val maxH = s.optLong("maxHoldMs", max(minH, 25L))
                stepsList.add(MacroStep(minD, maxD, minH, maxH).normalized())
            }
        }
        if (stepsList.isEmpty()) stepsList.addAll(defaultMacroSteps())
        val ptsList = mutableListOf<NormalizedPoint>()
        val ptsArr = obj.optJSONArray("normalizedPoints")
        if (ptsArr != null) {
            for (i in 0 until minOf(ptsArr.length(), MAX_STEPS)) {
                val pt = ptsArr.optJSONObject(i) ?: continue
                ptsList.add(NormalizedPoint(pt.optDouble("x", 0.5).toFloat(), pt.optDouble("y", 0.5).toFloat()).clamped())
            }
        }
        val orient = if (obj.optString("orientation", "portrait") == "landscape") "landscape" else "portrait"
        val minInt = obj.optLong("minIntervalMs", 104L).coerceAtLeast(MIN_INTERVAL_MS)
        val maxInt = obj.optLong("maxIntervalMs", minInt).coerceAtLeast(minInt)
        val minH = obj.optLong("minHoldMs", 15L).coerceAtLeast(MIN_HOLD_MS)
        val maxH = obj.optLong("maxHoldMs", max(minH, 25L)).coerceAtLeast(minH)
        val rad = obj.optDouble("radiusPx", 0.0).toFloat().coerceIn(0f, 250f)
        val anti = obj.optBoolean("antiDetectionEnabled", true)
        val tSize = obj.optInt("floatingTriggerSizePx", obj.optInt("floatingTriggerSizeDp", DEFAULT_TRIGGER_SIZE))
            .coerceIn(MIN_TRIGGER_SIZE_DP, MAX_TRIGGER_SIZE_DP)
        val rawMode = obj.optString("floatingTriggerMode", TRIGGER_MODE_HOLD)
        val tMode = when (rawMode) {
            TRIGGER_MODE_TAP, TRIGGER_MODE_TOGGLE -> rawMode
            else -> TRIGGER_MODE_HOLD
        }
        val id = obj.optString("id", "").ifBlank { "macro-${System.currentTimeMillis()}-${Random.nextInt(1000, 9999)}" }
        return SavedMacroProfile(id, name, appMode, stepsList, minInt, maxInt, minH, maxH, rad, anti, tSize, tMode, orient, ptsList)
    }

    fun loadLibrary(context: Context): List<SavedMacroProfile> {
        val raw = safeStr(prefs(context), KEY_MACRO_LIBRARY, "")
        if (raw.isBlank()) return defaultLibrary()
        return runCatching {
            val arr = JSONArray(raw)
            val list = mutableListOf<SavedMacroProfile>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                list.add(jsonToProfile(obj, "Macro ${i + 1}"))
            }
            list
        }.getOrElse { defaultLibrary() }
    }

    fun saveLibrary(context: Context, list: List<SavedMacroProfile>) {
        val arr = JSONArray()
        list.take(50).forEach { arr.put(profileToJson(it)) }
        prefs(context).edit().putString(KEY_MACRO_LIBRARY, arr.toString()).apply()
    }

    fun renameProfile(context: Context, id: String, newName: String): Boolean {
        val clean = newName.trim().take(48)
        if (clean.isEmpty()) return false
        val updated = loadLibrary(context).map { if (it.id == id) it.copy(name = clean) else it }
        saveLibrary(context, updated)
        return true
    }

    fun exportLibraryJson(context: Context): String {
        val arr = JSONArray()
        loadLibrary(context).forEach { arr.put(profileToJson(it)) }
        return JSONObject().apply {
            put("format", "random_auto_clicker_macros_v1")
            put("macros", arr)
        }.toString(2)
    }

    fun createProfileFromConfig(name: String, c: Config): SavedMacroProfile =
        SavedMacroProfile(
            id = "macro-${System.currentTimeMillis()}-${Random.nextInt(1000, 9999)}",
            name = name.trim().ifEmpty { "Macro moi" }.take(48),
            appMode = c.appMode,
            macroSteps = c.macroSteps.map { it.normalized() },
            minIntervalMs = c.minIntervalMs,
            maxIntervalMs = c.maxIntervalMs,
            minHoldMs = c.minHoldMs,
            maxHoldMs = c.maxHoldMs,
            radiusPx = c.radiusPx,
            antiDetectionEnabled = c.antiDetectionEnabled,
            floatingTriggerSizeDp = c.floatingTriggerSizeDp,
            floatingTriggerMode = c.floatingTriggerMode
        )

    fun applyProfile(context: Context, p: SavedMacroProfile): Config {
        val c = load(context)
        return save(
            context, p.appMode, p.macroSteps,
            p.minIntervalMs, p.maxIntervalMs, p.radiusPx,
            p.minHoldMs, p.maxHoldMs, c.randomPointOrder,
            c.stopMode, c.startDelaySec, c.runDurationSec, c.stopCycles,
            p.antiDetectionEnabled, c.antiDetectIntervalJitterMs,
            c.antiDetectRadiusPx, c.antiDetectHoldJitterMs,
            c.floatingTriggerEnabled, p.floatingTriggerSizeDp,
            p.floatingTriggerMode, c.floatingTriggerLocked,
            c.floatingBarVisible, c.floatingBarCollapsed, c.floatingTriggers, c.recordOnRunEnabled
        )
    }

    fun parseImportedText(rawText: String, fallbackName: String): List<SavedMacroProfile> {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) return emptyList()
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            val fromJson = runCatching {
                val out = mutableListOf<SavedMacroProfile>()
                if (trimmed.startsWith("[")) {
                    val arr = JSONArray(trimmed)
                    if (arr.length() > 0) {
                        val first = arr.optJSONObject(0)
                        if (first != null && (first.has("macroSteps") || first.has("name"))) {
                            for (i in 0 until minOf(arr.length(), 50)) {
                                arr.optJSONObject(i)?.let { out.add(jsonToProfile(it, "${fallbackName} ${i + 1}")) }
                            }
                        } else {
                            val steps = parseGenericJsonSteps(arr)
                            if (steps.isNotEmpty()) {
                                out.add(SavedMacroProfile(
                                    "macro-${System.currentTimeMillis()}", fallbackName.take(48),
                                    APP_MODE_MACRO, steps, 104L, 104L, 15L, 25L, 0f, true,
                                    DEFAULT_TRIGGER_SIZE, TRIGGER_MODE_HOLD
                                ))
                            }
                        }
                    }
                } else {
                    val obj = JSONObject(trimmed)
                    val wrapped = obj.optJSONArray("macros")
                    if (wrapped != null) {
                        for (i in 0 until minOf(wrapped.length(), 50)) {
                            wrapped.optJSONObject(i)?.let { out.add(jsonToProfile(it, "${fallbackName} ${i + 1}")) }
                        }
                    } else if (obj.has("macroSteps")) {
                        out.add(jsonToProfile(obj, fallbackName))
                    } else {
                        val nested = obj.optJSONArray("steps") ?: obj.optJSONArray("actions") ?: obj.optJSONArray("events")
                        if (nested != null) {
                            val steps = parseGenericJsonSteps(nested)
                            if (steps.isNotEmpty()) {
                                val nm = obj.optString("name", fallbackName).ifBlank { fallbackName }.take(48)
                                out.add(SavedMacroProfile(
                                    "macro-${System.currentTimeMillis()}", nm,
                                    APP_MODE_MACRO, steps, 104L, 104L, 15L, 25L, 0f, true,
                                    DEFAULT_TRIGGER_SIZE, TRIGGER_MODE_HOLD
                                ))
                            }
                        }
                    }
                }
                out
            }.getOrNull()
            if (!fromJson.isNullOrEmpty()) return fromJson
        }

        // Plain-text fallback: "15,15,15,25;110,110,15,25" or "15ms -> 110ms"
        if (trimmed.contains(",") && (trimmed.contains(";") || trimmed.split(",").size >= 4)) {
            val steps = trimmed.split(Regex("[;\\n]+")).mapNotNull { tok ->
                val parts = tok.trim().split(",").mapNotNull { it.trim().toLongOrNull() }
                if (parts.size < 2) null
                else MacroStep(parts[0], parts[1], parts.getOrElse(2) { 15L }, parts.getOrElse(3) { max(parts.getOrElse(2) { 15L }, 25L) }).normalized()
            }.take(MAX_STEPS)
            if (steps.isNotEmpty()) {
                return listOf(SavedMacroProfile(
                    "macro-${System.currentTimeMillis()}", fallbackName.take(48),
                    APP_MODE_MACRO, steps, 104L, 104L, 15L, 25L, 0f, true,
                    DEFAULT_TRIGGER_SIZE, TRIGGER_MODE_HOLD
                ))
            }
        }

        val nums = Regex("\\d+").findAll(trimmed).mapNotNull { it.value.toLongOrNull() }.take(MAX_STEPS).toList()
        if (nums.isNotEmpty()) {
            val steps = nums.map { d -> MacroStep(d, d, 15L, 25L).normalized() }
            return listOf(SavedMacroProfile(
                "macro-${System.currentTimeMillis()}", fallbackName.take(48),
                APP_MODE_MACRO, steps, 104L, 104L, 15L, 25L, 0f, true,
                DEFAULT_TRIGGER_SIZE, TRIGGER_MODE_HOLD
            ))
        }
        return emptyList()
    }

    private fun parseGenericJsonSteps(arr: JSONArray): List<MacroStep> {
        val list = mutableListOf<MacroStep>()
        for (i in 0 until minOf(arr.length(), MAX_STEPS)) {
            val o = arr.optJSONObject(i) ?: continue
            val minD = when {
                o.has("minDelayMs") -> o.optLong("minDelayMs", 0L)
                o.has("delayMs") -> o.optLong("delayMs", 0L)
                o.has("delay") -> o.optLong("delay", 0L)
                o.has("intervalMs") -> o.optLong("intervalMs", 0L)
                o.has("time") -> o.optLong("time", 0L)
                else -> 110L
            }
            val maxD = o.optLong("maxDelayMs", minD)
            val minH = when {
                o.has("minHoldMs") -> o.optLong("minHoldMs", 15L)
                o.has("holdMs") -> o.optLong("holdMs", 15L)
                o.has("durationMs") -> o.optLong("durationMs", 15L)
                o.has("duration") -> o.optLong("duration", 15L)
                else -> 15L
            }
            val maxH = o.optLong("maxHoldMs", max(minH, 25L))
            list.add(MacroStep(minD, maxD, minH, maxH).normalized())
        }
        return list
    }
}

class FloatingOverlayManager(
    private val context: Context,
    private val onToggleRun: () -> Unit,
    private val onToggleOrder: () -> Boolean,
    private val onStepTapped: (Int) -> Unit,
    private val onTargetCountChanged: (Int) -> Unit,
    private val onTriggerDown: (ClickerPreferences.TriggerSlot) -> Unit,
    private val onTriggerUp: (ClickerPreferences.TriggerSlot) -> Unit,
    private val onTriggerPositionSaved: (String, Int, Int) -> Unit,
    private val onTriggerSettingsRequested: () -> Unit,
    private val onToggleRecordOnRun: () -> Unit,
    private val onHideBarRequested: () -> Unit,
    private val onBarCollapsedChanged: (Boolean) -> Unit,
    private val onCloseRequested: () -> Unit
) {
    companion object {
        const val MAX_POINTS = 15
    }

    private val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var barView: LinearLayout? = null
    private var barBody: LinearLayout? = null
    private var btnCollapse: TextView? = null
    private var popupView: View? = null
    private val triggerEntries = linkedMapOf<String, TriggerEntry>()
    private var btnPlayPause: TextView? = null
    private var btnAdd: TextView? = null
    private var btnRemove: TextView? = null
    private var btnOrder: TextView? = null
    private var btnRec: TextView? = null
    private var btnTriggerCfg: TextView? = null
    private var tvTapCount: TextView? = null
    private val targets = mutableListOf<TargetEntry>()

    private var visible = false
    private var running = false
    private var countingDown = false
    private var targetsPassThrough = false
    private var radiusPx = 45f
    private var randomOrder = false
    private var macroMode = false
    private var triggerSlots: List<ClickerPreferences.TriggerSlot> = emptyList()
    private var activeTriggerId: String? = null
    private var barVisible = true
    private var barCollapsed = false
    private var recordOnRun = false
    @Volatile
    private var cachedCenters: List<PointF> = emptyList()
    private val colorOk = Color.parseColor("#4ADE80")
    private val colorFail = Color.parseColor("#FCA5A5")
    private val colorIdle = Color.parseColor("#94A3B8")
    private val colorCountdown = Color.parseColor("#60A5FA")
    private val bgPlayIdle by lazy { roundedBg("#16A34A", 9) }
    private val bgPlayCountdown by lazy { roundedBg("#2563EB", 9) }
    private val bgPlayRun by lazy { roundedBg("#EA580C", 9) }
    private val bgRecOn by lazy { roundedBg("#DC2626", 9) }
    private val bgRecOff by lazy { roundedBg("#1E293B", 9) }

    private data class TargetEntry(
        val id: Int,
        val view: TargetCircleView,
        val params: WindowManager.LayoutParams
    )

    private data class TriggerEntry(
        var slot: ClickerPreferences.TriggerSlot,
        val view: MacroTriggerView,
        val params: WindowManager.LayoutParams
    )

    fun isOverlayVisible(): Boolean = visible

    fun show(
        radius: Float,
        order: Boolean,
        isMacro: Boolean,
        desiredCount: Int,
        triggers: List<ClickerPreferences.TriggerSlot>,
        bVisible: Boolean = true,
        bCollapsed: Boolean = false,
        recOnRun: Boolean = false
    ) {
        radiusPx = radius
        randomOrder = order
        macroMode = isMacro
        barVisible = bVisible
        barCollapsed = bCollapsed
        recordOnRun = recOnRun
        triggerSlots = triggers.take(ClickerPreferences.MAX_TRIGGERS)
        if (visible) {
            refreshRadius(radius)
            syncModeAndTargets(isMacro, desiredCount)
            syncTriggers(triggerSlots)
            syncRecordOnRun(recOnRun)
            syncBarVisibility(bVisible)
            syncBarCollapsed(bCollapsed)
            return
        }
        createControlBar()
        val countToSpawn = if (isMacro) desiredCount.coerceIn(1, MAX_POINTS) else max(1, targets.size)
        while (targets.size < countToSpawn) addPointInternal(notifyService = false)
        while (targets.size > countToSpawn) removePointInternal(notifyService = false)
        visible = true
        updateOrderIcon(order)
        syncTriggers(triggerSlots)
        syncRecordOnRun(recOnRun)
        syncBarCollapsed(bCollapsed)
        syncBarVisibility(bVisible)
        updateVisuals()
    }

    fun hide() {
        dismissStepPopup()
        removeAllTriggerViews()
        if (!visible) return
        running = false
        countingDown = false
        activeTriggerId = null
        targetsPassThrough = false
        cachedCenters = emptyList()
        barView?.let { runCatching { wm.removeView(it) } }
        barView = null
        barBody = null
        btnCollapse = null
        btnRec = null
        targets.forEach { runCatching { wm.removeView(it.view) } }
        targets.clear()
        visible = false
    }

    fun syncBarVisibility(showBar: Boolean) {
        barVisible = showBar
        if (!visible) return
        if (!showBar) {
            refreshCachedCenters()
            barView?.visibility = View.GONE
            targets.forEach { it.view.visibility = View.GONE }
        } else {
            barView?.visibility = View.VISIBLE
            targets.forEach { it.view.visibility = View.VISIBLE }
            refreshCachedCenters()
        }
    }

    fun syncBarCollapsed(collapsed: Boolean) {
        barCollapsed = collapsed
        barBody?.visibility = if (collapsed) View.GONE else View.VISIBLE
        btnCollapse?.let { btn ->
            btn.text = if (collapsed) "▼" else "▲"
            btn.background = if (collapsed && running) bgPlayIdle else roundedBg("#1E293B", 9)
            btn.setTextColor(if (collapsed && running) Color.WHITE else Color.parseColor("#7DD3FC"))
        }
    }

    fun syncModeAndTargets(isMacro: Boolean, desiredCount: Int) {
        macroMode = isMacro
        if (!visible) return
        if (isMacro && !running && !countingDown) {
            val safe = desiredCount.coerceIn(1, MAX_POINTS)
            while (targets.size < safe) addPointInternal(notifyService = false)
            while (targets.size > safe) removePointInternal(notifyService = false)
        }
        updateOrderIcon(randomOrder)
        targets.forEach { it.view.update(it.id, radiusPx, running, macroMode) }
        refreshCachedCenters()
    }

    fun prewarmForStart() {
        dismissStepPopup()
        if (!visible || running || countingDown || targetsPassThrough) return
        targetsPassThrough = true
        targets.forEach { entry ->
            entry.view.alpha = 0.25f
            entry.params.flags = passThroughFlags()
            runCatching { wm.updateViewLayout(entry.view, entry.params) }
        }
        refreshCachedCenters()
    }

    fun cancelPrewarm() {
        if (!visible || running || countingDown || !targetsPassThrough) return
        targetsPassThrough = false
        targets.forEach { entry ->
            entry.view.alpha = 1.0f
            entry.params.flags = interactiveFlags()
            runCatching { wm.updateViewLayout(entry.view, entry.params) }
        }
    }

    fun setCountdown(secLeft: Int) {
        dismissStepPopup()
        running = false
        countingDown = true
        btnPlayPause?.text = "${secLeft}s"
        btnPlayPause?.background = bgPlayCountdown
        btnAdd?.alpha = 0.4f
        btnRemove?.alpha = 0.4f
        if (!targetsPassThrough) {
            targetsPassThrough = true
            targets.forEach { entry ->
                entry.view.alpha = 0.25f
                entry.params.flags = passThroughFlags()
                runCatching { wm.updateViewLayout(entry.view, entry.params) }
            }
            refreshCachedCenters()
        }
        tvTapCount?.let { tv ->
            tv.text = "..${secLeft}s"
            tv.setTextColor(colorCountdown)
        }
    }

    fun syncRecordOnRun(enabled: Boolean) {
        recordOnRun = enabled
        btnRec?.let { b ->
            b.background = if (enabled) bgRecOn else bgRecOff
            b.setTextColor(if (enabled) Color.WHITE else Color.parseColor("#FCA5A5"))
        }
    }

    fun setActiveTrigger(triggerId: String?) {
        activeTriggerId = triggerId
        triggerEntries.values.forEach { entry ->
            val isAct = running && activeTriggerId == entry.slot.id
            entry.view.updateState(entry.slot.name, entry.slot.locked, isAct)
        }
    }

    fun syncTriggers(slots: List<ClickerPreferences.TriggerSlot>) {
        triggerSlots = slots.take(ClickerPreferences.MAX_TRIGGERS)
        val anyEnabled = triggerSlots.any { it.enabled }
        btnTriggerCfg?.background = roundedBg(if (anyEnabled) "#0284C7" else "#1E293B", 9)
        if (!visible) return

        val enabledSlots = triggerSlots.filter { it.enabled }
        val enabledIds = enabledSlots.map { it.id }.toSet()

        val toRemove = triggerEntries.keys.filterNot { it in enabledIds }
        toRemove.forEach { id ->
            triggerEntries.remove(id)?.let { runCatching { wm.removeView(it.view) } }
        }

        enabledSlots.forEachIndexed { idx, slot ->
            val sizePx = dp(slot.sizeDp)
            val existing = triggerEntries[slot.id]
            val isAct = running && activeTriggerId == slot.id
            if (existing == null) {
                createTriggerView(slot, idx)
            } else {
                existing.slot = slot
                val oldSize = existing.params.width
                val cx = existing.params.x + oldSize / 2f
                val cy = existing.params.y + oldSize / 2f
                existing.params.width = sizePx
                existing.params.height = sizePx
                existing.params.x = (cx - sizePx / 2f).roundToInt().coerceAtLeast(0)
                existing.params.y = (cy - sizePx / 2f).roundToInt().coerceAtLeast(0)
                existing.view.updateState(slot.name, slot.locked, isAct)
                runCatching { wm.updateViewLayout(existing.view, existing.params) }
            }
        }
    }

    private fun removeAllTriggerViews() {
        triggerEntries.values.forEach { runCatching { wm.removeView(it.view) } }
        triggerEntries.clear()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun createTriggerView(slot: ClickerPreferences.TriggerSlot, orderIndex: Int) {
        val sizePx = dp(slot.sizeDp)
        val dm = context.resources.displayMetrics
        val defaultX = (dm.widthPixels - sizePx - dp(24)).coerceAtLeast(0)
        val defaultY = (dp(96) + orderIndex * (sizePx + dp(16)))
            .coerceIn(dp(40), (dm.heightPixels - sizePx - dp(24)).coerceAtLeast(dp(40)))
        val startX = if (slot.posX >= 0) slot.posX else defaultX
        val startY = if (slot.posY >= 0) slot.posY else defaultY

        val view = MacroTriggerView(context).apply {
            updateState(slot.name, slot.locked, running && activeTriggerId == slot.id)
        }
        val primaryType = overlayWindowType()
        val params = WindowManager.LayoutParams(
            sizePx, sizePx,
            primaryType,
            interactiveFlags(),
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = startX.coerceIn(0, (dm.widthPixels - sizePx).coerceAtLeast(0))
            y = startY.coerceIn(0, (dm.heightPixels - sizePx).coerceAtLeast(0))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        val entry = TriggerEntry(slot, view, params)
        val slopPx = dp(8).toFloat()
        var ix = 0; var iy = 0; var tx = 0f; var ty = 0f; var moved = false
        view.setOnTouchListener { v, ev ->
            val currentSlot = entry.slot
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    ix = params.x; iy = params.y; tx = ev.rawX; ty = ev.rawY; moved = false
                    if (currentSlot.locked) {
                        if (!running && !countingDown) prewarmForStart()
                        onTriggerDown(currentSlot)
                    }
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!currentSlot.locked) {
                        val dist = hypot((ev.rawX - tx).toDouble(), (ev.rawY - ty).toDouble()).toFloat()
                        if (dist >= slopPx) moved = true
                        if (moved) {
                            params.x = ix + (ev.rawX - tx).roundToInt()
                            params.y = iy + (ev.rawY - ty).roundToInt()
                            runCatching { wm.updateViewLayout(view, params) }
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (currentSlot.locked) {
                        v.performClick()
                        onTriggerUp(currentSlot)
                    } else if (!moved) {
                        v.performClick()
                        if (currentSlot.mode == ClickerPreferences.TRIGGER_MODE_HOLD) {
                            Toast.makeText(
                                context,
                                "Hay bat Khoa vi tri nut '${currentSlot.name}' (nut ◎) de dung che do Nhan giu",
                                Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            if (!running && !countingDown) prewarmForStart()
                            onTriggerDown(currentSlot)
                            onTriggerUp(currentSlot)
                        }
                    } else {
                        onTriggerPositionSaved(currentSlot.id, params.x, params.y)
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    if (currentSlot.locked) onTriggerUp(currentSlot)
                    true
                }
                else -> false
            }
        }

        val added = runCatching { wm.addView(view, params) }.isSuccess
        if (!added) {
            params.type = if (primaryType == WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY) {
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
            } else {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            }
            if (runCatching { wm.addView(view, params) }.isSuccess) {
                triggerEntries[slot.id] = entry
            }
        } else {
            triggerEntries[slot.id] = entry
        }
    }

    fun showTriggerPopup(
        currentCfg: ClickerPreferences.Config,
        onSave: (updatedSlot: ClickerPreferences.TriggerSlot, barVisible: Boolean, recOnRun: Boolean) -> Unit
    ) {
        dismissStepPopup()
        if (!visible) return

        val allSlots = currentCfg.floatingTriggers.ifEmpty {
            listOf(ClickerPreferences.TriggerSlot("trig-1", "MACRO", true, 68, ClickerPreferences.TRIGGER_MODE_HOLD, false))
        }
        var selectedSlotIdx = 0
        var draftSlot = allSlots[0]
        var draftBarVisible = currentCfg.floatingBarVisible
        var draftRecOnRun = currentCfg.recordOnRunEnabled
        val savedList = ClickerPreferences.loadLibrary(context)

        val scrim = FrameLayout(context).apply {
            setBackgroundColor(Color.parseColor("#8C000000"))
            isClickable = true
            setOnClickListener { dismissStepPopup() }
        }

        val cardScroll = ScrollView(context).apply {
            layoutParams = FrameLayout.LayoutParams(dp(316), FrameLayout.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.CENTER
            }
        }
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = roundedBg("#1E293B", 16, "#475569")
            isClickable = true
        }

        card.addView(TextView(context).apply {
            text = "Tuy chinh Nut noi (toi da 4) & REC"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setTypeface(typeface, Typeface.BOLD)
        })

        // Slot switcher row
        val slotRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
        }
        val slotButtons = mutableListOf<TextView>()

        val edtName = EditText(context).apply {
            hint = "Ten tren nut (toi da 12 ky tu)"
            setText(draftSlot.name)
            filters = arrayOf(InputFilter.LengthFilter(12))
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#94A3B8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(dp(10), dp(7), dp(10), dp(7))
            background = roundedBg("#0F172A", 8, "#475569")
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(38)
            ).apply { topMargin = dp(4) }
        }

        val chkShow = CheckBox(context).apply {
            text = "Hien nut noi nay"
            isChecked = draftSlot.enabled
            setTextColor(Color.parseColor("#E2E8F0"))
            textSize = 12f
        }
        val chkLock = CheckBox(context).apply {
            text = "Khoa vi tri nut nay (chong keo lech)"
            isChecked = draftSlot.locked
            setTextColor(Color.parseColor("#E2E8F0"))
            textSize = 12f
        }
        val tvSize = TextView(context).apply {
            text = "Kich thuoc: ${draftSlot.sizeDp} dp"
            setTextColor(Color.parseColor("#38BDF8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTypeface(typeface, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(6) }
        }
        val seek = SeekBar(context).apply {
            max = ClickerPreferences.MAX_TRIGGER_SIZE_DP - ClickerPreferences.MIN_TRIGGER_SIZE_DP
            progress = (draftSlot.sizeDp - ClickerPreferences.MIN_TRIGGER_SIZE_DP).coerceIn(0, max)
        }
        val rbHold = RadioButton(context).apply { id = View.generateViewId(); text = "Nhan giu de chay"; setTextColor(Color.WHITE); textSize = 12f }
        val rbTap = RadioButton(context).apply { id = View.generateViewId(); text = "Nhan 1 lan (1 luot Macro)"; setTextColor(Color.WHITE); textSize = 12f }
        val rbToggle = RadioButton(context).apply { id = View.generateViewId(); text = "Nhan Bat / Tat lien tuc"; setTextColor(Color.WHITE); textSize = 12f }
        val rgMode = RadioGroup(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(rbHold); addView(rbTap); addView(rbToggle)
        }

        val macroLabels = listOf("-- Dung cau hinh hien tai --") + savedList.map { it.name }
        val spMacro = Spinner(context).apply {
            adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, macroLabels)
            background = roundedBg("#FFFFFF", 8, "#475569")
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(38)
            ).apply { topMargin = dp(4) }
        }

        fun bindSlotToPopup(slot: ClickerPreferences.TriggerSlot) {
            draftSlot = slot
            edtName.setText(slot.name)
            chkShow.isChecked = slot.enabled
            chkLock.isChecked = slot.locked
            tvSize.text = "Kich thuoc: ${slot.sizeDp} dp"
            seek.progress = (slot.sizeDp - ClickerPreferences.MIN_TRIGGER_SIZE_DP).coerceIn(0, seek.max)
            when (slot.mode) {
                ClickerPreferences.TRIGGER_MODE_TAP -> rgMode.check(rbTap.id)
                ClickerPreferences.TRIGGER_MODE_TOGGLE -> rgMode.check(rbToggle.id)
                else -> rgMode.check(rbHold.id)
            }
            val foundIdx = if (slot.macroProfileId != null) {
                savedList.indexOfFirst { it.id == slot.macroProfileId }.let { if (it >= 0) it + 1 else 0 }
            } else 0
            spMacro.setSelection(foundIdx)
            slotButtons.forEachIndexed { idx, tv ->
                val active = idx == selectedSlotIdx
                tv.background = roundedBg(if (active) "#0284C7" else "#0F172A", 8, if (active) "#38BDF8" else "#334155")
                tv.setTextColor(if (active) Color.WHITE else Color.parseColor("#94A3B8"))
            }
        }

        allSlots.forEachIndexed { idx, s ->
            val tabBtn = TextView(context).apply {
                text = s.name.take(8)
                maxLines = 1
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                setTypeface(typeface, Typeface.BOLD)
                setPadding(dp(8), dp(6), dp(8), dp(6))
                layoutParams = LinearLayout.LayoutParams(0, dp(32), 1f).apply {
                    if (idx > 0) leftMargin = dp(4)
                }
                setOnClickListener {
                    selectedSlotIdx = idx
                    bindSlotToPopup(allSlots[idx])
                }
            }
            slotButtons.add(tabBtn)
            slotRow.addView(tabBtn)
        }
        card.addView(slotRow)

        card.addView(TextView(context).apply {
            text = "Ten hien thi tren nut (khong dung icon):"
            setTextColor(Color.parseColor("#CBD5E1"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
        })
        card.addView(edtName)

        card.addView(TextView(context).apply {
            text = "Gan ban Macro rieng cho nut nay:"
            setTextColor(Color.parseColor("#CBD5E1"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
        })
        card.addView(spMacro)

        card.addView(chkShow)
        card.addView(chkLock)
        card.addView(tvSize)
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                val sz = ClickerPreferences.MIN_TRIGGER_SIZE_DP + p
                draftSlot = draftSlot.copy(sizeDp = sz)
                tvSize.text = "Kich thuoc: ${sz} dp"
            }
            override fun onStartTrackingTouch(s: SeekBar?) = Unit
            override fun onStopTrackingTouch(s: SeekBar?) = Unit
        })
        card.addView(seek)
        card.addView(rgMode)

        val chkBarVis = CheckBox(context).apply {
            text = "Hien thanh cong cu noi (tat de gon man)"
            isChecked = draftBarVisible
            setTextColor(Color.parseColor("#E2E8F0"))
            textSize = 12f
            setOnCheckedChangeListener { _, checked -> draftBarVisible = checked }
        }
        card.addView(chkBarVis)

        val chkRec = CheckBox(context).apply {
            text = "Ghi & tu luu Macro khi chay (REC)"
            isChecked = draftRecOnRun
            setTextColor(Color.parseColor("#FCA5A5"))
            textSize = 12f
            setOnCheckedChangeListener { _, checked -> draftRecOnRun = checked }
        }
        card.addView(chkRec)

        bindSlotToPopup(allSlots[0])

        val btnRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12) }
        }
        btnRow.addView(TextView(context).apply {
            text = "HUY"
            setTextColor(Color.parseColor("#FDA4AF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(14), dp(8), dp(14), dp(8))
            setOnClickListener { dismissStepPopup() }
        })
        btnRow.addView(TextView(context).apply {
            text = "LUU"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTypeface(typeface, Typeface.BOLD)
            background = roundedBg("#0284C7", 10)
            setPadding(dp(18), dp(8), dp(18), dp(8))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { leftMargin = dp(10) }
            setOnClickListener {
                val chosenMode = when (rgMode.checkedRadioButtonId) {
                    rbTap.id -> ClickerPreferences.TRIGGER_MODE_TAP
                    rbToggle.id -> ClickerPreferences.TRIGGER_MODE_TOGGLE
                    else -> ClickerPreferences.TRIGGER_MODE_HOLD
                }
                val chosenMacroId = if (spMacro.selectedItemPosition > 0) {
                    savedList.getOrNull(spMacro.selectedItemPosition - 1)?.id
                } else null
                val updated = draftSlot.copy(
                    name = edtName.text.toString().trim().ifEmpty { draftSlot.name }.take(12),
                    enabled = chkShow.isChecked,
                    locked = chkLock.isChecked,
                    mode = chosenMode,
                    macroProfileId = chosenMacroId
                )
                dismissStepPopup()
                onSave(updated, draftBarVisible, draftRecOnRun)
            }
        })
        card.addView(btnRow)
        cardScroll.addView(card)
        scrim.addView(cardScroll)

        val primaryType = overlayWindowType()
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            primaryType,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }

        val added = runCatching { wm.addView(scrim, params) }.isSuccess
        if (!added) {
            params.type = if (primaryType == WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY) {
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
            } else {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            }
            if (runCatching { wm.addView(scrim, params) }.isSuccess) {
                popupView = scrim
            }
        } else {
            popupView = scrim
        }
    }

    fun setRunning(isRun: Boolean) {
        if (isRun) dismissStepPopup()
        val wasCountingDown = countingDown
        countingDown = false
        running = isRun
        if (!isRun) activeTriggerId = null
        triggerEntries.values.forEach { entry ->
            entry.view.updateState(entry.slot.name, entry.slot.locked, running && activeTriggerId == entry.slot.id)
        }
        updateVisuals()
        if (!isRun && wasCountingDown) {
            tvTapCount?.let { tv ->
                tv.text = "0"
                tv.setTextColor(colorIdle)
            }
        }
    }

    fun updateTapStatus(okCount: Long, failCount: Long, lastOk: Boolean) {
        tvTapCount?.let { tv ->
            tv.text = if (lastOk) okCount.toString() else "!${failCount}"
            tv.setTextColor(if (lastOk) colorOk else colorFail)
        }
    }

    fun refreshRadius(radius: Float) {
        radiusPx = radius
        targets.forEach { entry ->
            val oldW = if (entry.view.width > 0) entry.view.width else entry.params.width
            val oldH = if (entry.view.height > 0) entry.view.height else entry.params.height
            val cx = entry.params.x + oldW / 2f
            val cy = entry.params.y + oldH / 2f
            val box = boxSize(radius)
            entry.view.update(entry.id, radius, running, macroMode)
            entry.params.width = box
            entry.params.height = box
            entry.params.x = (cx - box / 2f).roundToInt()
            entry.params.y = (cy - box / 2f).roundToInt()
            runCatching { wm.updateViewLayout(entry.view, entry.params) }
        }
        refreshCachedCenters()
    }

    fun updateOrderIcon(order: Boolean) {
        randomOrder = order
        if (macroMode) {
            btnOrder?.text = "M"
            btnOrder?.background = roundedBg("#4F46E5", 10)
        } else {
            btnOrder?.text = if (order) "🎲" else "➡️"
            btnOrder?.background = roundedBg(if (order) "#2563EB" else "#1E293B", 10)
        }
    }

    fun showStepPopup(
        stepIndex: Int,
        step: ClickerPreferences.MacroStep,
        onSave: (ClickerPreferences.MacroStep) -> Unit
    ) {
        dismissStepPopup()
        if (!visible || running || countingDown) return

        val scrim = FrameLayout(context).apply {
            setBackgroundColor(Color.parseColor("#8C000000"))
            isClickable = true
            setOnClickListener { dismissStepPopup() }
        }

        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(16))
            background = roundedBg("#1E293B", 16, "#475569")
            isClickable = true
            layoutParams = FrameLayout.LayoutParams(dp(296), FrameLayout.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.CENTER
            }
        }

        val headerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val badge = TextView(context).apply {
            text = (stepIndex + 1).toString()
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTypeface(typeface, Typeface.BOLD)
            background = roundedBg("#4F46E5", 14, "#FFFFFF")
            layoutParams = LinearLayout.LayoutParams(dp(28), dp(28))
        }
        val title = TextView(context).apply {
            text = "Cai dat Buoc ${stepIndex + 1}"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setTypeface(typeface, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { leftMargin = dp(10) }
        }
        headerRow.addView(badge); headerRow.addView(title)
        card.addView(headerRow)

        fun popupLabel(t: String, topDp: Int): TextView = TextView(context).apply {
            text = t
            setTextColor(Color.parseColor("#CBD5E1"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(topDp) }
        }

        fun popupInput(value: Long, hintText: String): EditText = EditText(context).apply {
            setText(value.toString())
            hint = hintText
            inputType = InputType.TYPE_CLASS_NUMBER
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#94A3B8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = roundedBg("#0F172A", 10, "#475569")
        }

        fun pairRow(left: View, right: View): LinearLayout = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(6) }
            left.layoutParams = LinearLayout.LayoutParams(0, dp(42), 1f)
            right.layoutParams = LinearLayout.LayoutParams(0, dp(42), 1f).apply { leftMargin = dp(10) }
            addView(left); addView(right)
        }

        card.addView(popupLabel("Thoi gian tre sau buoc nay (Min - Max ms, tu 0):", 12))
        val edtMinD = popupInput(step.minDelayMs, "Tre Min")
        val edtMaxD = popupInput(step.maxDelayMs, "Tre Max")
        card.addView(pairRow(edtMinD, edtMaxD))

        card.addView(popupLabel("Thoi gian cham (Toi thieu - Toi da ms, tu 10):", 12))
        val edtMinH = popupInput(step.minHoldMs, "Cham Min")
        val edtMaxH = popupInput(step.maxHoldMs, "Cham Max")
        card.addView(pairRow(edtMinH, edtMaxH))

        val btnRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(16) }
        }
        val btnCancel = TextView(context).apply {
            text = "HUY"
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#FDA4AF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(14), dp(8), dp(14), dp(8))
            setOnClickListener { dismissStepPopup() }
        }
        val btnOk = TextView(context).apply {
            text = "LUU"
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTypeface(typeface, Typeface.BOLD)
            background = roundedBg("#4F46E5", 10)
            setPadding(dp(18), dp(8), dp(18), dp(8))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { leftMargin = dp(10) }
            setOnClickListener {
                val minD = edtMinD.text.toString().toLongOrNull() ?: step.minDelayMs
                val maxD = edtMaxD.text.toString().toLongOrNull() ?: minD
                val minH = edtMinH.text.toString().toLongOrNull() ?: step.minHoldMs
                val maxH = edtMaxH.text.toString().toLongOrNull() ?: max(minH, 25L)
                dismissStepPopup()
                onSave(ClickerPreferences.MacroStep(minD, maxD, minH, maxH).normalized())
            }
        }
        btnRow.addView(btnCancel); btnRow.addView(btnOk)
        card.addView(btnRow)
        scrim.addView(card)

        val primaryType = overlayWindowType()
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            primaryType,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }

        val added = runCatching { wm.addView(scrim, params) }.isSuccess
        if (!added) {
            params.type = if (primaryType == WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY) {
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
            } else {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            }
            if (runCatching { wm.addView(scrim, params) }.isSuccess) {
                popupView = scrim
            }
        } else {
            popupView = scrim
        }
    }

    fun dismissStepPopup() {
        popupView?.let { v ->
            runCatching { wm.removeView(v) }
        }
        popupView = null
    }

    fun refreshCachedCenters(): List<PointF> {
        val loc = IntArray(2)
        val list = targets.map { entry ->
            if (entry.view.visibility == View.VISIBLE && entry.view.width > 0 && entry.view.height > 0) {
                entry.view.getLocationOnScreen(loc)
                PointF(loc[0] + entry.view.width / 2f, loc[1] + entry.view.height / 2f)
            } else {
                PointF(entry.params.x + entry.params.width / 2f, entry.params.y + entry.params.height / 2f)
            }
        }
        cachedCenters = list
        return list
    }

    fun getTargetCenters(): List<PointF> = cachedCenters

    fun clampToBounds(maxW: Int, maxH: Int) {
        barView?.let { bar ->
            val p = bar.layoutParams as? WindowManager.LayoutParams
            if (p != null) {
                val bw = if (bar.width > 0) bar.width else dp(52)
                val bh = if (bar.height > 0) bar.height else dp(260)
                p.x = p.x.coerceIn(0, (maxW - bw).coerceAtLeast(0))
                p.y = p.y.coerceIn(0, (maxH - bh).coerceAtLeast(0))
                runCatching { wm.updateViewLayout(bar, p) }
            }
        }
        targets.forEach { entry ->
            val w = entry.params.width
            val h = entry.params.height
            entry.params.x = entry.params.x.coerceIn(0, (maxW - w).coerceAtLeast(0))
            entry.params.y = entry.params.y.coerceIn(0, (maxH - h).coerceAtLeast(0))
            runCatching { wm.updateViewLayout(entry.view, entry.params) }
        }
        triggerEntries.values.forEach { entry ->
            entry.params.x = entry.params.x.coerceIn(0, (maxW - entry.params.width).coerceAtLeast(0))
            entry.params.y = entry.params.y.coerceIn(0, (maxH - entry.params.height).coerceAtLeast(0))
            runCatching { wm.updateViewLayout(entry.view, entry.params) }
        }
        refreshCachedCenters()
    }

    private fun overlayWindowType(): Int =
        if (Settings.canDrawOverlays(context)) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY

    private fun interactiveFlags(): Int =
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_SPLIT_TOUCH or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS

    private fun passThroughFlags(): Int =
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS

    private fun boxSize(radius: Float): Int = max(dp(48), (radius * 2f + dp(16)).roundToInt())

    @SuppressLint("ClickableViewAccessibility")
    private fun createControlBar() {
        val bar = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(6), dp(6), dp(6), dp(6))
            background = roundedBg("#F20F172A", 16, "#334155")
        }
        val primaryType = overlayWindowType()
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            primaryType,
            interactiveFlags(),
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(16)
            y = dp(160)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        val drag = makeBtn("⠿", "#00000000", "#94A3B8", bottomMarginDp = 2)
        var ix = 0; var iy = 0; var tx = 0f; var ty = 0f
        drag.setOnTouchListener { _, ev ->
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> { ix = params.x; iy = params.y; tx = ev.rawX; ty = ev.rawY; true }
                MotionEvent.ACTION_MOVE -> {
                    params.x = ix + (ev.rawX - tx).roundToInt()
                    params.y = iy + (ev.rawY - ty).roundToInt()
                    runCatching { wm.updateViewLayout(bar, params) }
                    true
                }
                else -> false
            }
        }
        bar.addView(drag)

        val collapse = makeBtn(if (barCollapsed) "▼" else "▲", "#1E293B", "#7DD3FC", bottomMarginDp = 3).apply {
            setOnClickListener {
                val nextCollapsed = !barCollapsed
                syncBarCollapsed(nextCollapsed)
                onBarCollapsedChanged(nextCollapsed)
            }
        }
        btnCollapse = collapse
        bar.addView(collapse)

        val body = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            visibility = if (barCollapsed) View.GONE else View.VISIBLE
        }
        barBody = body

        val play = makeBtn("▶", "#16A34A", "#FFFFFF").apply {
            setOnTouchListener { v, ev ->
                when (ev.action) {
                    MotionEvent.ACTION_DOWN -> {
                        if (!running && !countingDown) prewarmForStart()
                        true
                    }
                    MotionEvent.ACTION_UP -> {
                        val inside = ev.x >= 0f && ev.x <= v.width && ev.y >= 0f && ev.y <= v.height
                        if (inside) {
                            v.performClick()
                            onToggleRun()
                        } else if (!running && !countingDown) {
                            cancelPrewarm()
                        }
                        true
                    }
                    MotionEvent.ACTION_CANCEL -> {
                        if (!running && !countingDown) cancelPrewarm()
                        false
                    }
                    else -> false
                }
            }
        }
        btnPlayPause = play; body.addView(play)

        val add = makeBtn("+", "#1E293B", "#F8FAFC").apply {
            setOnClickListener { if (!running && !countingDown) addPointInternal(notifyService = true) }
        }
        btnAdd = add; body.addView(add)

        val rem = makeBtn("-", "#1E293B", "#F8FAFC").apply {
            setOnClickListener { if (!running && !countingDown) removePointInternal(notifyService = true) }
        }
        btnRemove = rem; body.addView(rem)

        val ord = makeBtn(
            if (macroMode) "M" else if (randomOrder) "🎲" else "➡️",
            if (macroMode) "#4F46E5" else if (randomOrder) "#2563EB" else "#1E293B",
            "#FFFFFF"
        ).apply {
            setOnClickListener { updateOrderIcon(onToggleOrder()) }
        }
        btnOrder = ord; body.addView(ord)

        val recBtn = makeBtn("REC", if (recordOnRun) "#DC2626" else "#1E293B", if (recordOnRun) "#FFFFFF" else "#FCA5A5").apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
            setTypeface(typeface, Typeface.BOLD)
            setOnClickListener { onToggleRecordOnRun() }
        }
        btnRec = recBtn; body.addView(recBtn)

        val anyTrigEnabled = triggerSlots.any { it.enabled }
        val trig = makeBtn("◎", if (anyTrigEnabled) "#0284C7" else "#1E293B", "#FFFFFF").apply {
            setOnClickListener { onTriggerSettingsRequested() }
        }
        btnTriggerCfg = trig; body.addView(trig)

        val hideBar = makeBtn("⊘", "#1E293B", "#E2E8F0").apply {
            setOnClickListener { onHideBarRequested() }
        }
        body.addView(hideBar)

        val gear = makeBtn("⚙", "#1E293B", "#CBD5E1").apply {
            setOnClickListener {
                dismissStepPopup()
                runCatching {
                    val intent = Intent(context, MainActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    }
                    context.startActivity(intent)
                }
            }
        }
        body.addView(gear)

        val close = makeBtn("✕", "#4C0519", "#FDA4AF", bottomMarginDp = 3).apply {
            setOnClickListener { onCloseRequested() }
        }
        body.addView(close)

        val counter = TextView(context).apply {
            text = "0"
            maxLines = 1
            setTextColor(Color.parseColor("#94A3B8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dp(34), dp(18))
        }
        tvTapCount = counter
        body.addView(counter)

        bar.addView(body)
        barView = bar
        val added = runCatching { wm.addView(bar, params) }.isSuccess
        if (!added) {
            params.type = if (primaryType == WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY) {
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
            } else {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            }
            runCatching { wm.addView(bar, params) }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun addPointInternal(notifyService: Boolean) {
        if (targets.size >= MAX_POINTS) return
        val id = targets.size + 1
        val size = boxSize(radiusPx)
        val locked = running || countingDown
        val view = TargetCircleView(context).apply { update(id, radiusPx, running, macroMode) }
        val dm = context.resources.displayMetrics
        val primaryType = overlayWindowType()
        val params = WindowManager.LayoutParams(
            size, size,
            primaryType,
            if (locked) passThroughFlags() else interactiveFlags(),
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (dm.widthPixels / 2 - size / 2 + ((id - 1) * dp(26)) % dp(140) - dp(24))
                .coerceIn(0, (dm.widthPixels - size).coerceAtLeast(0))
            y = (dm.heightPixels / 2 - size / 2 + ((id - 1) * dp(32)) % dp(160))
                .coerceIn(0, (dm.heightPixels - size).coerceAtLeast(0))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        val slopPx = dp(8).toFloat()
        var ix = 0; var iy = 0; var tx = 0f; var ty = 0f; var moved = false
        view.setOnTouchListener { v, ev ->
            if (running || countingDown) return@setOnTouchListener false
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    ix = params.x; iy = params.y; tx = ev.rawX; ty = ev.rawY; moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dist = hypot((ev.rawX - tx).toDouble(), (ev.rawY - ty).toDouble()).toFloat()
                    if (dist >= slopPx) moved = true
                    if (moved) {
                        params.x = ix + (ev.rawX - tx).roundToInt()
                        params.y = iy + (ev.rawY - ty).roundToInt()
                        runCatching { wm.updateViewLayout(view, params) }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved && macroMode) {
                        v.performClick()
                        onStepTapped(id - 1)
                    } else {
                        refreshCachedCenters()
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    refreshCachedCenters()
                    true
                }
                else -> false
            }
        }
        val added = runCatching { wm.addView(view, params) }.isSuccess
        if (!added) {
            params.type = if (primaryType == WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY) {
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
            } else {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            }
            runCatching { wm.addView(view, params) }
        }
        targets.add(TargetEntry(id, view, params))
        refreshCachedCenters()
        view.post { refreshCachedCenters() }
        if (notifyService) onTargetCountChanged(targets.size)
    }

    private fun removePointInternal(notifyService: Boolean) {
        if (targets.size <= 1) return
        val last = targets.removeAt(targets.lastIndex)
        runCatching { wm.removeView(last.view) }
        refreshCachedCenters()
        if (notifyService) onTargetCountChanged(targets.size)
    }

    private fun updateVisuals() {
        btnPlayPause?.text = if (running) "⏸" else "▶"
        btnPlayPause?.background = if (running) bgPlayRun else bgPlayIdle
        syncBarCollapsed(barCollapsed)
        val locked = running || countingDown
        btnAdd?.alpha = if (locked) 0.4f else 1f
        btnRemove?.alpha = if (locked) 0.4f else 1f
        val needWindowUpdate = (locked != targetsPassThrough)
        targetsPassThrough = locked
        targets.forEach { entry ->
            entry.view.update(entry.id, radiusPx, running, macroMode)
            if (needWindowUpdate) {
                entry.view.alpha = if (locked) 0.25f else 1.0f
                entry.params.flags = if (locked) passThroughFlags() else interactiveFlags()
                runCatching { wm.updateViewLayout(entry.view, entry.params) }
            }
        }
        if (locked && needWindowUpdate) refreshCachedCenters()
    }

    private fun makeBtn(label: String, bgHex: String, textHex: String, bottomMarginDp: Int = 3): TextView =
        TextView(context).apply {
            text = label
            setTextColor(Color.parseColor(textHex))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            gravity = Gravity.CENTER
            background = roundedBg(bgHex, 9)
            layoutParams = LinearLayout.LayoutParams(dp(34), dp(34)).apply { bottomMargin = dp(bottomMarginDp) }
        }

    private fun roundedBg(fillHex: String, radDp: Int, strokeHex: String? = null): GradientDrawable =
        GradientDrawable().apply {
            setColor(Color.parseColor(fillHex))
            cornerRadius = dp(radDp).toFloat()
            if (strokeHex != null) setStroke(dp(1), Color.parseColor(strokeHex))
        }

    private fun dp(v: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), context.resources.displayMetrics
    ).roundToInt()

    private class TargetCircleView(context: Context) : View(context) {
        private var id = 1; private var radius = 45f; private var run = false; private var isMacro = false
        private val density = context.resources.displayMetrics.density
        private val coreRadius = 15f * density
        private val colorGreen = Color.parseColor("#16A34A")
        private val colorGreenFill = Color.parseColor("#1F16A34A")
        private val colorBlue = Color.parseColor("#2563EB")
        private val colorBlueFill = Color.parseColor("#1F2563EB")
        private val colorIndigo = Color.parseColor("#4F46E5")
        private val colorIndigoFill = Color.parseColor("#1F4F46E5")
        private val core = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; color = Color.WHITE; strokeWidth = 2f * density
        }
        private val dashed = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = 1.8f * density
            pathEffect = DashPathEffect(floatArrayOf(6f * density, 4f * density), 0f)
        }
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; textAlign = Paint.Align.CENTER; isFakeBoldText = true; textSize = 14f * density
        }

        fun update(n: Int, r: Float, isRun: Boolean, macro: Boolean) {
            id = n; radius = r; run = isRun; isMacro = macro; invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f; val cy = height / 2f
            val strokeColor = if (run) colorGreen else if (isMacro) colorIndigo else colorBlue
            val fillColor = if (run) colorGreenFill else if (isMacro) colorIndigoFill else colorBlueFill
            if (radius > 0f) {
                fill.color = fillColor; dashed.color = strokeColor
                canvas.drawCircle(cx, cy, radius, fill); canvas.drawCircle(cx, cy, radius, dashed)
            }
            core.color = strokeColor
            canvas.drawCircle(cx, cy, coreRadius, core); canvas.drawCircle(cx, cy, coreRadius, border)
            canvas.drawText(id.toString(), cx, cy - (txt.descent() + txt.ascent()) / 2f, txt)
        }
    }

    private class MacroTriggerView(context: Context) : View(context) {
        private var labelText = "MACRO"
        private var locked = false
        private var active = false
        private val density = context.resources.displayMetrics.density

        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = 2.6f * density
        }
        private val dashedRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = 2.2f * density
            pathEffect = DashPathEffect(floatArrayOf(6f * density, 4f * density), 0f)
        }
        private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; textAlign = Paint.Align.CENTER; isFakeBoldText = true
        }
        private val colorBgIdle = Color.parseColor("#BF0F172A")
        private val colorBgActive = Color.parseColor("#D9059669")
        private val colorRingIdle = Color.parseColor("#38BDF8")
        private val colorRingActive = Color.parseColor("#6EE7B7")
        private val colorUnlocked = Color.parseColor("#7DD3FC")

        fun updateState(name: String, isLocked: Boolean, isActive: Boolean) {
            labelText = name.trim().ifEmpty { "MACRO" }.take(12)
            locked = isLocked
            active = isActive
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f
            val cy = height / 2f
            val r = (minOf(width, height) / 2f) - 3f * density
            if (r <= 4f) return

            bgPaint.color = if (active) colorBgActive else colorBgIdle
            canvas.drawCircle(cx, cy, r, bgPaint)

            if (locked || active) {
                ringPaint.color = if (active) colorRingActive else colorRingIdle
                canvas.drawCircle(cx, cy, r, ringPaint)
            } else {
                dashedRingPaint.color = colorUnlocked
                canvas.drawCircle(cx, cy, r, dashedRingPaint)
            }

            // Text-only centered custom name (no icon)
            val maxTextWidth = r * 1.66f
            var fontSize = (r * 0.42f).coerceIn(8f * density, 15f * density)
            labelPaint.textSize = fontSize
            while (fontSize > 8f * density && labelPaint.measureText(labelText) > maxTextWidth) {
                fontSize -= 0.8f * density
                labelPaint.textSize = fontSize
            }
            val textY = cy - (labelPaint.descent() + labelPaint.ascent()) / 2f
            canvas.drawText(labelText, cx, textY, labelPaint)
        }
    }
}

class RandomAutoClickService : AccessibilityService() {
    companion object {
        const val ACTION_APPLY_CONFIG = "com.randomautoclicker.APPLY_CONFIG"
        private const val ORIGIN_BAR = 0
        private const val ORIGIN_TRIGGER_HOLD = 1
        private const val ORIGIN_TRIGGER_TAP = 2
        private const val ORIGIN_TRIGGER_TOGGLE = 3
        var instance: RandomAutoClickService? = null
    }

    private data class RecordedStep(
        val nx: Float,
        val ny: Float,
        val delayMs: Long,
        val holdMs: Long
    )

    private val mainHandler = Handler(Looper.getMainLooper())
    private val clickThread = HandlerThread("AutoClickEngine", Process.THREAD_PRIORITY_URGENT_DISPLAY).apply { start() }
    private val clickHandler = Handler(clickThread.looper)

    @Volatile private var running = false
    @Volatile private var countingDown = false
    @Volatile private var countdownTargetUptimeMs = 0L
    @Volatile private var runOrigin = ORIGIN_BAR
    @Volatile private var activeTriggerId: String? = null
    @Volatile private var activeProfileOverride: ClickerPreferences.SavedMacroProfile? = null
    private val sessionId = AtomicLong(0L)
    private val gestureSeq = AtomicLong(0L)

    // Engine-thread confined state (only accessed on clickHandler)
    private var activeWatchdog: Runnable? = null
    private var seqIndex = 0
    private var tapsInCycle = 0
    private var completedCycles = 0L
    @Volatile private var okTaps = 0L
    @Volatile private var failTaps = 0L
    private var consecutiveCancels = 0
    private var startedAtUptimeMs = 0L
    private var lastUiStatusAtMs = 0L
    private var pendingRecPt: PointF? = null
    private var pendingRecHoldMs: Long = 15L
    private val recordedSteps = mutableListOf<RecordedStep>()

    @Volatile private var cachedBounds: Pair<Float, Float> = Pair(1080f, 1920f)
    @Volatile private lateinit var cfg: ClickerPreferences.Config
    private var overlay: FloatingOverlayManager? = null

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == ACTION_APPLY_CONFIG) reloadConfig()
        }
    }

    private val uiCountdownTick = object : Runnable {
        override fun run() {
            if (!countingDown) return
            val leftMs = countdownTargetUptimeMs - SystemClock.uptimeMillis()
            if (leftMs <= 40L) return
            val secLeft = ((leftMs + 500L) / 1000L).toInt().coerceAtLeast(1)
            overlay?.setCountdown(secLeft)
            val nextDelay = (leftMs - (secLeft - 1) * 1000L).coerceIn(50L, 1000L)
            mainHandler.postDelayed(this, nextDelay)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        cfg = ClickerPreferences.load(this)
        cachedBounds = screenBounds()
        overlay = FloatingOverlayManager(
            context = this,
            onToggleRun = { if (running || countingDown) stopClicking() else startClicking() },
            onToggleOrder = {
                if (cfg.isMacroMode()) {
                    Toast.makeText(
                        this,
                        "Dang o che do Macro trinh tu · Cham vao tung so (1)(2)... de sua thoi gian",
                        Toast.LENGTH_SHORT
                    ).show()
                    return@FloatingOverlayManager cfg.randomPointOrder
                }
                val next = !cfg.randomPointOrder
                cfg = ClickerPreferences.save(
                    this, cfg.appMode, cfg.macroSteps,
                    cfg.minIntervalMs, cfg.maxIntervalMs, cfg.radiusPx,
                    cfg.minHoldMs, cfg.maxHoldMs, next,
                    cfg.stopMode, cfg.startDelaySec, cfg.runDurationSec, cfg.stopCycles,
                    cfg.antiDetectionEnabled, cfg.antiDetectIntervalJitterMs,
                    cfg.antiDetectRadiusPx, cfg.antiDetectHoldJitterMs,
                    cfg.floatingTriggerEnabled, cfg.floatingTriggerSizeDp,
                    cfg.floatingTriggerMode, cfg.floatingTriggerLocked,
                    cfg.floatingBarVisible, cfg.floatingBarCollapsed,
                    cfg.floatingTriggers, cfg.recordOnRunEnabled
                )
                next
            },
            onStepTapped = { stepIdx -> openStepPopup(stepIdx) },
            onTargetCountChanged = { newCount -> syncMacroStepsCount(newCount) },
            onTriggerDown = { slot -> handleTriggerDown(slot) },
            onTriggerUp = { slot -> handleTriggerUp(slot) },
            onTriggerPositionSaved = { slotId, x, y ->
                ClickerPreferences.saveTriggerPosition(this, slotId, x, y)
                cfg = ClickerPreferences.load(this)
            },
            onTriggerSettingsRequested = { openTriggerPopup() },
            onToggleRecordOnRun = {
                val nextRec = !cfg.recordOnRunEnabled
                cfg = ClickerPreferences.saveRecordOnRun(this, nextRec)
                overlay?.syncRecordOnRun(nextRec)
                Toast.makeText(
                    this,
                    if (nextRec) "REC BAT: Tu ghi & luu Macro khi dung Auto Click" else "REC TAT",
                    Toast.LENGTH_SHORT
                ).show()
            },
            onHideBarRequested = {
                cfg = ClickerPreferences.saveBarVisibleOnly(this, false)
                overlay?.syncTriggers(cfg.floatingTriggers)
                overlay?.syncBarVisibility(false)
                Toast.makeText(
                    this,
                    "Da an thanh cong cu (Chi hien nut noi) · Mo lai trong App",
                    Toast.LENGTH_SHORT
                ).show()
            },
            onBarCollapsedChanged = { collapsed ->
                cfg = ClickerPreferences.saveBarCollapsedOnly(this, collapsed)
            },
            onCloseRequested = { stopClicking(); overlay?.hide() }
        )
        ContextCompat.registerReceiver(this, receiver, IntentFilter(ACTION_APPLY_CONFIG), ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    private fun handleTriggerDown(slot: ClickerPreferences.TriggerSlot) {
        when (slot.mode) {
            ClickerPreferences.TRIGGER_MODE_HOLD -> startImmediateFromTrigger(slot, ORIGIN_TRIGGER_HOLD)
            ClickerPreferences.TRIGGER_MODE_TAP -> {
                if (running && activeTriggerId == slot.id) stopClicking()
                else startImmediateFromTrigger(slot, ORIGIN_TRIGGER_TAP)
            }
            else -> {
                if (running && activeTriggerId == slot.id) stopClicking()
                else startImmediateFromTrigger(slot, ORIGIN_TRIGGER_TOGGLE)
            }
        }
    }

    private fun handleTriggerUp(slot: ClickerPreferences.TriggerSlot) {
        if (runOrigin == ORIGIN_TRIGGER_HOLD && activeTriggerId == slot.id) {
            stopClicking()
        }
    }

    private fun openTriggerPopup() {
        overlay?.showTriggerPopup(cfg) { updatedSlot, barVisible, recOnRun ->
            val nextTriggers = cfg.floatingTriggers.mapIndexed { idx, s ->
                if (s.id == updatedSlot.id) updatedSlot.normalized(idx) else s
            }
            cfg = ClickerPreferences.saveTriggersOnly(this, nextTriggers, barVisible)
            cfg = ClickerPreferences.saveRecordOnRun(this, recOnRun)
            if (!updatedSlot.enabled && activeTriggerId == updatedSlot.id) stopClicking()
            overlay?.syncTriggers(cfg.floatingTriggers)
            overlay?.syncRecordOnRun(cfg.recordOnRunEnabled)
            overlay?.syncBarVisibility(cfg.floatingBarVisible)
            Toast.makeText(
                this,
                "Da luu nut '${updatedSlot.name}' · ${if (cfg.floatingBarVisible) "Co thanh noi" else "Chi nut noi"}",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun openStepPopup(stepIdx: Int) {
        if (!cfg.isMacroMode() || running || countingDown) return
        val steps = cfg.macroSteps.toMutableList()
        while (steps.size <= stepIdx && steps.size < ClickerPreferences.MAX_STEPS) {
            val prev = steps.lastOrNull() ?: ClickerPreferences.MacroStep(110L, 110L, 15L, 25L)
            steps.add(prev)
        }
        val current = steps.getOrNull(stepIdx) ?: return
        overlay?.showStepPopup(stepIdx, current) { updated ->
            val nextList = cfg.macroSteps.toMutableList()
            while (nextList.size <= stepIdx && nextList.size < ClickerPreferences.MAX_STEPS) {
                nextList.add(updated)
            }
            if (stepIdx in nextList.indices) {
                nextList[stepIdx] = updated
            }
            cfg = ClickerPreferences.saveMacroStepsOnly(this, nextList)
            Toast.makeText(
                this,
                "Buoc ${stepIdx + 1}: Tre ${updated.minDelayMs}-${updated.maxDelayMs}ms · Cham ${updated.minHoldMs}-${updated.maxHoldMs}ms",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun syncMacroStepsCount(newCount: Int) {
        if (!cfg.isMacroMode()) return
        val safe = newCount.coerceIn(1, ClickerPreferences.MAX_STEPS)
        val next = cfg.macroSteps.toMutableList()
        while (next.size < safe) {
            val prev = next.lastOrNull() ?: ClickerPreferences.MacroStep(110L, 110L, 15L, 25L)
            next.add(prev)
        }
        while (next.size > safe) {
            next.removeAt(next.lastIndex)
        }
        cfg = ClickerPreferences.saveMacroStepsOnly(this, next)
    }

    fun toggleOverlay() {
        val mgr = overlay ?: return
        cfg = ClickerPreferences.load(this)
        cachedBounds = screenBounds()
        if (mgr.isOverlayVisible()) { stopClicking(); mgr.hide() }
        else mgr.show(
            cfg.effectiveRadiusPx(), cfg.randomPointOrder, cfg.isMacroMode(), cfg.macroSteps.size,
            cfg.floatingTriggers, cfg.floatingBarVisible, cfg.floatingBarCollapsed, cfg.recordOnRunEnabled
        )
    }

    fun reloadConfig() {
        cfg = ClickerPreferences.load(this)
        overlay?.refreshRadius(cfg.effectiveRadiusPx())
        overlay?.syncModeAndTargets(cfg.isMacroMode(), cfg.macroSteps.size)
        overlay?.syncTriggers(cfg.floatingTriggers)
        overlay?.syncRecordOnRun(cfg.recordOnRunEnabled)
        overlay?.syncBarVisibility(cfg.floatingBarVisible)
        overlay?.syncBarCollapsed(cfg.floatingBarCollapsed)
        overlay?.updateOrderIcon(cfg.randomPointOrder)
    }

    private fun startImmediateFromTrigger(slot: ClickerPreferences.TriggerSlot, origin: Int) {
        val activeSession = sessionId.incrementAndGet()
        gestureSeq.incrementAndGet()
        mainHandler.removeCallbacks(uiCountdownTick)
        clickHandler.removeCallbacksAndMessages(null)
        val boundProfile = slot.macroProfileId?.let { mid ->
            ClickerPreferences.loadLibrary(this).firstOrNull { it.id == mid }
        }
        activeProfileOverride = boundProfile
        activeTriggerId = slot.id
        runOrigin = origin
        countingDown = false
        running = true
        overlay?.setActiveTrigger(slot.id)
        clickHandler.postAtFrontOfQueue {
            if (running && sessionId.get() == activeSession) {
                beginActualClickingOnEngine(activeSession)
            }
        }
    }

    private fun startClicking() {
        val activeSession = sessionId.incrementAndGet()
        gestureSeq.incrementAndGet()
        mainHandler.removeCallbacks(uiCountdownTick)
        clickHandler.removeCallbacksAndMessages(null)
        activeProfileOverride = null
        activeTriggerId = null
        runOrigin = ORIGIN_BAR
        overlay?.setActiveTrigger(null)

        val delaySec = cfg.startDelaySec
        if (delaySec > 0L) {
            val deadline = SystemClock.uptimeMillis() + delaySec * 1000L
            countdownTargetUptimeMs = deadline
            running = false
            countingDown = true
            overlay?.setCountdown(delaySec.toInt())
            mainHandler.postDelayed(uiCountdownTick, 1000L)
            clickHandler.postAtTime({
                if (countingDown && sessionId.get() == activeSession) {
                    beginActualClickingOnEngine(activeSession)
                }
            }, deadline)
        } else {
            countingDown = false
            running = true
            clickHandler.postAtFrontOfQueue {
                if (running && sessionId.get() == activeSession) {
                    beginActualClickingOnEngine(activeSession)
                }
            }
        }
    }

    private fun beginActualClickingOnEngine(activeSession: Long) {
        if (sessionId.get() != activeSession) return
        activeWatchdog = null
        seqIndex = 0
        tapsInCycle = 0
        completedCycles = 0L
        okTaps = 0L
        failTaps = 0L
        consecutiveCancels = 0
        pendingRecPt = null
        recordedSteps.clear()
        countingDown = false
        running = true
        startedAtUptimeMs = SystemClock.uptimeMillis()
        lastUiStatusAtMs = startedAtUptimeMs

        // Dispatch Tap #1 immediately BEFORE updating overlay UI so zero rendering stalls the first shot
        executeTapOnEngine(activeSession)

        val activeCfg = cfg
        val useDurationStop = (runOrigin == ORIGIN_BAR || runOrigin == ORIGIN_TRIGGER_TOGGLE) &&
            activeCfg.stopMode == ClickerPreferences.MODE_DURATION &&
            activeCfg.runDurationSec > 0L
        if (useDurationStop) {
            val stopDeadline = startedAtUptimeMs + activeCfg.runDurationSec * 1000L
            clickHandler.postAtTime({
                if (running && sessionId.get() == activeSession) {
                    mainHandler.post {
                        if (sessionId.get() == activeSession) {
                            stopClicking()
                            Toast.makeText(
                                this@RandomAutoClickService,
                                "Da het gio bat tu dong (${activeCfg.runDurationSec}s)",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                }
            }, stopDeadline)
        }

        mainHandler.postDelayed({
            if (running && sessionId.get() == activeSession) {
                overlay?.setRunning(true)
            }
        }, 35L)
    }

    private fun flushRecordedRunMacroIfNeeded(wasBarOrigin: Boolean) {
        if (!wasBarOrigin || !cfg.recordOnRunEnabled) {
            recordedSteps.clear()
            return
        }
        val snapshot = synchronized(recordedSteps) {
            if (recordedSteps.isEmpty()) emptyList()
            else recordedSteps.toList().also { recordedSteps.clear() }
        }
        if (snapshot.isEmpty()) return

        val c = cfg
        val (w, h) = cachedBounds
        val orient = if (w > h) "landscape" else "portrait"
        val timeTag = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        val name = "Ban ghi ${timeTag} (${snapshot.size} buoc)"
        val steps = snapshot.map { ClickerPreferences.MacroStep(it.delayMs, it.delayMs, it.holdMs, it.holdMs).normalized() }
        val pts = snapshot.map { ClickerPreferences.NormalizedPoint(it.nx, it.ny).clamped() }
        val profile = ClickerPreferences.SavedMacroProfile(
            id = "rec-${System.currentTimeMillis()}-${Random.nextInt(100, 999)}",
            name = name,
            appMode = ClickerPreferences.APP_MODE_MACRO,
            macroSteps = steps,
            minIntervalMs = c.minIntervalMs,
            maxIntervalMs = c.maxIntervalMs,
            minHoldMs = c.minHoldMs,
            maxHoldMs = c.maxHoldMs,
            radiusPx = c.radiusPx,
            antiDetectionEnabled = c.antiDetectionEnabled,
            floatingTriggerSizeDp = c.floatingTriggerSizeDp,
            floatingTriggerMode = c.floatingTriggerMode,
            orientation = orient,
            normalizedPoints = pts
        )
        val updated = (listOf(profile) + ClickerPreferences.loadLibrary(this)).take(50)
        ClickerPreferences.saveLibrary(this, updated)
        mainHandler.post {
            Toast.makeText(this, "Da tu luu '${name}' (co the doi ten trong App)", Toast.LENGTH_SHORT).show()
        }
    }

    private fun stopClicking() {
        val wasBar = runOrigin == ORIGIN_BAR
        running = false
        countingDown = false
        runOrigin = ORIGIN_BAR
        activeTriggerId = null
        activeProfileOverride = null
        countdownTargetUptimeMs = 0L
        sessionId.incrementAndGet()
        gestureSeq.incrementAndGet()
        mainHandler.removeCallbacks(uiCountdownTick)
        clickHandler.removeCallbacksAndMessages(null)
        flushRecordedRunMacroIfNeeded(wasBar)
        val finalOk = okTaps
        val finalFail = failTaps
        val updateUi = Runnable {
            overlay?.setRunning(false)
            if (finalOk > 0L || finalFail > 0L) {
                overlay?.updateTapStatus(finalOk, finalFail, true)
            }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            updateUi.run()
        } else {
            mainHandler.post(updateUi)
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        cachedBounds = screenBounds()
        overlay?.clampToBounds(cachedBounds.first.roundToInt(), cachedBounds.second.roundToInt())
    }

    private fun screenBounds(): Pair<Float, Float> {
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val b = wm.maximumWindowMetrics.bounds
            Pair((b.width() - 4).coerceAtLeast(100).toFloat(), (b.height() - 4).coerceAtLeast(100).toFloat())
        } else {
            val pt = android.graphics.Point()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealSize(pt)
            Pair((pt.x - 4).coerceAtLeast(100).toFloat(), (pt.y - 4).coerceAtLeast(100).toFloat())
        }
    }

    private fun executeTapOnEngine(activeSession: Long) {
        if (!running || sessionId.get() != activeSession) return
        val activeCfg = cfg
        val overrideProfile = activeProfileOverride
        val checkDuration = (runOrigin == ORIGIN_BAR || runOrigin == ORIGIN_TRIGGER_TOGGLE) &&
            activeCfg.stopMode == ClickerPreferences.MODE_DURATION
        if (checkDuration &&
            (SystemClock.uptimeMillis() - startedAtUptimeMs) >= activeCfg.runDurationSec * 1000L
        ) {
            mainHandler.post {
                if (sessionId.get() == activeSession) {
                    stopClicking()
                    Toast.makeText(this@RandomAutoClickService, "Da het gio chay tu dong", Toast.LENGTH_SHORT).show()
                }
            }
            return
        }

        val (maxW, maxH) = cachedBounds
        val centers: List<PointF> = if (overrideProfile != null && overrideProfile.normalizedPoints.isNotEmpty()) {
            overrideProfile.normalizedPoints.map { np ->
                PointF((np.x * maxW).coerceIn(4f, maxW), (np.y * maxH).coerceIn(4f, maxH))
            }
        } else {
            overlay?.getTargetCenters().orEmpty()
        }

        if (centers.isEmpty()) {
            mainHandler.post { if (sessionId.get() == activeSession) stopClicking() }
            return
        }

        val isMacro = overrideProfile?.let { it.appMode == ClickerPreferences.APP_MODE_MACRO } ?: activeCfg.isMacroMode()
        val chosenIdx = if (!isMacro && overrideProfile == null && activeCfg.randomPointOrder && centers.size > 1) {
            Random.nextInt(centers.size)
        } else {
            val i = seqIndex % centers.size
            seqIndex = (i + 1) % centers.size
            i
        }
        val pt = centers[chosenIdx]

        val baseRadius = overrideProfile?.radiusPx ?: activeCfg.radiusPx
        val antiOn = overrideProfile?.antiDetectionEnabled ?: activeCfg.antiDetectionEnabled
        val effectiveRad = if (antiOn) max(baseRadius, activeCfg.antiDetectRadiusPx) else baseRadius
        val tap = sampleCircle(pt.x, pt.y, effectiveRad)
        val startX = tap.x.coerceIn(4f, maxW)
        val startY = tap.y.coerceIn(4f, maxH)

        val steps = overrideProfile?.macroSteps ?: activeCfg.macroSteps
        val minHoldDef = overrideProfile?.minHoldMs ?: activeCfg.minHoldMs
        val maxHoldDef = overrideProfile?.maxHoldMs ?: activeCfg.maxHoldMs
        val holdMs = if (isMacro) {
            val step = steps.getOrNull(chosenIdx)
            if (step != null) sampleHoldRangeWithAntiDetect(step.minHoldMs, step.maxHoldMs, activeCfg, antiOn)
            else sampleHoldRangeWithAntiDetect(minHoldDef, maxHoldDef, activeCfg, antiOn)
        } else {
            sampleHoldRangeWithAntiDetect(minHoldDef, maxHoldDef, activeCfg, antiOn)
        }

        pendingRecPt = PointF(startX / maxW, startY / maxH)
        pendingRecHoldMs = holdMs

        val path = Path().apply { moveTo(startX, startY) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, holdMs))
            .build()

        val token = gestureSeq.incrementAndGet()
        activeWatchdog?.let { clickHandler.removeCallbacks(it) }
        val watchdog = Runnable {
            if (running && sessionId.get() == activeSession && gestureSeq.get() == token) {
                onGestureDoneOnEngine(activeSession, token, centers.size, chosenIdx, succeeded = false)
            }
        }
        activeWatchdog = watchdog

        val dispatched = dispatchGesture(gesture, object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                onGestureDoneOnEngine(activeSession, token, centers.size, chosenIdx, succeeded = true)
            }

            override fun onCancelled(gestureDescription: GestureDescription?) {
                onGestureDoneOnEngine(activeSession, token, centers.size, chosenIdx, succeeded = false)
            }
        }, clickHandler)

        if (dispatched) {
            clickHandler.postDelayed(watchdog, holdMs + 220L)
        } else {
            activeWatchdog = null
            onGestureDoneOnEngine(activeSession, token, centers.size, chosenIdx, succeeded = false)
        }
    }

    private fun onGestureDoneOnEngine(
        activeSession: Long,
        token: Long,
        centersCount: Int,
        stepIdx: Int,
        succeeded: Boolean
    ) {
        if (!running || sessionId.get() != activeSession || gestureSeq.get() != token) return
        gestureSeq.incrementAndGet()
        activeWatchdog?.let { clickHandler.removeCallbacks(it) }
        activeWatchdog = null

        val activeCfg = cfg
        val overrideProfile = activeProfileOverride
        val isMacro = overrideProfile?.let { it.appMode == ClickerPreferences.APP_MODE_MACRO } ?: activeCfg.isMacroMode()
        val antiOn = overrideProfile?.antiDetectionEnabled ?: activeCfg.antiDetectionEnabled
        val steps = overrideProfile?.macroSteps ?: activeCfg.macroSteps
        val minIntDef = overrideProfile?.minIntervalMs ?: activeCfg.minIntervalMs
        val maxIntDef = overrideProfile?.maxIntervalMs ?: activeCfg.maxIntervalMs

        val sampledWaitMs = if (isMacro) {
            val step = steps.getOrNull(stepIdx)
            if (step != null) sampleDelayRangeWithAntiDetect(step.minDelayMs, step.maxDelayMs, activeCfg, antiOn)
            else sampleDelayRangeWithAntiDetect(minIntDef, maxIntDef, activeCfg, antiOn)
        } else {
            sampleDelayRangeWithAntiDetect(minIntDef, maxIntDef, activeCfg, antiOn)
        }

        if (succeeded) {
            if (runOrigin == ORIGIN_BAR && activeCfg.recordOnRunEnabled) {
                val pt = pendingRecPt
                if (pt != null) {
                    synchronized(recordedSteps) {
                        if (recordedSteps.size < ClickerPreferences.MAX_STEPS) {
                            recordedSteps.add(RecordedStep(pt.x, pt.y, sampledWaitMs, pendingRecHoldMs))
                        }
                    }
                }
            }
            consecutiveCancels = 0
            okTaps += 1L
            tapsInCycle += 1
            if (tapsInCycle >= centersCount) {
                tapsInCycle = 0
                completedCycles += 1L
                if (runOrigin == ORIGIN_TRIGGER_TAP) {
                    val okSnapshot = okTaps
                    val failSnapshot = failTaps
                    mainHandler.post {
                        overlay?.updateTapStatus(okSnapshot, failSnapshot, true)
                        if (sessionId.get() == activeSession) stopClicking()
                    }
                    return
                }
                if (runOrigin != ORIGIN_TRIGGER_HOLD &&
                    activeCfg.stopMode == ClickerPreferences.MODE_CYCLES &&
                    completedCycles >= activeCfg.stopCycles
                ) {
                    val okSnapshot = okTaps
                    val failSnapshot = failTaps
                    mainHandler.post {
                        overlay?.updateTapStatus(okSnapshot, failSnapshot, true)
                        if (sessionId.get() == activeSession) {
                            stopClicking()
                            Toast.makeText(this@RandomAutoClickService, "Da hoan thanh ${activeCfg.stopCycles} vong", Toast.LENGTH_SHORT).show()
                        }
                    }
                    return
                }
            }
        } else {
            consecutiveCancels += 1
            failTaps += 1L
        }

        val waitMs = if (succeeded) {
            sampledWaitMs
        } else if (okTaps == 0L && consecutiveCancels == 1) {
            10L
        } else {
            val retryFloor = if (consecutiveCancels >= 2) 220L else 20L
            max(sampledWaitMs, retryFloor)
        }

        if (waitMs <= 0L) {
            clickHandler.post { executeTapOnEngine(activeSession) }
        } else {
            clickHandler.postDelayed({ executeTapOnEngine(activeSession) }, waitMs)
        }

        // Throttle floating bar counter redraws (>= 300ms) so SurfaceFlinger stays at max game FPS
        val nowUi = SystemClock.uptimeMillis()
        if (!succeeded || (nowUi - lastUiStatusAtMs) >= 300L) {
            lastUiStatusAtMs = nowUi
            val okSnapshot = okTaps
            val failSnapshot = failTaps
            mainHandler.post {
                if (running && sessionId.get() == activeSession) {
                    overlay?.updateTapStatus(okSnapshot, failSnapshot, succeeded)
                }
            }
        }
    }

    private fun sampleDelayRangeWithAntiDetect(minMs: Long, maxMs: Long, c: ClickerPreferences.Config, antiOn: Boolean): Long {
        val base = randLong(minMs, maxMs)
        if (!antiOn || c.antiDetectIntervalJitterMs <= 0L) return base
        val jitter = randLong(-c.antiDetectIntervalJitterMs, c.antiDetectIntervalJitterMs)
        return (base + jitter).coerceAtLeast(ClickerPreferences.MIN_INTERVAL_MS)
    }

    private fun sampleHoldRangeWithAntiDetect(minMs: Long, maxMs: Long, c: ClickerPreferences.Config, antiOn: Boolean): Long {
        val base = randLong(minMs, maxMs)
        if (!antiOn || c.antiDetectHoldJitterMs <= 0L) return base
        val jitter = randLong(-c.antiDetectHoldJitterMs, c.antiDetectHoldJitterMs)
        return (base + jitter).coerceAtLeast(ClickerPreferences.MIN_HOLD_MS)
    }

    private fun randLong(min: Long, max: Long): Long = if (max <= min) min else Random.nextLong(min, max + 1L)

    private fun sampleCircle(cx: Float, cy: Float, rPx: Float): PointF {
        if (rPx <= 0f) return PointF(cx, cy)
        val r = sqrt(Random.nextDouble()) * rPx
        val theta = Random.nextDouble() * 2.0 * PI
        return PointF((cx + r * cos(theta)).toFloat(), (cy + r * sin(theta)).toFloat())
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() { stopClicking() }
    override fun onDestroy() {
        super.onDestroy()
        stopClicking()
        overlay?.hide()
        clickThread.quitSafely()
        runCatching { unregisterReceiver(receiver) }
        instance = null
    }
}

class MainActivity : AppCompatActivity() {
    private lateinit var statusBox: LinearLayout
    private lateinit var tvStatusTitle: TextView
    private lateinit var tvStatusDesc: TextView
    private lateinit var btnModeStandard: TextView
    private lateinit var btnModeMacro: TextView
    private lateinit var standardSection: LinearLayout
    private lateinit var macroSection: LinearLayout
    private lateinit var macroStepsContainer: LinearLayout
    private lateinit var tvMacroCount: TextView

    private lateinit var edtMinInt: EditText
    private lateinit var edtMaxInt: EditText
    private lateinit var seekRadius: SeekBar
    private lateinit var edtRadius: EditText
    private lateinit var edtMinHold: EditText
    private lateinit var edtMaxHold: EditText
    private lateinit var edtStartDelaySec: EditText
    private lateinit var rgStopMode: RadioGroup
    private lateinit var rbInfinite: RadioButton
    private lateinit var rbDuration: RadioButton
    private lateinit var rbCycles: RadioButton
    private lateinit var edtDurationSec: EditText
    private lateinit var edtStopCycles: EditText
    private lateinit var chkAntiDetect: CheckBox
    private lateinit var antiDetectPanel: LinearLayout
    private lateinit var edtAntiIntJitter: EditText
    private lateinit var edtAntiRadius: EditText
    private lateinit var edtAntiHoldJitter: EditText
    private lateinit var chkRandomOrder: CheckBox
    private lateinit var chkRecordOnRun: CheckBox
    private lateinit var tvTriggersTitle: TextView
    private lateinit var triggersContainer: LinearLayout
    private lateinit var btnAddTrigger: TextView
    private lateinit var rgDisplayMode: RadioGroup
    private lateinit var rbDisplayBoth: RadioButton
    private lateinit var rbDisplayTriggerOnly: RadioButton
    private lateinit var edtMacroName: EditText
    private lateinit var macroLibraryContainer: LinearLayout
    private lateinit var tvLibraryCount: TextView

    private var currentAppMode: String = ClickerPreferences.APP_MODE_STANDARD
    private val macroStepsDraft = mutableListOf<ClickerPreferences.MacroStep>()
    private val triggersDraft = mutableListOf<ClickerPreferences.TriggerSlot>()
    private val REQ_IMPORT_MACRO = 4009
    private data class StepRowInputs(
        val minD: EditText,
        val maxD: EditText,
        val minH: EditText,
        val maxH: EditText
    )
    private val stepRowInputs = mutableListOf<StepRowInputs>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            buildUi()
            loadToUi()
        } catch (t: Throwable) {
            val errScroll = ScrollView(this).apply {
                setBackgroundColor(Color.parseColor("#FEF2F2"))
                setPadding(dp(16), dp(24), dp(16), dp(24))
            }
            val errTxt = TextView(this).apply {
                text = "Loi khoi tao giao dien:\n${t.stackTraceToString()}"
                setTextColor(Color.parseColor("#991B1B"))
                setTextIsSelectable(true)
            }
            errScroll.addView(errTxt)
            setContentView(errScroll)
        }
    }

    override fun onResume() {
        super.onResume()
        if (!::statusBox.isInitialized || !::chkRandomOrder.isInitialized) return
        refreshStatus()
        val latest = ClickerPreferences.load(this)
        chkRandomOrder.isChecked = latest.randomPointOrder
        chkRecordOnRun.isChecked = latest.recordOnRunEnabled
        triggersDraft.clear()
        triggersDraft.addAll(latest.floatingTriggers)
        renderTriggerSlots()
        if (latest.floatingBarVisible) rgDisplayMode.check(rbDisplayBoth.id)
        else rgDisplayMode.check(rbDisplayTriggerOnly.id)
        if (latest.macroSteps != macroStepsDraft) {
            macroStepsDraft.clear()
            macroStepsDraft.addAll(latest.macroSteps)
            renderMacroStepRows()
        }
        renderMacroLibrary()
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_IMPORT_MACRO && resultCode == Activity.RESULT_OK) {
            val uri = data?.data ?: return
            val fileName = runCatching {
                contentResolver.query(uri, null, null, null, null)?.use { c ->
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (c.moveToFirst() && idx >= 0) c.getString(idx) else null
                }
            }.getOrNull()?.substringBeforeLast(".") ?: "Macro GameSpace"
            val text = runCatching {
                contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: ""
            }.getOrDefault("")
            val imported = ClickerPreferences.parseImportedText(text, fileName)
            if (imported.isEmpty()) {
                Toast.makeText(
                    this,
                    "Khong doc duoc tep nay (neu la tep nhi phan rieng cua Game Space thi hay chon tep .json / .txt)",
                    Toast.LENGTH_LONG
                ).show()
                return
            }
            val next = (imported + ClickerPreferences.loadLibrary(this)).take(50)
            ClickerPreferences.saveLibrary(this, next)
            val first = imported.first()
            ClickerPreferences.applyProfile(this, first)
            loadToUi()
            sendBroadcast(Intent(RandomAutoClickService.ACTION_APPLY_CONFIG).setPackage(packageName))
            RandomAutoClickService.instance?.reloadConfig()
            Toast.makeText(this, "Da nhap ${imported.size} macro · Dang dung: ${first.name}", Toast.LENGTH_SHORT).show()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildUi() {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#F8FAFC"))
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(20))
            background = boxBg("#FFFFFF", "#E2E8F0", 16)
        }

        card.addView(label("Random Auto Clicker", 20f, true, "#0F172A"))
        card.addView(label("Auto Click ngau nhien & Macro trinh tu rieng biet · Thong nhat chong phat hien & hen gio", 13f, false, "#64748B", topDp = 4))

        statusBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(14))
            layoutParams = marginLp(topDp = 16)
        }
        tvStatusTitle = label("", 14f, true, "#0F172A")
        tvStatusDesc = label("", 12f, false, "#475569", topDp = 4)
        statusBox.addView(tvStatusTitle); statusBox.addView(tvStatusDesc)
        card.addView(statusBox)

        card.addView(actionBtn("1. Bat Dich vu Tro nang (Accessibility)", "#0F172A", topDp = 14) {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })

        card.addView(actionBtn("2. Hien / An Thanh dieu khien noi", "#2563EB", topDp = 8) {
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "Vui long cap quyen Hien thi tren ung dung khac", Toast.LENGTH_SHORT).show()
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                return@actionBtn
            }
            val svc = RandomAutoClickService.instance
            if (svc == null) {
                Toast.makeText(this, "Hay bam nut 1 de bat Dich vu Tro nang truoc", Toast.LENGTH_SHORT).show()
                return@actionBtn
            }
            svc.toggleOverlay()
            refreshStatus()
        })

        // Display mode card: Both bar+trigger vs Trigger only (clean FPS screen)
        val displayCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = boxBg("#F8FAFC", "#CBD5E1", 12)
            layoutParams = marginLp(topDp = 12)
        }
        displayCard.addView(label("Che do hien thi tren man hinh game", 13f, true, "#0F172A"))
        rbDisplayBoth = RadioButton(this).apply {
            id = View.generateViewId()
            text = "Hien ca thanh cong cu & nut noi"
            setTextColor(Color.parseColor("#0F172A"))
            textSize = 12f
        }
        rbDisplayTriggerOnly = RadioButton(this).apply {
            id = View.generateViewId()
            text = "Chi hien nut noi (gon man hinh FPS)"
            setTextColor(Color.parseColor("#0369A1"))
            textSize = 12f
        }
        rgDisplayMode = RadioGroup(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = marginLp(topDp = 4)
            addView(rbDisplayBoth); addView(rbDisplayTriggerOnly)
            setOnCheckedChangeListener { _, checkedId ->
                val showBar = checkedId == rbDisplayBoth.id
                val cur = ClickerPreferences.load(this@MainActivity)
                if (cur.floatingBarVisible != showBar) {
                    val saved = ClickerPreferences.saveBarVisibleOnly(this@MainActivity, showBar)
                    if (!showBar) {
                        triggersDraft.clear()
                        triggersDraft.addAll(saved.floatingTriggers)
                        renderTriggerSlots()
                    }
                    sendBroadcast(Intent(RandomAutoClickService.ACTION_APPLY_CONFIG).setPackage(packageName))
                    RandomAutoClickService.instance?.reloadConfig()
                    Toast.makeText(
                        this@MainActivity,
                        if (saved.floatingBarVisible) "Da bat hien thanh cong cu & nut noi" else "Chi hien nut noi (gon man hinh)",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
        displayCard.addView(rgDisplayMode)
        displayCard.addView(label("Co the bam ▲ tren thanh noi de thu gon nho hoac ⊘ de an thanh ngay trong game.", 11f, false, "#64748B", topDp = 2))

        chkRecordOnRun = CheckBox(this).apply {
            text = "Ghi & tu luu Macro khi chay Auto Click (REC)"
            setTextColor(Color.parseColor("#B91C1C"))
            setTypeface(null, Typeface.BOLD)
            textSize = 12f
            layoutParams = marginLp(topDp = 8)
            setOnCheckedChangeListener { _, isChecked ->
                ClickerPreferences.saveRecordOnRun(this@MainActivity, isChecked)
                sendBroadcast(Intent(RandomAutoClickService.ACTION_APPLY_CONFIG).setPackage(packageName))
                RandomAutoClickService.instance?.reloadConfig()
            }
        }
        displayCard.addView(chkRecordOnRun)
        displayCard.addView(actionBtn("Mo Macro Studio (Xoay ngang/doc + Anh nen)", "#0284C7", topDp = 8) {
            startActivity(Intent(this@MainActivity, MacroStudioActivity::class.java))
        })
        card.addView(displayCard)

        // Mode switcher: Standard vs Sequential Macro
        card.addView(label("Chon che do hoat dong", 13f, true, "#475569", topDp = 14))
        val modeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(4), dp(4), dp(4), dp(4))
            background = boxBg("#F1F5F9", "#CBD5E1", 12)
            layoutParams = marginLp(topDp = 6)
        }
        btnModeStandard = TextView(this).apply {
            text = "Auto Click Thuong"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTypeface(typeface, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, dp(40), 1f)
            setOnClickListener { switchAppMode(ClickerPreferences.APP_MODE_STANDARD) }
        }
        btnModeMacro = TextView(this).apply {
            text = "Macro Trinh Tu (1->2->3)"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTypeface(typeface, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, dp(40), 1f).apply { leftMargin = dp(4) }
            setOnClickListener { switchAppMode(ClickerPreferences.APP_MODE_MACRO) }
        }
        modeRow.addView(btnModeStandard); modeRow.addView(btnModeMacro)
        card.addView(modeRow)

        // ===== MACRO LIBRARY & GAME SPACE IMPORTER =====
        val libCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = boxBg("#F8FAFC", "#CBD5E1", 12)
            layoutParams = marginLp(topDp = 12)
        }
        tvLibraryCount = label("Bo luu tru Macro & Doc tep Game Space", 13f, true, "#0F172A")
        libCard.addView(tvLibraryCount)
        libCard.addView(label("Luu ten rieng (vd: 105-10, tap-MK47) hoac nhap tep .json/.txt da xuat. Luu y: Android chan doc truc tiep thu muc /data/data cua Game Space khi chua root.", 11f, false, "#475569", topDp = 3))

        edtMacroName = EditText(this).apply {
            hint = "Ten ban macro (vd: 105-10, tap-MK47)"
            setTextColor(Color.parseColor("#0F172A"))
            setHintTextColor(Color.parseColor("#94A3B8"))
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = boxBg("#FFFFFF", "#CBD5E1", 10)
            layoutParams = marginLp(topDp = 8, heightDp = 42)
        }
        libCard.addView(edtMacroName)

        libCard.addView(actionBtn("Luu ban Macro hien tai vao Thu vien", "#4F46E5", topDp = 8) {
            saveAndApply()
            val cur = ClickerPreferences.load(this)
            val name = edtMacroName.text.toString().trim().ifEmpty { "Macro #${ClickerPreferences.loadLibrary(this).size + 1}" }
            val profile = ClickerPreferences.createProfileFromConfig(name, cur)
            val next = (listOf(profile) + ClickerPreferences.loadLibrary(this)).take(50)
            ClickerPreferences.saveLibrary(this, next)
            edtMacroName.setText("")
            renderMacroLibrary()
            Toast.makeText(this, "Da luu '${profile.name}'", Toast.LENGTH_SHORT).show()
        })

        val ioRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = marginLp(topDp = 8)
        }
        val btnImportFile = TextView(this).apply {
            text = "Doc tep Macro (.json/.txt)"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#0F172A"))
            background = boxBg("#FFFFFF", "#94A3B8", 9)
            layoutParams = LinearLayout.LayoutParams(0, dp(36), 1f)
            setOnClickListener {
                @Suppress("DEPRECATION")
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                    putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/json", "text/plain", "*/*"))
                }
                @Suppress("DEPRECATION")
                runCatching { startActivityForResult(intent, REQ_IMPORT_MACRO) }
                    .onFailure { Toast.makeText(this@MainActivity, "Khong mo duoc trinh chon tep", Toast.LENGTH_SHORT).show() }
            }
        }
        val btnExportLib = TextView(this).apply {
            text = "Xuat / Chia se .json"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#0F172A"))
            background = boxBg("#FFFFFF", "#94A3B8", 9)
            layoutParams = LinearLayout.LayoutParams(0, dp(36), 1f).apply { leftMargin = dp(8) }
            setOnClickListener {
                val json = ClickerPreferences.exportLibraryJson(this@MainActivity)
                val share = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "RandomAutoClicker-Macros.json")
                    putExtra(Intent.EXTRA_TEXT, json)
                }
                startActivity(Intent.createChooser(share, "Xuat / Chia se Macro JSON"))
            }
        }
        ioRow.addView(btnImportFile); ioRow.addView(btnExportLib)
        libCard.addView(ioRow)

        macroLibraryContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = marginLp(topDp = 8)
        }
        libCard.addView(macroLibraryContainer)
        card.addView(libCard)

        var testTapCount = 0
        val testPad = TextView(this).apply {
            text = "O thu nghiem cham tai cho: 0 luot (keo diem so 1 vao day de test)"
            isClickable = true
            isFocusable = true
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(12), dp(12), dp(12))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(Color.parseColor("#1E40AF"))
            background = boxBg("#EFF6FF", "#93C5FD", 12)
            layoutParams = marginLp(topDp = 10)
            setOnTouchListener { v, ev ->
                if (ev.action == MotionEvent.ACTION_DOWN) {
                    testTapCount += 1
                    this.text = "Da nhan ${testTapCount} luot cham · Toa do (${ev.rawX.roundToInt()}, ${ev.rawY.roundToInt()})"
                    v.performClick()
                }
                true
            }
        }
        card.addView(testPad)

        // ===== STANDARD SECTION =====
        standardSection = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = marginLp(topDp = 4)
        }
        standardSection.addView(actionBtn("Nap cau hinh FPS / Macro chuan (104ms · Cham 15-25ms)", "#0F766E", topDp = 10) {
            edtMinInt.setText("104")
            edtMaxInt.setText("104")
            edtRadius.setText("0")
            seekRadius.progress = 0
            edtMinHold.setText("15")
            edtMaxHold.setText("25")
            chkAntiDetect.isChecked = true
            edtAntiIntJitter.setText("12")
            edtAntiRadius.setText("4")
            edtAntiHoldJitter.setText("5")
            saveAndApply()
        })

        standardSection.addView(label("Khoang thoi gian nghi ngau nhien (ms, tu 0 ms)", 14f, true, "#0F172A", topDp = 16))
        edtMinInt = numInput("Min (tu 0 ms)")
        edtMaxInt = numInput("Max (ms)")
        standardSection.addView(twoColRow(edtMinInt, edtMaxInt))

        standardSection.addView(label("Thoi gian cham - giu ngon tay (ms, tu 10 ms)", 14f, true, "#0F172A", topDp = 14))
        edtMinHold = numInput("Cham Min (ms)")
        edtMaxHold = numInput("Cham Max (ms)")
        standardSection.addView(twoColRow(edtMinHold, edtMaxHold))

        chkRandomOrder = CheckBox(this).apply {
            text = "Cham ngau nhien giua cac diem"
            setTextColor(Color.parseColor("#0F172A"))
            layoutParams = marginLp(topDp = 10)
        }
        standardSection.addView(chkRandomOrder)
        card.addView(standardSection)

        // ===== MACRO SEQUENCE SECTION =====
        macroSection = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = boxBg("#EEF2FF", "#C7D2FE", 12)
            layoutParams = marginLp(topDp = 12)
        }
        tvMacroCount = label("Danh sach buoc Macro theo trinh tu", 14f, true, "#1E1B4B")
        macroSection.addView(tvMacroCount)
        macroSection.addView(label("Chay dung thu tu 1->2->3. Chinh truoc o day hoac cham truc tiep vao tung so tren man hinh de mo popup sua nhanh.", 11f, false, "#3730A3", topDp = 3))

        val presetRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = marginLp(topDp = 8)
        }
        val btnPreset2 = TextView(this).apply {
            text = "Mau 15ms -> 110ms"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#312E81"))
            background = boxBg("#FFFFFF", "#A5B4FC", 8)
            layoutParams = LinearLayout.LayoutParams(0, dp(34), 1f)
            setOnClickListener {
                macroStepsDraft.clear()
                macroStepsDraft.add(ClickerPreferences.MacroStep(15L, 15L, 15L, 25L))
                macroStepsDraft.add(ClickerPreferences.MacroStep(110L, 110L, 15L, 25L))
                renderMacroStepRows()
            }
        }
        val btnPreset3 = TextView(this).apply {
            text = "Mau 15 -> 110 -> 110ms"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#312E81"))
            background = boxBg("#FFFFFF", "#A5B4FC", 8)
            layoutParams = LinearLayout.LayoutParams(0, dp(34), 1f).apply { leftMargin = dp(8) }
            setOnClickListener {
                macroStepsDraft.clear()
                macroStepsDraft.add(ClickerPreferences.MacroStep(15L, 15L, 15L, 25L))
                macroStepsDraft.add(ClickerPreferences.MacroStep(110L, 110L, 15L, 25L))
                macroStepsDraft.add(ClickerPreferences.MacroStep(110L, 110L, 15L, 25L))
                renderMacroStepRows()
            }
        }
        presetRow.addView(btnPreset2); presetRow.addView(btnPreset3)
        macroSection.addView(presetRow)

        macroStepsContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = marginLp(topDp = 8)
        }
        macroSection.addView(macroStepsContainer)

        macroSection.addView(actionBtn("+ Them buoc thao tac moi", "#4F46E5", topDp = 10) {
            syncDraftFromStepInputs()
            if (macroStepsDraft.size >= ClickerPreferences.MAX_STEPS) {
                Toast.makeText(this, "Toi da ${ClickerPreferences.MAX_STEPS} buoc", Toast.LENGTH_SHORT).show()
                return@actionBtn
            }
            val last = macroStepsDraft.lastOrNull() ?: ClickerPreferences.MacroStep(110L, 110L, 15L, 25L)
            macroStepsDraft.add(last)
            renderMacroStepRows()
        })
        card.addView(macroSection)

        // ===== UP TO 4 NAMED FLOATING TRIGGER BUTTONS =====
        val triggerCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = boxBg("#F0F9FF", "#7DD3FC", 12)
            layoutParams = marginLp(topDp = 14)
        }
        val trigHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        tvTriggersTitle = label("Nut tron noi kich hoat Macro (1/${ClickerPreferences.MAX_TRIGGERS})", 13f, true, "#0C4A6E").apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        btnAddTrigger = TextView(this).apply {
            text = "+ Them nut"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = boxBg("#0284C7", "#0284C7", 8)
            setPadding(dp(10), dp(6), dp(10), dp(6))
            setOnClickListener {
                if (triggersDraft.size >= ClickerPreferences.MAX_TRIGGERS) {
                    Toast.makeText(this@MainActivity, "Toi da ${ClickerPreferences.MAX_TRIGGERS} nut noi", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val idx = triggersDraft.size
                val newSlot = ClickerPreferences.TriggerSlot(
                    id = "trig-${System.currentTimeMillis()}-${idx + 1}",
                    name = "NUT ${idx + 1}",
                    enabled = true,
                    sizeDp = 68,
                    mode = ClickerPreferences.TRIGGER_MODE_HOLD,
                    locked = false
                )
                triggersDraft.add(newSlot)
                renderTriggerSlots()
            }
        }
        trigHeader.addView(tvTriggersTitle); trigHeader.addView(btnAddTrigger)
        triggerCard.addView(trigHeader)
        triggerCard.addView(label("Moi nut co the doi ten (chi hien ten, khong icon), chon kich thuoc va gan 1 ban Macro rieng tu bo luu tru.", 11f, false, "#0369A1", topDp = 4))

        triggersContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = marginLp(topDp = 8)
        }
        triggerCard.addView(triggersContainer)
        card.addView(triggerCard)

        // ===== SHARED UNIFIED SETTINGS =====
        card.addView(label("Ban kinh cham ngau nhien quanh diem (px)", 14f, true, "#0F172A", topDp = 16))
        seekRadius = SeekBar(this).apply {
            max = 250
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        edtRadius = numInput("px").apply {
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dp(80), dp(48)).apply { leftMargin = dp(10) }
        }
        seekRadius.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                if (fromUser) edtRadius.setText(p.toString())
            }
            override fun onStartTrackingTouch(s: SeekBar?) = Unit
            override fun onStopTrackingTouch(s: SeekBar?) = Unit
        })
        card.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            layoutParams = marginLp(topDp = 8)
            addView(seekRadius); addView(edtRadius)
        })

        card.addView(label("Hen gio bat dau chay (giay, 0 = chay ngay)", 14f, true, "#0F172A", topDp = 16))
        edtStartDelaySec = numInput("Cho truoc khi bat (giay, vi du 3)").apply {
            layoutParams = marginLp(topDp = 6, heightDp = 48)
        }
        card.addView(edtStartDelaySec)

        card.addView(label("Bat trong bao nhieu giay / Dieu kien dung (Chon 1)", 14f, true, "#0F172A", topDp = 16))
        rbInfinite = RadioButton(this).apply { id = View.generateViewId(); text = "Chay vo han"; setTextColor(Color.parseColor("#0F172A")) }
        rbDuration = RadioButton(this).apply { id = View.generateViewId(); text = "Bat trong khoang thoi gian (giay)"; setTextColor(Color.parseColor("#0F172A")) }
        rbCycles = RadioButton(this).apply { id = View.generateViewId(); text = "So vong"; setTextColor(Color.parseColor("#0F172A")) }
        rgStopMode = RadioGroup(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = marginLp(topDp = 6)
            addView(rbInfinite); addView(rbDuration); addView(rbCycles)
        }
        card.addView(rgStopMode)

        edtDurationSec = numInput("Thoi gian bat (giay, vi du 300)").apply {
            layoutParams = marginLp(topDp = 6, heightDp = 48)
        }
        edtStopCycles = numInput("So vong chay (vi du 10)").apply {
            layoutParams = marginLp(topDp = 6, heightDp = 48)
        }
        card.addView(edtDurationSec)
        card.addView(edtStopCycles)

        rgStopMode.setOnCheckedChangeListener { _, checkedId ->
            edtDurationSec.visibility = if (checkedId == rbDuration.id) View.VISIBLE else View.GONE
            edtStopCycles.visibility = if (checkedId == rbCycles.id) View.VISIBLE else View.GONE
        }

        chkAntiDetect = CheckBox(this).apply {
            text = "Chong phat hien (Anti-detection)"
            setTextColor(Color.parseColor("#0F172A"))
            setTypeface(null, Typeface.BOLD)
            layoutParams = marginLp(topDp = 14)
        }
        card.addView(chkAntiDetect)

        antiDetectPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(12))
            background = boxBg("#ECFDF5", "#A7F3D0", 12)
            layoutParams = marginLp(topDp = 6)
        }
        antiDetectPanel.addView(label("Nhieu nhip nghi (±ms), lech toa do toi thieu (px), giu ngon (±ms):", 11f, false, "#065F46"))
        edtAntiIntJitter = numInput("±ms nghi")
        edtAntiRadius = numInput("px lech")
        edtAntiHoldJitter = numInput("±ms giu")
        val antiRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = marginLp(topDp = 6)
            edtAntiIntJitter.layoutParams = LinearLayout.LayoutParams(0, dp(44), 1f)
            edtAntiRadius.layoutParams = LinearLayout.LayoutParams(0, dp(44), 1f).apply { leftMargin = dp(8) }
            edtAntiHoldJitter.layoutParams = LinearLayout.LayoutParams(0, dp(44), 1f).apply { leftMargin = dp(8) }
            addView(edtAntiIntJitter); addView(edtAntiRadius); addView(edtAntiHoldJitter)
        }
        antiDetectPanel.addView(antiRow)
        card.addView(antiDetectPanel)

        chkAntiDetect.setOnCheckedChangeListener { _, isChecked ->
            antiDetectPanel.visibility = if (isChecked) View.VISIBLE else View.GONE
        }

        card.addView(actionBtn("Luu & Ap dung cai dat", "#2563EB", topDp = 18) { saveAndApply() })

        scroll.addView(card)
        setContentView(scroll)
    }

    private fun switchAppMode(mode: String) {
        syncDraftFromStepInputs()
        currentAppMode = mode
        updateModeUi()
        saveAndApply()
    }

    private fun updateModeUi() {
        val isMacro = currentAppMode == ClickerPreferences.APP_MODE_MACRO
        standardSection.visibility = if (isMacro) View.GONE else View.VISIBLE
        macroSection.visibility = if (isMacro) View.VISIBLE else View.GONE

        btnModeStandard.background = if (!isMacro) boxBg("#FFFFFF", "#CBD5E1", 9) else null
        btnModeStandard.setTextColor(Color.parseColor(if (!isMacro) "#0F172A" else "#64748B"))

        btnModeMacro.background = if (isMacro) boxBg("#4F46E5", "#4F46E5", 9) else null
        btnModeMacro.setTextColor(Color.parseColor(if (isMacro) "#FFFFFF" else "#64748B"))
    }

    private fun syncDraftFromStepInputs() {
        if (stepRowInputs.size != macroStepsDraft.size) return
        for (i in stepRowInputs.indices) {
            val row = stepRowInputs[i]
            val cur = macroStepsDraft[i]
            val minD = row.minD.text.toString().toLongOrNull() ?: cur.minDelayMs
            val maxD = row.maxD.text.toString().toLongOrNull() ?: minD
            val minH = row.minH.text.toString().toLongOrNull() ?: cur.minHoldMs
            val maxH = row.maxH.text.toString().toLongOrNull() ?: max(minH, 25L)
            macroStepsDraft[i] = ClickerPreferences.MacroStep(minD, maxD, minH, maxH).normalized()
        }
    }

    private fun renderMacroStepRows() {
        macroStepsContainer.removeAllViews()
        stepRowInputs.clear()
        tvMacroCount.text = "Danh sach buoc Macro theo trinh tu (${macroStepsDraft.size}/${ClickerPreferences.MAX_STEPS} buoc)"

        macroStepsDraft.forEachIndexed { idx, step ->
            val rowCard = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(10), dp(10), dp(10), dp(10))
                background = boxBg("#FFFFFF", "#C7D2FE", 10)
                layoutParams = marginLp(topDp = if (idx == 0) 0 else 8)
            }

            val topRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val badge = TextView(this).apply {
                text = (idx + 1).toString()
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setTypeface(typeface, Typeface.BOLD)
                background = boxBg("#4F46E5", "#4F46E5", 12)
                layoutParams = LinearLayout.LayoutParams(dp(24), dp(24))
            }
            val title = TextView(this).apply {
                text = "Buoc ${idx + 1}"
                setTextColor(Color.parseColor("#0F172A"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setTypeface(typeface, Typeface.BOLD)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = dp(8) }
            }
            fun miniBtn(sym: String, colorHex: String, enabled: Boolean, action: () -> Unit): TextView = TextView(this).apply {
                text = sym
                gravity = Gravity.CENTER
                setTextColor(Color.parseColor(if (enabled) colorHex else "#CBD5E1"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setTypeface(typeface, Typeface.BOLD)
                layoutParams = LinearLayout.LayoutParams(dp(30), dp(28)).apply { leftMargin = dp(4) }
                if (enabled) setOnClickListener { action() }
            }
            val btnUp = miniBtn("↑", "#334155", idx > 0) {
                syncDraftFromStepInputs()
                val item = macroStepsDraft.removeAt(idx)
                macroStepsDraft.add(idx - 1, item)
                renderMacroStepRows()
            }
            val btnDown = miniBtn("↓", "#334155", idx < macroStepsDraft.lastIndex) {
                syncDraftFromStepInputs()
                val item = macroStepsDraft.removeAt(idx)
                macroStepsDraft.add(idx + 1, item)
                renderMacroStepRows()
            }
            val btnDel = miniBtn("✕", "#DC2626", macroStepsDraft.size > 1) {
                syncDraftFromStepInputs()
                macroStepsDraft.removeAt(idx)
                renderMacroStepRows()
            }
            topRow.addView(badge); topRow.addView(title); topRow.addView(btnUp); topRow.addView(btnDown); topRow.addView(btnDel)
            rowCard.addView(topRow)

            rowCard.addView(label("Tre sau buoc nay (Min - Max ms, tu 0):", 11f, false, "#475569", topDp = 6))
            val edtMinD = numInput("Tre Min").apply { setText(step.minDelayMs.toString()) }
            val edtMaxD = numInput("Tre Max").apply { setText(step.maxDelayMs.toString()) }
            rowCard.addView(twoColRow(edtMinD, edtMaxD))

            rowCard.addView(label("Thoi gian cham (Toi thieu - Toi da ms, tu 10):", 11f, false, "#475569", topDp = 6))
            val edtMinH = numInput("Cham Min").apply { setText(step.minHoldMs.toString()) }
            val edtMaxH = numInput("Cham Max").apply { setText(step.maxHoldMs.toString()) }
            rowCard.addView(twoColRow(edtMinH, edtMaxH))

            stepRowInputs.add(StepRowInputs(edtMinD, edtMaxD, edtMinH, edtMaxH))
            macroStepsContainer.addView(rowCard)
        }
    }

    private fun renderMacroLibrary() {
        if (!::macroLibraryContainer.isInitialized) return
        val list = ClickerPreferences.loadLibrary(this)
        tvLibraryCount.text = "Bo luu tru Macro & Doc tep Game Space (${list.size})"
        macroLibraryContainer.removeAllViews()
        if (list.isEmpty()) {
            macroLibraryContainer.addView(label("Chua co ban macro nao duoc luu.", 11f, false, "#64748B"))
            return
        }
        list.forEach { profile ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(10), dp(8), dp(8), dp(8))
                background = boxBg("#FFFFFF", "#E2E8F0", 9)
                layoutParams = marginLp(topDp = 4)
            }
            val info = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            info.addView(label(profile.name, 12f, true, "#0F172A"))
            info.addView(label(profile.summary(), 10f, false, "#64748B"))
            val btnRename = TextView(this).apply {
                text = "Doi ten"
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(Color.parseColor("#0F172A"))
                background = boxBg("#F1F5F9", "#CBD5E1", 7)
                setPadding(dp(8), dp(6), dp(8), dp(6))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { leftMargin = dp(4) }
                setOnClickListener { showRenameDialog(profile) }
            }
            val btnLoad = TextView(this).apply {
                text = "Nap"
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(Color.WHITE)
                background = boxBg("#4F46E5", "#4F46E5", 7)
                setPadding(dp(10), dp(6), dp(10), dp(6))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { leftMargin = dp(4) }
                setOnClickListener {
                    ClickerPreferences.applyProfile(this@MainActivity, profile)
                    loadToUi()
                    sendBroadcast(Intent(RandomAutoClickService.ACTION_APPLY_CONFIG).setPackage(packageName))
                    RandomAutoClickService.instance?.reloadConfig()
                    Toast.makeText(this@MainActivity, "Da nap: ${profile.name}", Toast.LENGTH_SHORT).show()
                }
            }
            val btnDel = TextView(this).apply {
                text = "✕"
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(Color.parseColor("#DC2626"))
                setPadding(dp(8), dp(6), dp(4), dp(6))
                setOnClickListener {
                    val remaining = ClickerPreferences.loadLibrary(this@MainActivity).filterNot { it.id == profile.id }
                    ClickerPreferences.saveLibrary(this@MainActivity, remaining)
                    val cleared = triggersDraft.map { t ->
                        if (t.macroProfileId == profile.id) t.copy(macroProfileId = null) else t
                    }
                    triggersDraft.clear(); triggersDraft.addAll(cleared)
                    ClickerPreferences.saveTriggersOnly(this@MainActivity, cleared)
                    renderTriggerSlots()
                    renderMacroLibrary()
                }
            }
            row.addView(info); row.addView(btnRename); row.addView(btnLoad); row.addView(btnDel)
            macroLibraryContainer.addView(row)
        }
    }

    private fun showRenameDialog(profile: ClickerPreferences.SavedMacroProfile) {
        val input = EditText(this).apply {
            setText(profile.name)
            filters = arrayOf(InputFilter.LengthFilter(48))
            setPadding(dp(14), dp(10), dp(14), dp(10))
        }
        AlertDialog.Builder(this)
            .setTitle("Doi ten ban Macro")
            .setView(input)
            .setNegativeButton("Huy", null)
            .setPositiveButton("Luu") { _, _ ->
                val newName = input.text.toString().trim()
                if (ClickerPreferences.renameProfile(this, profile.id, newName)) {
                    renderMacroLibrary()
                    renderTriggerSlots()
                    Toast.makeText(this, "Da doi ten thanh '${newName}'", Toast.LENGTH_SHORT).show()
                }
            }
            .show()
    }

    private fun renderTriggerSlots() {
        if (!::triggersContainer.isInitialized) return
        val savedList = ClickerPreferences.loadLibrary(this)
        tvTriggersTitle.text = "Nut tron noi kich hoat Macro (${triggersDraft.size}/${ClickerPreferences.MAX_TRIGGERS})"
        btnAddTrigger.alpha = if (triggersDraft.size >= ClickerPreferences.MAX_TRIGGERS) 0.45f else 1f
        triggersContainer.removeAllViews()

        val macroLabels = listOf("-- Dung cau hinh hien tai --") + savedList.map { it.name }

        triggersDraft.forEachIndexed { idx, slot ->
            val slotId = slot.id
            val box = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(10), dp(10), dp(10), dp(10))
                background = boxBg("#FFFFFF", "#BAE6FD", 10)
                layoutParams = marginLp(topDp = if (idx == 0) 0 else 8)
            }

            val top = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val chkEn = CheckBox(this).apply {
                text = "Hien"
                isChecked = slot.enabled
                setTextColor(Color.parseColor("#0F172A"))
                textSize = 11f
                setOnCheckedChangeListener { _, checked ->
                    val pos = triggersDraft.indexOfFirst { it.id == slotId }
                    if (pos >= 0) triggersDraft[pos] = triggersDraft[pos].copy(enabled = checked)
                }
            }
            val chkLk = CheckBox(this).apply {
                text = "Khoa"
                isChecked = slot.locked
                setTextColor(Color.parseColor("#0F172A"))
                textSize = 11f
                setOnCheckedChangeListener { _, checked ->
                    val pos = triggersDraft.indexOfFirst { it.id == slotId }
                    if (pos >= 0) triggersDraft[pos] = triggersDraft[pos].copy(locked = checked)
                }
            }
            val spacer = View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) }
            top.addView(chkEn); top.addView(chkLk); top.addView(spacer)
            if (triggersDraft.size > 1) {
                top.addView(TextView(this).apply {
                    text = "Xoa"
                    setTextColor(Color.parseColor("#DC2626"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                    setTypeface(typeface, Typeface.BOLD)
                    setPadding(dp(8), dp(4), dp(4), dp(4))
                    setOnClickListener {
                        triggersDraft.removeAll { it.id == slotId }
                        renderTriggerSlots()
                    }
                })
            }
            box.addView(top)

            val edtName = EditText(this).apply {
                hint = "Ten nut (vd: BONG, BAN, MK47)"
                setText(slot.name)
                filters = arrayOf(InputFilter.LengthFilter(12))
                setTextColor(Color.parseColor("#0F172A"))
                setHintTextColor(Color.parseColor("#94A3B8"))
                setPadding(dp(10), dp(6), dp(10), dp(6))
                background = boxBg("#F8FAFC", "#CBD5E1", 8)
                layoutParams = marginLp(topDp = 4, heightDp = 38)
                setOnFocusChangeListener { _, _ ->
                    val pos = triggersDraft.indexOfFirst { it.id == slotId }
                    if (pos >= 0) triggersDraft[pos] = triggersDraft[pos].copy(name = text.toString().trim().ifEmpty { triggersDraft[pos].name }.take(12))
                }
                addTextChangedListener(object : android.text.TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                    override fun afterTextChanged(s: android.text.Editable?) {
                        val pos = triggersDraft.indexOfFirst { it.id == slotId }
                        if (pos >= 0) triggersDraft[pos] = triggersDraft[pos].copy(name = s?.toString().orEmpty().trim().ifEmpty { "NUT ${pos + 1}" }.take(12))
                    }
                })
            }
            box.addView(label("Ten hien thi tren nut (khong icon):", 10.5f, false, "#475569", topDp = 4))
            box.addView(edtName)

            val spMacro = Spinner(this).apply {
                adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, macroLabels)
                layoutParams = marginLp(topDp = 4, heightDp = 38)
                val initialSel = if (slot.macroProfileId != null) {
                    savedList.indexOfFirst { it.id == slot.macroProfileId }.let { if (it >= 0) it + 1 else 0 }
                } else 0
                setSelection(initialSel)
                onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                    override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                        val pos = triggersDraft.indexOfFirst { it.id == slotId }
                        if (pos >= 0) {
                            val chosenId = if (position > 0) savedList.getOrNull(position - 1)?.id else null
                            triggersDraft[pos] = triggersDraft[pos].copy(macroProfileId = chosenId)
                        }
                    }
                    override fun onNothingSelected(parent: AdapterView<*>?) = Unit
                }
            }
            box.addView(label("Macro gan cho nut nay:", 10.5f, false, "#475569", topDp = 6))
            box.addView(spMacro)

            val tvSz = label("Kich thuoc: ${slot.sizeDp} dp", 10.5f, true, "#0369A1", topDp = 6)
            val skSz = SeekBar(this).apply {
                max = ClickerPreferences.MAX_TRIGGER_SIZE_DP - ClickerPreferences.MIN_TRIGGER_SIZE_DP
                progress = (slot.sizeDp - ClickerPreferences.MIN_TRIGGER_SIZE_DP).coerceIn(0, max)
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                        val sz = ClickerPreferences.MIN_TRIGGER_SIZE_DP + p
                        tvSz.text = "Kich thuoc: ${sz} dp"
                        val pos = triggersDraft.indexOfFirst { it.id == slotId }
                        if (pos >= 0) triggersDraft[pos] = triggersDraft[pos].copy(sizeDp = sz)
                    }
                    override fun onStartTrackingTouch(s: SeekBar?) = Unit
                    override fun onStopTrackingTouch(s: SeekBar?) = Unit
                })
            }
            box.addView(tvSz); box.addView(skSz)

            val rbH = RadioButton(this).apply { id = View.generateViewId(); text = "Giu"; textSize = 11f; setTextColor(Color.parseColor("#0F172A")) }
            val rbT = RadioButton(this).apply { id = View.generateViewId(); text = "1x"; textSize = 11f; setTextColor(Color.parseColor("#0F172A")) }
            val rbG = RadioButton(this).apply { id = View.generateViewId(); text = "B/T"; textSize = 11f; setTextColor(Color.parseColor("#0F172A")) }
            val rg = RadioGroup(this).apply {
                orientation = LinearLayout.HORIZONTAL
                addView(rbH); addView(rbT); addView(rbG)
                when (slot.mode) {
                    ClickerPreferences.TRIGGER_MODE_TAP -> check(rbT.id)
                    ClickerPreferences.TRIGGER_MODE_TOGGLE -> check(rbG.id)
                    else -> check(rbH.id)
                }
                setOnCheckedChangeListener { _, cid ->
                    val pos = triggersDraft.indexOfFirst { it.id == slotId }
                    if (pos >= 0) {
                        val m = when (cid) {
                            rbT.id -> ClickerPreferences.TRIGGER_MODE_TAP
                            rbG.id -> ClickerPreferences.TRIGGER_MODE_TOGGLE
                            else -> ClickerPreferences.TRIGGER_MODE_HOLD
                        }
                        triggersDraft[pos] = triggersDraft[pos].copy(mode = m)
                    }
                }
            }
            box.addView(rg)
            triggersContainer.addView(box)
        }
    }

    private fun refreshStatus() {
        val ready = RandomAutoClickService.instance != null
        statusBox.background = boxBg(
            if (ready) "#ECFDF5" else "#FEF2F2",
            if (ready) "#A7F3D0" else "#FECACA",
            12
        )
        tvStatusTitle.text = if (ready) "Trang thai Tro nang: Da san sang hoat dong"
        else "Trang thai Tro nang: Chua duoc cap quyen chay ngam"
        tvStatusDesc.text = if (ready) "Dich vu Tro nang dang bat. Ban co the mo thanh noi va chay auto click hoac macro."
        else "Bam nut 1. Bat Dich vu Tro nang de cap quyen truoc khi chay."
    }

    private fun loadToUi() {
        val c = ClickerPreferences.load(this)
        currentAppMode = c.appMode
        macroStepsDraft.clear()
        macroStepsDraft.addAll(c.macroSteps)
        renderMacroStepRows()
        renderMacroLibrary()
        updateModeUi()

        edtMinInt.setText(c.minIntervalMs.toString())
        edtMaxInt.setText(c.maxIntervalMs.toString())
        val r = c.radiusPx.toInt().coerceIn(0, 250)
        edtRadius.setText(r.toString()); seekRadius.progress = r
        edtMinHold.setText(c.minHoldMs.toString())
        edtMaxHold.setText(c.maxHoldMs.toString())

        edtStartDelaySec.setText(c.startDelaySec.toString())
        edtDurationSec.setText(c.runDurationSec.toString())
        edtStopCycles.setText(c.stopCycles.toString())
        when (c.stopMode) {
            ClickerPreferences.MODE_DURATION -> rgStopMode.check(rbDuration.id)
            ClickerPreferences.MODE_CYCLES -> rgStopMode.check(rbCycles.id)
            else -> rgStopMode.check(rbInfinite.id)
        }
        edtDurationSec.visibility = if (c.stopMode == ClickerPreferences.MODE_DURATION) View.VISIBLE else View.GONE
        edtStopCycles.visibility = if (c.stopMode == ClickerPreferences.MODE_CYCLES) View.VISIBLE else View.GONE

        chkAntiDetect.isChecked = c.antiDetectionEnabled
        antiDetectPanel.visibility = if (c.antiDetectionEnabled) View.VISIBLE else View.GONE
        edtAntiIntJitter.setText(c.antiDetectIntervalJitterMs.toString())
        edtAntiRadius.setText(c.antiDetectRadiusPx.toInt().toString())
        edtAntiHoldJitter.setText(c.antiDetectHoldJitterMs.toString())

        chkRandomOrder.isChecked = c.randomPointOrder
        chkRecordOnRun.isChecked = c.recordOnRunEnabled
        triggersDraft.clear()
        triggersDraft.addAll(c.floatingTriggers)
        renderTriggerSlots()
        if (c.floatingBarVisible) rgDisplayMode.check(rbDisplayBoth.id)
        else rgDisplayMode.check(rbDisplayTriggerOnly.id)
    }

    private fun saveAndApply() {
        syncDraftFromStepInputs()
        val minInt = edtMinInt.text.toString().toLongOrNull() ?: ClickerPreferences.DEFAULT_MIN_INTERVAL
        val maxInt = edtMaxInt.text.toString().toLongOrNull() ?: minInt
        val rad = edtRadius.text.toString().toFloatOrNull() ?: 0f
        val minH = edtMinHold.text.toString().toLongOrNull() ?: ClickerPreferences.DEFAULT_MIN_HOLD
        val maxH = edtMaxHold.text.toString().toLongOrNull() ?: minH
        val startDelay = edtStartDelaySec.text.toString().toLongOrNull() ?: ClickerPreferences.DEFAULT_START_DELAY
        val stopMode = when (rgStopMode.checkedRadioButtonId) {
            rbDuration.id -> ClickerPreferences.MODE_DURATION
            rbCycles.id -> ClickerPreferences.MODE_CYCLES
            else -> ClickerPreferences.MODE_INFINITE
        }
        val dur = edtDurationSec.text.toString().toLongOrNull() ?: 300L
        val cycles = edtStopCycles.text.toString().toLongOrNull() ?: 10L
        val antiInt = edtAntiIntJitter.text.toString().toLongOrNull() ?: 12L
        val antiRad = edtAntiRadius.text.toString().toFloatOrNull() ?: 4f
        val antiHold = edtAntiHoldJitter.text.toString().toLongOrNull() ?: 5L

        val prev = ClickerPreferences.load(this)
        val showBar = rgDisplayMode.checkedRadioButtonId == rbDisplayBoth.id
        val firstTrig = triggersDraft.firstOrNull() ?: prev.floatingTriggers.first()
        val saved = ClickerPreferences.save(
            this, currentAppMode, macroStepsDraft,
            minInt, maxInt, rad, minH, maxH, chkRandomOrder.isChecked,
            stopMode, startDelay, dur, cycles, chkAntiDetect.isChecked, antiInt, antiRad, antiHold,
            firstTrig.enabled, firstTrig.sizeDp, firstTrig.mode, firstTrig.locked,
            showBar, prev.floatingBarCollapsed, triggersDraft, chkRecordOnRun.isChecked
        )
        triggersDraft.clear()
        triggersDraft.addAll(saved.floatingTriggers)
        renderTriggerSlots()
        macroStepsDraft.clear()
        macroStepsDraft.addAll(saved.macroSteps)
        renderMacroStepRows()

        edtMinInt.setText(saved.minIntervalMs.toString())
        edtMaxInt.setText(saved.maxIntervalMs.toString())
        edtRadius.setText(saved.radiusPx.toInt().toString())
        seekRadius.progress = saved.radiusPx.toInt().coerceIn(0, 250)
        edtMinHold.setText(saved.minHoldMs.toString())
        edtMaxHold.setText(saved.maxHoldMs.toString())
        edtStartDelaySec.setText(saved.startDelaySec.toString())
        edtDurationSec.setText(saved.runDurationSec.toString())
        edtStopCycles.setText(saved.stopCycles.toString())
        edtAntiIntJitter.setText(saved.antiDetectIntervalJitterMs.toString())
        edtAntiRadius.setText(saved.antiDetectRadiusPx.toInt().toString())
        edtAntiHoldJitter.setText(saved.antiDetectHoldJitterMs.toString())

        sendBroadcast(Intent(RandomAutoClickService.ACTION_APPLY_CONFIG).setPackage(packageName))
        RandomAutoClickService.instance?.reloadConfig()

        val modeTxt = if (saved.isMacroMode()) "Macro ${saved.macroSteps.size} buoc" else "Auto Click"
        val delayTxt = if (saved.startDelaySec > 0L) " · Cho ${saved.startDelaySec}s" else ""
        val durTxt = if (saved.stopMode == ClickerPreferences.MODE_DURATION) " · Bat ${saved.runDurationSec}s" else ""
        Toast.makeText(
            this,
            "Da luu [${modeTxt}]${delayTxt}${durTxt} · ${saved.floatingTriggers.count { it.enabled }} nut noi",
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun label(text: String, sp: Float, bold: Boolean, hex: String, topDp: Int = 0): TextView =
        TextView(this).apply {
            this.text = text
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
            setTextColor(Color.parseColor(hex))
            if (bold) setTypeface(typeface, Typeface.BOLD)
            if (topDp > 0) layoutParams = marginLp(topDp = topDp)
        }

    private fun numInput(hintText: String): EditText = EditText(this).apply {
        hint = hintText
        inputType = InputType.TYPE_CLASS_NUMBER
        setTextColor(Color.parseColor("#0F172A"))
        setHintTextColor(Color.parseColor("#94A3B8"))
        setPadding(dp(12), dp(8), dp(12), dp(8))
        background = boxBg("#FFFFFF", "#CBD5E1", 12)
    }

    private fun twoColRow(left: View, right: View): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        layoutParams = marginLp(topDp = 6)
        left.layoutParams = LinearLayout.LayoutParams(0, dp(44), 1f)
        right.layoutParams = LinearLayout.LayoutParams(0, dp(44), 1f).apply { leftMargin = dp(10) }
        addView(left); addView(right)
    }

    private fun actionBtn(text: String, bgHex: String, topDp: Int, onClick: () -> Unit): TextView =
        TextView(this).apply {
            this.text = text
            isClickable = true
            isFocusable = true
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = boxBg(bgHex, bgHex, 12)
            layoutParams = marginLp(topDp = topDp, heightDp = 48)
            setOnClickListener { onClick() }
        }

    private fun boxBg(fillHex: String, strokeHex: String, radDp: Int): GradientDrawable =
        GradientDrawable().apply {
            setColor(Color.parseColor(fillHex))
            setStroke(dp(1), Color.parseColor(strokeHex))
            cornerRadius = dp(radDp).toFloat()
        }

    private fun marginLp(topDp: Int = 0, heightDp: Int? = null): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            if (heightDp != null) dp(heightDp) else LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(topDp) }

    private fun dp(v: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics
    ).roundToInt()
}

class MacroStudioActivity : AppCompatActivity() {
    private data class StudioPoint(
        val nx: Float,
        val ny: Float,
        val delayMs: Long,
        val holdMs: Long
    )

    private val REQ_PICK_IMAGE = 5001
    private val points = mutableListOf(
        StudioPoint(0.72f, 0.65f, 15L, 20L),
        StudioPoint(0.84f, 0.48f, 110L, 20L)
    )
    private var isLandscape = true
    private var isRecordMode = false
    private var bgBitmap: Bitmap? = null
    private var lastUpTimeMs = 0L
    private var downTimeMs = 0L
    private var downPos: PointF? = null

    private lateinit var ivBg: ImageView
    private lateinit var canvasView: StudioCanvasView
    private lateinit var tvInfo: TextView
    private lateinit var btnOrient: TextView
    private lateinit var btnModePlace: TextView
    private lateinit var btnModeRec: TextView
    private lateinit var edtName: EditText
    private lateinit var spBindTrigger: Spinner

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        buildUi()
    }

    override fun onDestroy() {
        super.onDestroy()
        bgBitmap?.recycle()
        bgBitmap = null
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_PICK_IMAGE && resultCode == Activity.RESULT_OK) {
            val uri = data?.data ?: return
            val bmp = runCatching {
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
                var sample = 1
                while (opts.outWidth / sample > 1600 || opts.outHeight / sample > 1600) sample *= 2
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
                contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
            }.getOrNull()
            if (bmp != null) {
                bgBitmap?.recycle()
                bgBitmap = bmp
                ivBg.setImageBitmap(bmp)
                ivBg.visibility = View.VISIBLE
                Toast.makeText(this, "Da chen anh nen de can vi tri nut", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "Khong mo duoc anh nay", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0F172A"))
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }

        // Top toolbar
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        topBar.addView(chipBtn("<- Thoat", "#334155") { finish() })
        btnOrient = chipBtn("Xoay: Ngang", "#0284C7") {
            isLandscape = !isLandscape
            requestedOrientation = if (isLandscape) ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            btnOrient.text = if (isLandscape) "Xoay: Ngang" else "Xoay: Doc"
        }
        topBar.addView(btnOrient)
        topBar.addView(chipBtn("Chon anh nen", "#475569") {
            @Suppress("DEPRECATION")
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "image/*"
            }
            @Suppress("DEPRECATION")
            runCatching { startActivityForResult(intent, REQ_PICK_IMAGE) }
        })
        topBar.addView(chipBtn("Xoa anh", "#475569") {
            bgBitmap?.recycle(); bgBitmap = null
            ivBg.setImageDrawable(null)
            ivBg.visibility = View.GONE
        })
        btnModePlace = chipBtn("Dat diem", "#4F46E5") {
            isRecordMode = false
            updateModeButtons()
        }
        btnModeRec = chipBtn("Ghi cham", "#1E293B") {
            isRecordMode = true
            points.clear()
            lastUpTimeMs = 0L
            canvasView.invalidate()
            updateInfo()
            updateModeButtons()
        }
        topBar.addView(btnModePlace); topBar.addView(btnModeRec)
        root.addView(topBar)

        // Opacity row
        val opRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(4) }
        }
        val tvOp = TextView(this).apply {
            text = "Do mo anh: 80%"
            setTextColor(Color.parseColor("#CBD5E1"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        }
        val skOp = SeekBar(this).apply {
            max = 90; progress = 70
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = dp(8) }
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                    val pct = 10 + p
                    tvOp.text = "Do mo anh: ${pct}%"
                    ivBg.alpha = pct / 100f
                }
                override fun onStartTrackingTouch(s: SeekBar?) = Unit
                override fun onStopTrackingTouch(s: SeekBar?) = Unit
            })
        }
        opRow.addView(tvOp); opRow.addView(skOp)
        root.addView(opRow)

        // Interactive canvas
        val stage = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1E293B"))
                setStroke(dp(1), Color.parseColor("#475569"))
                cornerRadius = dp(10).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            ).apply { topMargin = dp(6); bottomMargin = dp(6) }
        }
        ivBg = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            alpha = 0.8f
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        canvasView = StudioCanvasView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        stage.addView(ivBg); stage.addView(canvasView)
        root.addView(stage)

        tvInfo = TextView(this).apply {
            setTextColor(Color.parseColor("#93C5FD"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            maxLines = 1
        }
        root.addView(tvInfo)

        // Bottom save row
        val cfgNow = ClickerPreferences.load(this)
        val triggerLabels = listOf("-- Khong gan nut --") + cfgNow.floatingTriggers.map { "Gan: ${it.name}" }
        val bottomRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(4) }
        }
        edtName = EditText(this).apply {
            hint = "Ten Macro (vd: Bom keo)"
            filters = arrayOf(InputFilter.LengthFilter(48))
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#94A3B8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(dp(8), dp(6), dp(8), dp(6))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1E293B"))
                setStroke(dp(1), Color.parseColor("#475569"))
                cornerRadius = dp(8).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(0, dp(36), 1.2f)
        }
        spBindTrigger = Spinner(this).apply {
            adapter = ArrayAdapter(this@MacroStudioActivity, android.R.layout.simple_spinner_dropdown_item, triggerLabels)
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = dp(8).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(0, dp(36), 1f).apply { leftMargin = dp(6) }
        }
        bottomRow.addView(edtName)
        bottomRow.addView(spBindTrigger)
        bottomRow.addView(chipBtn("+Diem", "#334155") {
            if (points.size < ClickerPreferences.MAX_STEPS) {
                points.add(StudioPoint(0.5f, 0.5f, 110L, 20L))
                canvasView.invalidate(); updateInfo()
            }
        })
        bottomRow.addView(chipBtn("-Xoa", "#334155") {
            if (points.isNotEmpty()) {
                points.removeAt(points.lastIndex)
                canvasView.invalidate(); updateInfo()
            }
        })
        bottomRow.addView(chipBtn("Luu Macro", "#16A34A") { saveMacroFromStudio() })
        root.addView(bottomRow)

        setContentView(root)
        updateInfo()
        updateModeButtons()
    }

    private fun updateModeButtons() {
        btnModePlace.background = pillBg(if (!isRecordMode) "#4F46E5" else "#1E293B")
        btnModeRec.background = pillBg(if (isRecordMode) "#DC2626" else "#1E293B")
    }

    private fun updateInfo() {
        tvInfo.text = if (isRecordMode) {
            "Che do GHI CHAM: Cham lan luot len anh nen (${points.size}/${ClickerPreferences.MAX_STEPS} buoc)"
        } else {
            "Che do DAT DIEM: Keo cac so (1)(2)... dung vi tri nut game (${points.size}/${ClickerPreferences.MAX_STEPS} diem)"
        }
    }

    private fun saveMacroFromStudio() {
        if (points.isEmpty()) {
            Toast.makeText(this, "Chua co diem thao tac nao", Toast.LENGTH_SHORT).show()
            return
        }
        val c = ClickerPreferences.load(this)
        val timeTag = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        val name = edtName.text.toString().trim().ifEmpty {
            "Studio ${if (isLandscape) "Ngang" else "Doc"} ${timeTag}"
        }.take(48)
        val steps = points.map { ClickerPreferences.MacroStep(it.delayMs, it.delayMs, it.holdMs, it.holdMs).normalized() }
        val pts = points.map { ClickerPreferences.NormalizedPoint(it.nx, it.ny).clamped() }
        val profile = ClickerPreferences.SavedMacroProfile(
            id = "studio-${System.currentTimeMillis()}-${Random.nextInt(100, 999)}",
            name = name,
            appMode = ClickerPreferences.APP_MODE_MACRO,
            macroSteps = steps,
            minIntervalMs = c.minIntervalMs,
            maxIntervalMs = c.maxIntervalMs,
            minHoldMs = c.minHoldMs,
            maxHoldMs = c.maxHoldMs,
            radiusPx = c.radiusPx,
            antiDetectionEnabled = c.antiDetectionEnabled,
            floatingTriggerSizeDp = c.floatingTriggerSizeDp,
            floatingTriggerMode = c.floatingTriggerMode,
            orientation = if (isLandscape) "landscape" else "portrait",
            normalizedPoints = pts
        )
        val nextLib = (listOf(profile) + ClickerPreferences.loadLibrary(this)).take(50)
        ClickerPreferences.saveLibrary(this, nextLib)

        val bindPos = spBindTrigger.selectedItemPosition
        if (bindPos > 0) {
            val targetSlot = c.floatingTriggers.getOrNull(bindPos - 1)
            if (targetSlot != null) {
                ClickerPreferences.updateTriggerSlot(this, targetSlot.id) {
                    it.copy(macroProfileId = profile.id, enabled = true)
                }
            }
        }
        sendBroadcast(Intent(RandomAutoClickService.ACTION_APPLY_CONFIG).setPackage(packageName))
        RandomAutoClickService.instance?.reloadConfig()
        Toast.makeText(this, "Da luu '${name}' vao thu vien!", Toast.LENGTH_SHORT).show()
        finish()
    }

    private fun chipBtn(label: String, hex: String, onClick: () -> Unit): TextView = TextView(this).apply {
        text = label
        gravity = Gravity.CENTER
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        setTypeface(typeface, Typeface.BOLD)
        background = pillBg(hex)
        setPadding(dp(10), dp(7), dp(10), dp(7))
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { leftMargin = dp(4) }
        setOnClickListener { onClick() }
    }

    private fun pillBg(hex: String): GradientDrawable = GradientDrawable().apply {
        setColor(Color.parseColor(hex))
        cornerRadius = dp(8).toFloat()
    }

    private fun dp(v: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics
    ).roundToInt()

    private inner class StudioCanvasView(context: Context) : View(context) {
        private val density = context.resources.displayMetrics.density
        private val circleRadius = 18f * density
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL; color = Color.parseColor("#D94F46E5")
        }
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; color = Color.WHITE; strokeWidth = 2f * density
        }
        private val txtPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; textAlign = Paint.Align.CENTER; isFakeBoldText = true; textSize = 13f * density
        }
        private var dragIdx = -1

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat().coerceAtLeast(1f)
            val h = height.toFloat().coerceAtLeast(1f)
            points.forEachIndexed { idx, pt ->
                val cx = pt.nx * w
                val cy = pt.ny * h
                canvas.drawCircle(cx, cy, circleRadius, fillPaint)
                canvas.drawCircle(cx, cy, circleRadius, strokePaint)
                val ty = cy - (txtPaint.descent() + txtPaint.ascent()) / 2f
                canvas.drawText((idx + 1).toString(), cx, ty, txtPaint)
            }
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(event: MotionEvent): Boolean {
            val w = width.toFloat().coerceAtLeast(1f)
            val h = height.toFloat().coerceAtLeast(1f)
            val nx = (event.x / w).coerceIn(0f, 1f)
            val ny = (event.y / h).coerceIn(0f, 1f)

            if (isRecordMode) {
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        downTimeMs = SystemClock.uptimeMillis()
                        downPos = PointF(nx, ny)
                        return true
                    }
                    MotionEvent.ACTION_UP -> {
                        val up = SystemClock.uptimeMillis()
                        val hold = (up - downTimeMs).coerceIn(10L, 2000L)
                        val delay = if (lastUpTimeMs > 0L) (downTimeMs - lastUpTimeMs).coerceIn(0L, 15000L) else 0L
                        lastUpTimeMs = up
                        val p = downPos ?: PointF(nx, ny)
                        if (points.size < ClickerPreferences.MAX_STEPS) {
                            points.add(StudioPoint(p.x, p.y, delay, hold))
                            invalidate()
                            updateInfo()
                        }
                        return true
                    }
                }
                return true
            }

            // Place & drag mode
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    dragIdx = points.indexOfFirst { pt ->
                        val dx = pt.nx * w - event.x
                        val dy = pt.ny * h - event.y
                        hypot(dx.toDouble(), dy.toDouble()) <= circleRadius * 1.6
                    }
                    return dragIdx >= 0
                }
                MotionEvent.ACTION_MOVE -> {
                    if (dragIdx in points.indices) {
                        val old = points[dragIdx]
                        points[dragIdx] = old.copy(nx = nx, ny = ny)
                        invalidate()
                        return true
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    dragIdx = -1
                    return true
                }
            }
            return super.onTouchEvent(event)
        }
    }
}
