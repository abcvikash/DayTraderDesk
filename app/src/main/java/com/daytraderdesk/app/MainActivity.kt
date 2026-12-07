package com.daytraderdesk.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.daytraderdesk.app.ui.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val darkScheme = darkColorScheme(
                primary = Color(0xFF4ADE80),
                secondary = Color(0xFF38BDF8),
                tertiary = Color(0xFFFBBF24),
                background = Color(0xFF0B1120),
                surface = Color(0xFF111827),
                surfaceVariant = Color(0xFF1E293B)
            )
            MaterialTheme(colorScheme = darkScheme) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    DayTraderAdaptiveApp()
                }
            }
        }
    }
}

@Composable
fun DayTraderAdaptiveApp(vm: DeskViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    var showConfirmOrderDialog by remember { mutableStateOf(false) }

    NavigationSuiteScaffold(
        navigationSuiteItems = {
            DeskSection.entries.forEach { sec ->
                item(
                    selected = state.selectedSection == sec,
                    onClick = { vm.selectSection(sec) },
                    icon = {
                        Icon(
                            imageVector = when (sec) {
                                DeskSection.DISCOVER -> Icons.Default.Radar
                                DeskSection.SETUP -> Icons.Default.Timeline
                                DeskSection.RISK_EXEC -> Icons.Default.VerifiedUser
                                DeskSection.RESEARCH -> Icons.Default.AccountBalance
                                DeskSection.SETTINGS -> Icons.Default.Security
                            },
                            contentDescription = sec.label
                        )
                    },
                    label = { Text(sec.label, maxLines = 1) }
                )
            }
        }
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            val isTabletExpanded = maxWidth >= 840.dp

            Column(modifier = Modifier.fillMaxSize()) {
                DualMarketClockHeader(state)

                if (isTabletExpanded) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(modifier = Modifier.weight(0.55f).fillMaxHeight()) {
                            PrimarySectionColumn(
                                state = state,
                                vm = vm,
                                isTablet = true,
                                onOpenBrokerConfirm = { showConfirmOrderDialog = true }
                            )
                        }
                        Box(modifier = Modifier.weight(0.45f).fillMaxHeight()) {
                            LiveConsoleAndWorkspacePane(state = state, vm = vm)
                        }
                    }
                } else {
                    PrimarySectionColumn(
                        state = state,
                        vm = vm,
                        isTablet = false,
                        onOpenBrokerConfirm = { showConfirmOrderDialog = true }
                    )
                }
            }
        }
    }

    if (showConfirmOrderDialog) {
        ThreeLockOrderDialog(
            state = state,
            onDismiss = { showConfirmOrderDialog = false },
            onConfirmSubmit = { typedYes ->
                showConfirmOrderDialog = false
                vm.submitHumanConfirmedOrder(typedYes)
            }
        )
    }
}

@Composable
fun DualMarketClockHeader(state: DeskUiState) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        tonalElevation = 3.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "DayTrader Desk • Pinned 3d0f4ef",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "NYSE: ${state.clocks.nyTime}  |  Local: ${state.clocks.localTime}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFCBD5E1)
                )
            }
            AssistChip(
                onClick = {},
                label = {
                    Text(
                        text = state.clocks.phase,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                colors = AssistChipDefaults.assistChipColors(
                    containerColor = if (state.clocks.isRth) Color(0xFF064E3B) else Color(0xFF334155)
                )
            )
        }
    }
}

@Composable
fun PrimarySectionColumn(
    state: DeskUiState,
    vm: DeskViewModel,
    isTablet: Boolean,
    onOpenBrokerConfirm: () -> Unit
) {
    val sectionSkills = remember(state.selectedSection) {
        ALL_11_SKILLS.filter { it.section == state.selectedSection }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = if (isTablet) 0.dp else 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 12.dp)
    ) {
        if (!state.bundleInstalled) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF451A03)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Upstream scripts note: Run `./scripts/fetch_pinned_skills.sh` before local Gradle build (or build via the included GitHub Actions workflow, which bundles commit 3d0f4ef automatically).",
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFFDE68A)
                    )
                }
            }
        }

        if (state.selectedSection == DeskSection.RISK_EXEC) {
            item {
                RiskGateBanner(state = state, onOpenBrokerConfirm = onOpenBrokerConfirm)
            }
        }

        if (state.selectedSection == DeskSection.SETTINGS) {
            item {
                SecurityAndVaultPanel(state = state, vm = vm)
            }
            item {
                WorkspaceEditorCard(state = state, vm = vm)
            }
        } else {
            items(sectionSkills, key = { it.key }) { spec ->
                SkillExecutionCard(
                    spec = spec,
                    isRunning = state.isRunning && state.activeSkillKey == spec.key,
                    globalBusy = state.isRunning,
                    onRun = { args -> vm.executeSkill(spec.key, args) }
                )
            }
        }

        if (!isTablet) {
            item {
                ConsoleOutputCard(state = state)
            }
        }
    }
}

