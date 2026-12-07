package com.daytraderdesk.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.daytraderdesk.app.bridge.MarketClockState
import com.daytraderdesk.app.bridge.PythonSkillEngine
import com.daytraderdesk.app.security.SecureVault
import com.daytraderdesk.app.worker.IntradayAlertWorker
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

enum class DeskSection(val label: String) {
    DISCOVER("Scan & News"),
    SETUP("Entry & Sim"),
    RISK_EXEC("Size & Gate"),
    RESEARCH("SEC & PTR"),
    SETTINGS("Vault & Files")
}

data class SkillCardSpec(
    val key: String,
    val number: String,
    val title: String,
    val scriptPath: String,
    val defaultArgs: String,
    val presetArgs: List<Pair<String, String>>,
    val summary: String,
    val section: DeskSection
)

val ALL_11_SKILLS = listOf(
    SkillCardSpec(
        key = "scanner",
        number = "01",
        title = "Chart Scanner",
        scriptPath = "trader-scanner/scan.py",
        defaultArgs = "daily",
        presetArgs = listOf("Pre-Market Watchlist" to "daily", "Intraday ORB Scan" to ""),
        summary = "Screens Nasdaq universe & Yahoo bars for 15m ORBs, bull flags, and key bounces -> trader/watchlist.",
        section = DeskSection.DISCOVER
    ),
    SkillCardSpec(
        key = "news",
        number = "02",
        title = "News & 8-K Monitor",
        scriptPath = "trader-news/news.py",
        defaultArgs = "--move-pct 3 --dry-run",
        presetArgs = listOf("Dry Run (3% Movers)" to "--move-pct 3 --dry-run", "Mark Seen" to "--move-pct 3"),
        summary = "Checks Yahoo headlines & SEC Form 8-K items (1.03, 1.05, 2.02, 4.02, 5.02) without LLM prompt injection.",
        section = DeskSection.DISCOVER
    ),
    SkillCardSpec(
        key = "alerts",
        number = "09",
        title = "Live Quote & Price Alerts",
        scriptPath = "trader-alerts/alerts.py",
        defaultArgs = "quote TSLA --write",
        presetArgs = listOf("Quote TSLA -> prices.json" to "quote TSLA --write", "Quote NVDA -> prices.json" to "quote NVDA --write"),
        summary = "Refreshes trader/prices.json and configures stop, target, and 3:55 PM ET flatten alerts.",
        section = DeskSection.DISCOVER
    ),
    SkillCardSpec(
        key = "entry",
        number = "03",
        title = "Bar-by-Bar Entry Timer",
        scriptPath = "trader-entry/entry.py",
        defaultArgs = "check TSLA --setup orb --interval 5m --write",
        presetArgs = listOf(
            "Check TSLA 5m ORB" to "check TSLA --setup orb --interval 5m --write",
            "Scan Watchlist" to "watchlist --setup orb --interval 5m"
        ),
        summary = "Long-only closed-candle breakout check above 15-minute Opening Range -> trader/entry.json.",
        section = DeskSection.SETUP
    ),
    SkillCardSpec(
        key = "exit",
        number = "04",
        title = "Stop, Target & Flat-By Planner",
        scriptPath = "trader-exit/exit.py",
        defaultArgs = "--write",
        presetArgs = listOf("Build Exit Plan" to "--write"),
        summary = "Computes stop-loss, profit target, R-multiple, and intraday flatten deadline -> trader/plan.json.",
        section = DeskSection.SETUP
    ),
    SkillCardSpec(
        key = "timemachine",
        number = "05",
        title = "10,000-Path Time Machine",
        scriptPath = "trader-timemachine/timemachine.py",
        defaultArgs = "run --write",
        presetArgs = listOf("10k Live Bootstrap" to "run --write", "Offline Cached Replay" to "run --offline"),
        summary = "Simulates 10,000 intraday sessions stratified by exact 5m time-of-day candles + 59-day rule replay.",
        section = DeskSection.SETUP
    ),
    SkillCardSpec(
        key = "budget",
        number = "06",
        title = "Max-Loss Position Sizer",
        scriptPath = "trader-budget/size.py",
        defaultArgs = "--write",
        presetArgs = listOf("Size Order -> orders.json" to "--write"),
        summary = "Applies cash_buffer_pct, max_loss_per_trade_usd, and live upward slippage guard -> trader/orders.json.",
        section = DeskSection.RISK_EXEC
    ),
    SkillCardSpec(
        key = "risk",
        number = "07",
        title = "Pre-Broker Risk Gatekeeper",
        scriptPath = "trader-risk/check.py",
        defaultArgs = "",
        presetArgs = listOf("Run Compliance Gate" to ""),
        summary = "Enforces stop presence, daily loss cap, NY window, PDT guard, and stamps today's SHA-256 fingerprint.",
        section = DeskSection.RISK_EXEC
    ),
    SkillCardSpec(
        key = "broker",
        number = "08",
        title = "Order Ticket & 3-Lock Executor",
        scriptPath = "trader-broker/ticket.py",
        defaultArgs = "show",
        presetArgs = listOf("Show Verified Ticket" to "show"),
        summary = "Displays human-readable order legs; requires verified SHA-256 PASS + explicit 'YES' confirmation.",
        section = DeskSection.RISK_EXEC
    ),
    SkillCardSpec(
        key = "analyst",
        number = "10",
        title = "SEC EDGAR Earnings Analyst",
        scriptPath = "trader-analyst/facts.py",
        defaultArgs = "TSLA --metrics",
        presetArgs = listOf("TSLA XBRL -> metrics.json" to "TSLA --metrics", "NVDA XBRL -> metrics.json" to "NVDA --metrics"),
        summary = "Pulls audited 10-Q/10-K XBRL company facts, derives Q4 figures, and flags overnight earnings risk.",
        section = DeskSection.RESEARCH
    ),
    SkillCardSpec(
        key = "pelosi",
        number = "11",
        title = "Congressional STOCK Act Tracker",
        scriptPath = "trader-pelosi/ptr.py",
        defaultArgs = "index --member pelosi",
        presetArgs = listOf("Search Pelosi PTRs" to "index --member pelosi", "Full House Index" to "index"),
        summary = "Parses U.S. House Clerk Periodic Transaction Reports directly from official public disclosures.",
        section = DeskSection.RESEARCH
    )
)

