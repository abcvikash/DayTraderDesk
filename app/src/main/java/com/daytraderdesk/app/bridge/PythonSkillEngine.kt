package com.daytraderdesk.app.bridge

import android.content.Context
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class SkillExecResult(
    val ok: Boolean,
    val exitCode: Int,
    val command: String,
    val stdout: String,
    val stderr: String,
    val gatePassed: Boolean,
    val gateFingerprint: String?,
    val gateReason: String
)

data class MarketClockState(
    val nyTime: String = "",
    val localTime: String = "",
    val phase: String = "LOADING",
    val isRth: Boolean = false
)

class PythonSkillEngine(private val appContext: Context) {

    val workspaceRoot: String
        get() = appContext.filesDir.absolutePath

    private fun ensureStarted() {
        if (!Python.isStarted()) {
            Python.start(AndroidPlatform(appContext))
        }
    }

    private fun runnerModule() = Python.getInstance().getModule("skill_runner")

    suspend fun initialize(): JSONObject = withContext(Dispatchers.IO) {
        ensureStarted()
        val raw = runnerModule().callAttr("init_workspace", workspaceRoot).toString()
        JSONObject(raw)
    }

    suspend fun fetchClocks(): MarketClockState = withContext(Dispatchers.IO) {
        ensureStarted()
        val obj = JSONObject(runnerModule().callAttr("get_market_clocks").toString())
        MarketClockState(
            nyTime = obj.optString("ny_time"),
            localTime = obj.optString("local_time"),
            phase = obj.optString("phase"),
            isRth = obj.optBoolean("is_rth")
        )
    }

    suspend fun runSkill(skillKey: String, argsLine: String): SkillExecResult = withContext(Dispatchers.IO) {
        ensureStarted()
        val raw = runnerModule().callAttr("run_skill", workspaceRoot, skillKey, argsLine).toString()
        val obj = JSONObject(raw)
        val gate = obj.optJSONObject("gate") ?: JSONObject()
        SkillExecResult(
            ok = obj.optBoolean("ok"),
            exitCode = obj.optInt("exit_code", 1),
            command = obj.optString("command"),
            stdout = obj.optString("stdout"),
            stderr = obj.optString("stderr"),
            gatePassed = gate.optBoolean("passed", false),
            gateFingerprint = gate.optString("fingerprint").takeIf { it.isNotEmpty() },
            gateReason = gate.optString("reason")
        )
    }

    suspend fun readWorkspace(): Pair<Map<String, String>, JSONObject> = withContext(Dispatchers.IO) {
        ensureStarted()
        val raw = runnerModule().callAttr("list_workspace_files", workspaceRoot).toString()
        val obj = JSONObject(raw)
        val filesObj = obj.optJSONObject("files") ?: JSONObject()
        val map = mutableMapOf<String, String>()
        val keys = filesObj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            map[k] = filesObj.optString(k)
        }
        Pair(map, obj.optJSONObject("gate") ?: JSONObject())
    }

    suspend fun saveWorkspaceJson(filename: String, content: String): JSONObject = withContext(Dispatchers.IO) {
        ensureStarted()
        val raw = runnerModule().callAttr("save_workspace_file", workspaceRoot, filename, content).toString()
        JSONObject(raw)
    }

    suspend fun submitConfirmedOrder(
        apiKey: String,
        apiSecret: String,
        paperOnly: Boolean,
        fingerprint: String,
        confirmText: String
    ): JSONObject = withContext(Dispatchers.IO) {
        ensureStarted()
        val raw = runnerModule().callAttr(
            "submit_alpaca_order",
            workspaceRoot,
            apiKey,
            apiSecret,
            paperOnly,
            fingerprint,
            confirmText
        ).toString()
        JSONObject(raw)
    }
}