@Composable
fun SkillExecutionCard(
    spec: SkillCardSpec,
    isRunning: Boolean,
    globalBusy: Boolean,
    onRun: (String) -> Unit
) {
    var argsText by remember(spec.key) { mutableStateOf(spec.defaultArgs) }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${spec.number} • ${spec.title}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = spec.scriptPath,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.secondary
                )
            }

            Text(
                text = spec.summary,
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF94A3B8)
            )

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                spec.presetArgs.forEach { (label, preset) ->
                    SuggestionChip(
                        onClick = { argsText = preset },
                        label = { Text(label, fontSize = 11.sp) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = argsText,
                    onValueChange = { argsText = it },
                    label = { Text("CLI Flags / Symbol") },
                    singleLine = true,
                    textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace, fontSize = 13.sp),
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = { onRun(argsText) },
                    enabled = !globalBusy
                ) {
                    if (isRunning) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Text("Run")
                    }
                }
            }
        }
    }
}

@Composable
fun RiskGateBanner(state: DeskUiState, onOpenBrokerConfirm: () -> Unit) {
    val container = if (state.gatePassed) Color(0xFF064E3B) else Color(0xFF1E293B)
    Card(
        colors = CardDefaults.cardColors(containerColor = container),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = if (state.gatePassed) "RISK GATE: PASS (Fingerprint ${state.gateFingerprint})"
                else "RISK GATE: LOCKED",
                fontWeight = FontWeight.Bold,
                color = if (state.gatePassed) Color(0xFF86EFAC) else Color(0xFFFCA5A5)
            )
            Text(text = state.gateReason, style = MaterialTheme.typography.bodySmall)

            Button(
                onClick = onOpenBrokerConfirm,
                enabled = state.gatePassed && !state.analysisOnlyMode && state.hasAlpacaKeys && !state.isRunning,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))
            ) {
                Text(
                    if (state.analysisOnlyMode) "Execution Disabled (Analysis-Only Mode ON)"
                    else if (!state.hasAlpacaKeys) "Add Paper Keys in Vault Tab to Transmit"
                    else "Open 3-Lock Human Order Confirmation"
                )
            }
        }
    }
}

@Composable
fun LiveConsoleAndWorkspacePane(state: DeskUiState, vm: DeskViewModel) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(modifier = Modifier.weight(0.48f)) {
            ConsoleOutputCard(state = state, fillHeight = true)
        }
        Box(modifier = Modifier.weight(0.52f)) {
            WorkspaceEditorCard(state = state, vm = vm, fillHeight = true)
        }
    }
}

@Composable
fun ConsoleOutputCard(state: DeskUiState, fillHeight: Boolean = false) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF020617)),
        modifier = if (fillHeight) Modifier.fillMaxSize() else Modifier.fillMaxWidth().heightIn(min = 180.dp, max = 320.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = state.lastCommand,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                color = if (state.lastExitOk) Color(0xFF4ADE80) else Color(0xFFF87171)
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = Color(0xFF1E293B))
            Text(
                text = state.consoleOutput,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                color = Color(0xFFE2E8F0),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            )
        }
    }
}