data class DeskUiState(
    val selectedSection: DeskSection = DeskSection.DISCOVER,
    val clocks: MarketClockState = MarketClockState(),
    val bundleInstalled: Boolean = false,
    val isRunning: Boolean = false,
    val activeSkillKey: String? = null,
    val lastCommand: String = "Ready.",
    val consoleOutput: String = "Select any of the 11 modules to run locally via embedded Python 3.11.",
    val lastExitOk: Boolean = true,
    val workspaceFiles: Map<String, String> = emptyMap(),
    val selectedFileName: String = "config.json",
    val gatePassed: Boolean = false,
    val gateFingerprint: String? = null,
    val gateReason: String = "No order checked yet.",
    val analysisOnlyMode: Boolean = true,
    val paperOnlyLock: Boolean = true,
    val hasAlpacaKeys: Boolean = false,
    val backgroundWatchSymbol: String = ""
)

class DeskViewModel(application: Application) : AndroidViewModel(application) {

    private val engine = PythonSkillEngine(application.applicationContext)
    val vault = SecureVault(application.applicationContext)

    private val _state = MutableStateFlow(DeskUiState())
    val state: StateFlow<DeskUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val initInfo = engine.initialize()
            _state.update {
                it.copy(
                    bundleInstalled = initInfo.optBoolean("bundle_installed", false),
                    analysisOnlyMode = vault.analysisOnlyMode,
                    paperOnlyLock = vault.paperOnlyLock,
                    hasAlpacaKeys = vault.alpacaKeyId.isNotEmpty() && vault.alpacaSecretKey.isNotEmpty()
                )
            }
            refreshWorkspace()
        }
        viewModelScope.launch {
            while (true) {
                val c = engine.fetchClocks()
                _state.update { it.copy(clocks = c) }
                delay(1_000L)
            }
        }
    }

    fun selectSection(section: DeskSection) {
        _state.update { it.copy(selectedSection = section) }
    }

    fun selectWorkspaceFile(name: String) {
        _state.update { it.copy(selectedFileName = name) }
    }

    fun executeSkill(skillKey: String, args: String) {
        if (_state.value.isRunning) return
        viewModelScope.launch {
            _state.update { it.copy(isRunning = true, activeSkillKey = skillKey) }
            val res = engine.runSkill(skillKey, args)
            val combined = buildString {
                if (res.stdout.isNotBlank()) append(res.stdout.trimEnd())
                if (res.stderr.isNotBlank()) {
                    if (isNotEmpty()) append("\n\n--- STDERR ---\n")
                    append(res.stderr.trimEnd())
                }
                if (isEmpty()) append("(Completed with exit code ${res.exitCode} and no console output)")
            }
            val (files, _) = engine.readWorkspace()
            _state.update {
                it.copy(
                    isRunning = false,
                    activeSkillKey = null,
                    lastCommand = "$ ${res.command}  [exit=${res.exitCode}]",
                    consoleOutput = combined,
                    lastExitOk = res.ok,
                    workspaceFiles = files,
                    gatePassed = res.gatePassed,
                    gateFingerprint = res.gateFingerprint,
                    gateReason = res.gateReason
                )
            }
        }
    }

    fun refreshWorkspace() {
        viewModelScope.launch {
            val (files, gate) = engine.readWorkspace()
            _state.update {
                it.copy(
                    workspaceFiles = files,
                    gatePassed = gate.optBoolean("passed", false),
                    gateFingerprint = gate.optString("fingerprint").takeIf { s -> s.isNotEmpty() },
                    gateReason = gate.optString("reason", "Unchecked")
                )
            }
        }
    }

    fun saveEditedJson(filename: String, content: String) {
        viewModelScope.launch {
            val res = engine.saveWorkspaceJson(filename, content)
            if (res.optBoolean("ok")) {
                refreshWorkspace()
                _state.update {
                    it.copy(
                        lastCommand = "Saved trader/$filename",
                        consoleOutput = "Updated trader/$filename successfully.",
                        lastExitOk = true
                    )
                }
            } else {
                _state.update {
                    it.copy(
                        lastCommand = "Failed saving trader/$filename",
                        consoleOutput = res.optString("error"),
                        lastExitOk = false
                    )
                }
            }
        }
    }

    fun updateVaultSettings(analysisOnly: Boolean, paperOnly: Boolean, keyId: String?, secret: String?) {
        vault.analysisOnlyMode = analysisOnly
        vault.paperOnlyLock = paperOnly
        if (keyId != null) vault.alpacaKeyId = keyId
        if (secret != null) vault.alpacaSecretKey = secret
        _state.update {
            it.copy(
                analysisOnlyMode = vault.analysisOnlyMode,
                paperOnlyLock = vault.paperOnlyLock,
                hasAlpacaKeys = vault.alpacaKeyId.isNotEmpty() && vault.alpacaSecretKey.isNotEmpty()
            )
        }
    }

    fun wipeVault() {
        vault.clearCredentials()
        _state.update {
            it.copy(
                analysisOnlyMode = true,
                paperOnlyLock = true,
                hasAlpacaKeys = false,
                consoleOutput = "Cleared Alpaca keys from Android Keystore and re-enabled Analysis-Only Safe Mode."
            )
        }
    }

    fun toggleBackgroundAlerts(symbol: String, enable: Boolean) {
        val wm = WorkManager.getInstance(getApplication())
        if (!enable || symbol.isBlank()) {
            wm.cancelUniqueWork("daytrader_alert_watch")
            _state.update { it.copy(backgroundWatchSymbol = "") }
            return
        }
        val cleanSym = symbol.trim().uppercase()
        val req = PeriodicWorkRequestBuilder<IntradayAlertWorker>(15, TimeUnit.MINUTES)
            .setInputData(Data.Builder().putString("symbol", cleanSym).build())
            .build()
        wm.enqueueUniquePeriodicWork("daytrader_alert_watch", ExistingPeriodicWorkPolicy.UPDATE, req)
        _state.update { it.copy(backgroundWatchSymbol = cleanSym) }
    }

    fun submitHumanConfirmedOrder(confirmText: String) {
        val fp = _state.value.gateFingerprint ?: return
        viewModelScope.launch {
            _state.update { it.copy(isRunning = true) }
            val res = engine.submitConfirmedOrder(
                apiKey = vault.alpacaKeyId,
                apiSecret = vault.alpacaSecretKey,
                paperOnly = vault.paperOnlyLock,
                fingerprint = fp,
                confirmText = confirmText
            )
            refreshWorkspace()
            val ok = res.optBoolean("ok", false)
            _state.update {
                it.copy(
                    isRunning = false,
                    lastExitOk = ok,
                    lastCommand = "Alpaca ${if (vault.paperOnlyLock) "PAPER" else "LIVE"} Order Submission",
                    consoleOutput = res.toString(2)
                )
            }
        }
    }
}