@Composable
fun WorkspaceEditorCard(state: DeskUiState, vm: DeskViewModel, fillHeight: Boolean = false) {
    val fileNames = state.workspaceFiles.keys.toList()
    val activeFile = if (state.selectedFileName in fileNames) state.selectedFileName else fileNames.firstOrNull() ?: "config.json"
    var editorText by remember(activeFile, state.workspaceFiles[activeFile]) {
        mutableStateOf(state.workspaceFiles[activeFile] ?: "{}")
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = if (fillHeight) Modifier.fillMaxSize() else Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Sandboxed trader/ JSON State Bus", fontWeight = FontWeight.Bold)
                TextButton(onClick = { vm.saveEditedJson(activeFile, editorText) }) {
                    Text("Save JSON")
                }
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                fileNames.forEach { name ->
                    FilterChip(
                        selected = name == activeFile,
                        onClick = { vm.selectWorkspaceFile(name) },
                        label = { Text(name, fontSize = 11.sp, fontFamily = FontFamily.Monospace) }
                    )
                }
            }

            OutlinedTextField(
                value = editorText,
                onValueChange = { editorText = it },
                textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 180.dp, max = 340.dp)
            )
        }
    }
}

@Composable
fun SecurityAndVaultPanel(state: DeskUiState, vm: DeskViewModel) {
    var keyId by remember { mutableStateOf("") }
    var secret by remember { mutableStateOf("") }
    var watchTicker by remember { mutableStateOf(state.backgroundWatchSymbol.ifEmpty { "TSLA" }) }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Android Keystore Vault & Safety Controls", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Analysis-Only Safe Mode (Recommended)", fontWeight = FontWeight.SemiBold)
                    Text("Blocks all outbound brokerage calls; 100% zero-credential operation.", style = MaterialTheme.typography.bodySmall, color = Color(0xFF94A3B8))
                }
                Switch(
                    checked = state.analysisOnlyMode,
                    onCheckedChange = { vm.updateVaultSettings(it, state.paperOnlyLock, null, null) }
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Enforce Alpaca Paper Endpoint Only", fontWeight = FontWeight.SemiBold)
                    Text("Routes strictly to paper-api.alpaca.markets.", style = MaterialTheme.typography.bodySmall, color = Color(0xFF94A3B8))
                }
                Switch(
                    checked = state.paperOnlyLock,
                    onCheckedChange = { vm.updateVaultSettings(state.analysisOnlyMode, it, null, null) }
                )
            }

            if (!state.analysisOnlyMode) {
                OutlinedTextField(
                    value = keyId,
                    onValueChange = { keyId = it },
                    label = { Text("Alpaca Paper API Key ID (AES-256 Keystore)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = secret,
                    onValueChange = { secret = it },
                    label = { Text("Alpaca Paper Secret Key") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        vm.updateVaultSettings(false, state.paperOnlyLock, keyId, secret)
                        keyId = ""
                        secret = ""
                    }) {
                        Text(if (state.hasAlpacaKeys) "Replace Encrypted Keys" else "Save to Keystore")
                    }
                    OutlinedButton(onClick = { vm.wipeVault() }) {
                        Text("Wipe Keys")
                    }
                }
            }

            HorizontalDivider(color = Color(0xFF1E293B))
            Text("Background Quote & 3:55 PM ET Flatten Notifications", fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = watchTicker,
                    onValueChange = { watchTicker = it },
                    label = { Text("Watch Symbol") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(onClick = { vm.toggleBackgroundAlerts(watchTicker, state.backgroundWatchSymbol.isEmpty()) }) {
                    Text(if (state.backgroundWatchSymbol.isEmpty()) "Start Watch" else "Stop (${state.backgroundWatchSymbol})")
                }
            }
        }
    }
}

@Composable
fun ThreeLockOrderDialog(
    state: DeskUiState,
    onDismiss: () -> Unit,
    onConfirmSubmit: (String) -> Unit
) {
    var typedYes by remember { mutableStateOf("") }
    val ordersPreview = state.workspaceFiles["orders.json"] ?: "No orders.json found"

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("3-Lock Order Confirmation (${if (state.paperOnlyLock) "PAPER" else "LIVE"})") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("SHA-256 Gate Fingerprint: ${state.gateFingerprint}", fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                Text(
                    text = ordersPreview,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF020617), RoundedCornerShape(8.dp))
                        .padding(8.dp)
                )
                OutlinedTextField(
                    value = typedYes,
                    onValueChange = { typedYes = it },
                    label = { Text("Type exact uppercase YES to transmit") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmSubmit(typedYes) },
                enabled = typedYes.trim() == "YES"
            ) {
                Text("Transmit Single Order")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
