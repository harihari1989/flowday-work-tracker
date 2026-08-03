package com.flowday.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.Workspaces
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val Ink = Color(0xFF20233B)
private val Muted = Color(0xFF76798D)
private val Canvas = Color(0xFFF7F7F9)
private val Paper = Color.White
private val Indigo = Color(0xFF5C67D9)
private val IndigoDark = Color(0xFF434DB8)
private val IndigoSoft = Color(0xFFEEF0FF)
private val Coral = Color(0xFFED8A64)
private val CoralSoft = Color(0xFFFFF1EB)
private val Mint = Color(0xFF5AB8A2)
private val MintSoft = Color(0xFFE9F7F3)
private val Line = Color(0xFFE8E7EE)

private enum class AppPage { PLAN, PIPELINE, INSIGHTS }

class MainActivity : ComponentActivity() {
    private lateinit var voicePlanner: OnDeviceVoicePlanner
    private lateinit var localPeerSync: LocalPeerSync

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        voicePlanner = OnDeviceVoicePlanner(this)
        localPeerSync = LocalPeerSync(this)
        val repository = TaskRepository(this)
        setContent {
            FlowdayTheme {
                FlowdayApp(
                    repository = repository,
                    localSync = localPeerSync,
                    voiceAvailable = voicePlanner.isAvailable,
                    startVoice = { onListening, onResult, onError ->
                        voicePlanner.listen(onListening, onResult, onError)
                    },
                    stopVoice = voicePlanner::stop,
                )
            }
        }
    }

    override fun onDestroy() {
        voicePlanner.destroy()
        localPeerSync.close()
        super.onDestroy()
    }
}

@Composable
private fun FlowdayTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Indigo,
            onPrimary = Color.White,
            primaryContainer = IndigoSoft,
            secondary = Coral,
            background = Canvas,
            surface = Paper,
            onSurface = Ink,
            outline = Line,
        ),
        content = content,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FlowdayApp(
    repository: TaskRepository,
    localSync: LocalPeerSync,
    voiceAvailable: Boolean,
    startVoice: (() -> Unit, (String) -> Unit, (String) -> Unit) -> Unit,
    stopVoice: () -> Unit,
) {
    val context = LocalContext.current
    var tasks by remember { mutableStateOf(repository.load()) }
    var area by remember { mutableStateOf(Area.WORK) }
    var horizon by remember { mutableStateOf(Horizon.DAY) }
    var page by remember { mutableStateOf(AppPage.PLAN) }
    var addOpen by remember { mutableStateOf(false) }
    var voiceOpen by remember { mutableStateOf(false) }
    var syncOpen by remember { mutableStateOf(false) }
    var syncCode by remember { mutableStateOf("") }
    var syncEntry by remember { mutableStateOf("") }
    var syncStatus by remember { mutableStateOf("Ready for a private phone-to-phone connection.") }
    var syncPeers by remember { mutableStateOf<List<NearbyFlowdayDevice>>(emptyList()) }
    var selectedPeer by remember { mutableStateOf<NearbyFlowdayDevice?>(null) }
    var voiceText by remember { mutableStateOf("") }
    var voiceReply by remember { mutableStateOf("Tell me what needs doing. I’ll turn it into a realistic plan entirely on this device.") }
    var listening by remember { mutableStateOf(false) }
    var pendingVoiceStart by remember { mutableStateOf(false) }
    var pendingNearbyAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    fun save(next: List<PlanTask>) {
        tasks = next
        repository.save(next)
    }

    fun mergeRemote(encoded: String) {
        runCatching {
            val merged = PeerMerge.merge(tasks, TaskCodec.decode(encoded))
            save(merged)
            syncStatus = "Sync complete — ${merged.size} tasks now include the newest edits from both phones."
        }.onFailure {
            syncStatus = "The other phone sent a plan this app version could not read."
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted && pendingVoiceStart) {
            startVoice(
                { listening = true },
                { transcript -> listening = false; voiceText = transcript; voiceReply = "I heard that. Tap compose and I’ll make the plan." },
                { message -> listening = false; voiceReply = message },
            )
        } else if (!granted) {
            voiceReply = "Microphone access is off. You can type below and the planner will still run locally."
        }
        pendingVoiceStart = false
    }

    val nearbyPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val action = pendingNearbyAction
        pendingNearbyAction = null
        if (granted) action?.invoke() else syncStatus = "Nearby devices access is needed only to find the other phone on local Wi-Fi."
    }

    fun withNearbyPermission(action: () -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.NEARBY_WIFI_DEVICES) == PackageManager.PERMISSION_GRANTED
        ) {
            action()
        } else {
            pendingNearbyAction = action
            nearbyPermissionLauncher.launch(Manifest.permission.NEARBY_WIFI_DEVICES)
        }
    }

    fun beginVoice() {
        voiceOpen = true
        if (!voiceAvailable) {
            voiceReply = "The Android on-device speech pack isn’t available on this phone. Type below; task composition still stays local."
            return
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            startVoice(
                { listening = true },
                { transcript -> listening = false; voiceText = transcript; voiceReply = "I heard that. Tap compose and I’ll make the plan." },
                { message -> listening = false; voiceReply = message },
            )
        } else {
            pendingVoiceStart = true
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    DisposableEffect(localSync) {
        onDispose { localSync.stopAll() }
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(Canvas)) {
        val expanded = maxWidth >= 800.dp
        Row(Modifier.fillMaxSize()) {
            if (expanded) {
                DesktopRail(page, area, onPage = { page = it }, onArea = { area = it; page = AppPage.PLAN })
            }
            Scaffold(
                modifier = Modifier.weight(1f),
                containerColor = Canvas,
                topBar = { AppTopBar(onVoice = ::beginVoice, onSync = { syncOpen = true }) },
                bottomBar = {
                    if (!expanded) {
                        MobileBar(page, onPage = { page = it }, onAdd = { addOpen = true }, onVoice = ::beginVoice)
                    }
                },
            ) { padding ->
                when (page) {
                    AppPage.PLAN -> PlanScreen(
                        modifier = Modifier.padding(padding),
                        tasks = tasks,
                        area = area,
                        horizon = horizon,
                        onArea = { area = it },
                        onHorizon = { horizon = it },
                        onAdd = { title -> save(listOf(LocalTaskComposer.compose(title, area, horizon)) + tasks) },
                        onOpenComposer = { addOpen = true },
                        onToggleStep = { taskId, stepId ->
                            val updatedAt = System.currentTimeMillis()
                            save(tasks.map { task ->
                                if (task.id == taskId) task.copy(
                                    steps = task.steps.map { step ->
                                        if (step.id == stepId) step.copy(done = !step.done, updatedAt = updatedAt) else step
                                    },
                                    updatedAt = updatedAt,
                                ) else task
                            })
                        },
                    )
                    AppPage.PIPELINE -> PipelineScreen(Modifier.padding(padding), tasks, onBack = { page = AppPage.PLAN })
                    AppPage.INSIGHTS -> InsightsScreen(Modifier.padding(padding), tasks)
                }
            }
        }
    }

    if (addOpen) {
        AddTaskDialog(
            area = area,
            horizon = horizon,
            onArea = { area = it },
            onHorizon = { horizon = it },
            onDismiss = { addOpen = false },
            onAdd = { title -> save(listOf(LocalTaskComposer.compose(title, area, horizon)) + tasks); addOpen = false },
        )
    }

    if (voiceOpen) {
        ModalBottomSheet(
            onDismissRequest = { stopVoice(); voiceOpen = false; listening = false },
            containerColor = Paper,
            dragHandle = null,
        ) {
            VoicePlannerSheet(
                text = voiceText,
                reply = voiceReply,
                listening = listening,
                voiceAvailable = voiceAvailable,
                onText = { voiceText = it },
                onListen = { if (listening) { stopVoice(); listening = false } else beginVoice() },
                onCompose = {
                    if (voiceText.isNotBlank()) {
                        val composed = LocalTaskComposer.composeVoice(voiceText, area, horizon)
                        save(composed + tasks)
                        voiceReply = if (composed.size > 1) "Done — I made ${composed.size} tasks and placed related errands in the same pipeline." else "Done — that outcome is now a short, clear sequence."
                        voiceText = ""
                    }
                },
            )
        }
    }

    if (syncOpen) {
        ModalBottomSheet(
            onDismissRequest = { localSync.stopAll(); syncOpen = false },
            containerColor = Paper,
        ) {
            LocalSyncSheet(
                pairingCode = syncCode,
                enteredCode = syncEntry,
                status = syncStatus,
                peers = syncPeers,
                selectedPeer = selectedPeer,
                onEnteredCode = { syncEntry = it.filter(Char::isDigit).take(8) },
                onSelectPeer = { selectedPeer = it },
                onHost = {
                    withNearbyPermission {
                        syncCode = ""
                        syncPeers = emptyList()
                        selectedPeer = null
                        localSync.startHosting(
                            payload = TaskCodec.encode(tasks),
                            onCode = { syncCode = it },
                            onRemotePayload = ::mergeRemote,
                            onStatus = { syncStatus = it },
                            onError = { syncStatus = it },
                        )
                    }
                },
                onDiscover = {
                    withNearbyPermission {
                        syncCode = ""
                        syncPeers = emptyList()
                        selectedPeer = null
                        localSync.discover(
                            onPeers = { syncPeers = it; if (it.size == 1) selectedPeer = it.first() },
                            onStatus = { syncStatus = it },
                            onError = { syncStatus = it },
                        )
                    }
                },
                onConnect = {
                    selectedPeer?.let { peer ->
                        localSync.connect(
                            device = peer,
                            pairingCode = syncEntry,
                            payload = TaskCodec.encode(tasks),
                            onRemotePayload = ::mergeRemote,
                            onStatus = { syncStatus = it },
                            onError = { syncStatus = it },
                        )
                    }
                },
            )
        }
    }
}

@Composable
private fun AppTopBar(onVoice: () -> Unit, onSync: () -> Unit) {
    Surface(color = Paper, shadowElevation = 0.dp) {
        Row(
            Modifier.fillMaxWidth().height(68.dp).padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BrandMark()
            Spacer(Modifier.width(9.dp))
            Text("Flowday", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Spacer(Modifier.weight(1f))
            IconButton(
                onClick = onSync,
                modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(MintSoft),
            ) { Icon(Icons.Rounded.Sync, "Local phone sync", tint = Mint, modifier = Modifier.size(20.dp)) }
            Spacer(Modifier.width(8.dp))
            AssistChip(
                onClick = onVoice,
                label = { Text("Plan by voice", fontSize = 12.sp) },
                leadingIcon = { Icon(Icons.Rounded.Mic, null, Modifier.size(17.dp)) },
                colors = AssistChipDefaults.assistChipColors(containerColor = Paper, labelColor = Muted, leadingIconContentColor = Indigo),
                border = AssistChipDefaults.assistChipBorder(enabled = true, borderColor = Line),
            )
        }
    }
}

@Composable
private fun LocalSyncSheet(
    pairingCode: String,
    enteredCode: String,
    status: String,
    peers: List<NearbyFlowdayDevice>,
    selectedPeer: NearbyFlowdayDevice?,
    onEnteredCode: (String) -> Unit,
    onSelectPeer: (NearbyFlowdayDevice) -> Unit,
    onHost: () -> Unit,
    onDiscover: () -> Unit,
    onConnect: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
        contentPadding = PaddingValues(bottom = 42.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(43.dp).clip(RoundedCornerShape(13.dp)).background(MintSoft), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Sync, null, tint = Mint)
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("LOCAL-ONLY SYNC", color = Mint, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    Text("Pair two Flowday phones", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        item {
            Text(
                "The phones find each other only on the same Wi-Fi, create a one-time encrypted connection, exchange plans directly, then merge the newest task and step edits. No account or outside server is used.",
                color = Muted,
                fontSize = 12.sp,
                lineHeight = 18.sp,
            )
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                Button(
                    onClick = onHost,
                    modifier = Modifier.weight(1f).height(47.dp),
                    shape = RoundedCornerShape(13.dp),
                ) {
                    Icon(Icons.Rounded.Wifi, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(7.dp))
                    Text("Share this phone", fontSize = 11.sp)
                }
                Button(
                    onClick = onDiscover,
                    modifier = Modifier.weight(1f).height(47.dp),
                    shape = RoundedCornerShape(13.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = IndigoSoft, contentColor = IndigoDark),
                ) {
                    Icon(Icons.Rounded.Sync, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(7.dp))
                    Text("Find nearby phone", fontSize = 11.sp)
                }
            }
        }
        if (pairingCode.isNotBlank()) {
            item {
                Surface(color = IndigoSoft, shape = RoundedCornerShape(15.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(17.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("ONE-TIME PAIRING CODE", color = Indigo, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                        Text(
                            pairingCode.chunked(4).joinToString(" "),
                            modifier = Modifier.padding(vertical = 7.dp),
                            fontSize = 30.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 2.sp,
                        )
                        Text("Read this code from the screen of this phone. It is never advertised on the network.", color = Muted, fontSize = 10.sp)
                    }
                }
            }
        }
        if (peers.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("NEARBY FLOWDAY PHONES", color = Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    peers.forEach { peer ->
                        FilterChip(
                            selected = selectedPeer?.id == peer.id,
                            onClick = { onSelectPeer(peer) },
                            label = { Text(peer.name.ifBlank { "Flowday phone" }) },
                            leadingIcon = { Icon(Icons.Rounded.Wifi, null, Modifier.size(17.dp)) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = IndigoSoft, selectedLabelColor = IndigoDark),
                        )
                    }
                }
            }
            item {
                OutlinedTextField(
                    value = enteredCode,
                    onValueChange = onEnteredCode,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("8-digit code shown on the other phone") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (enteredCode.length == 8 && selectedPeer != null) onConnect() }),
                    shape = RoundedCornerShape(13.dp),
                )
            }
            item {
                Button(
                    onClick = onConnect,
                    enabled = selectedPeer != null && enteredCode.length == 8,
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = RoundedCornerShape(13.dp),
                ) {
                    Icon(Icons.Rounded.Sync, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Connect, exchange & merge")
                }
            }
        }
        item { HorizontalDivider(color = Line) }
        item {
            Surface(color = Color(0xFFF1F2F8), shape = RoundedCornerShape(13.dp), modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(13.dp), verticalAlignment = Alignment.Top) {
                    Icon(Icons.Rounded.Wifi, null, tint = Indigo, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(9.dp))
                    Text(status, color = Color(0xFF5E6278), fontSize = 11.sp, lineHeight = 16.sp)
                }
            }
        }
        item {
            Text("Privacy design: local discovery reveals only a temporary Flowday device name. An ephemeral ECDH secret and PBKDF2-stretched code protect AES-GCM task data, and the socket closes after one exchange.", color = Muted, fontSize = 9.sp, lineHeight = 14.sp)
        }
    }
}

@Composable
private fun BrandMark() {
    Box(Modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).background(Indigo), contentAlignment = Alignment.Center) {
        Icon(Icons.Rounded.Workspaces, null, tint = Color.White, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun DesktopRail(page: AppPage, area: Area, onPage: (AppPage) -> Unit, onArea: (Area) -> Unit) {
    NavigationRail(containerColor = Paper, modifier = Modifier.width(112.dp).fillMaxHeight()) {
        Spacer(Modifier.height(18.dp))
        BrandMark()
        Spacer(Modifier.height(28.dp))
        RailItem(page == AppPage.PLAN, Icons.Rounded.Home, "Today") { onPage(AppPage.PLAN) }
        RailItem(page == AppPage.PIPELINE, Icons.Rounded.Route, "Pipelines") { onPage(AppPage.PIPELINE) }
        RailItem(page == AppPage.INSIGHTS, Icons.Rounded.BarChart, "Insights") { onPage(AppPage.INSIGHTS) }
        Spacer(Modifier.height(24.dp))
        Text("SPACES", fontSize = 9.sp, color = Muted, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        RailItem(area == Area.WORK, Icons.Rounded.Workspaces, "Work") { onArea(Area.WORK) }
        RailItem(area == Area.PERSONAL, Icons.Rounded.Home, "Personal") { onArea(Area.PERSONAL) }
        Spacer(Modifier.weight(1f))
        IconButton(onClick = {}) { Icon(Icons.Rounded.Settings, "Settings", tint = Muted) }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun RailItem(selected: Boolean, icon: ImageVector, label: String, onClick: () -> Unit) {
    NavigationRailItem(
        selected = selected,
        onClick = onClick,
        icon = { Icon(icon, null) },
        label = { Text(label, fontSize = 10.sp) },
        colors = androidx.compose.material3.NavigationRailItemDefaults.colors(
            selectedIconColor = Indigo,
            selectedTextColor = IndigoDark,
            indicatorColor = IndigoSoft,
            unselectedIconColor = Muted,
            unselectedTextColor = Muted,
        ),
    )
}

@Composable
private fun MobileBar(page: AppPage, onPage: (AppPage) -> Unit, onAdd: () -> Unit, onVoice: () -> Unit) {
    NavigationBar(containerColor = Paper, tonalElevation = 8.dp) {
        BottomItem(page == AppPage.PLAN, Icons.Rounded.Home, "Today") { onPage(AppPage.PLAN) }
        BottomItem(page == AppPage.PIPELINE, Icons.Rounded.Route, "Pipeline") { onPage(AppPage.PIPELINE) }
        NavigationBarItem(
            selected = false,
            onClick = onAdd,
            icon = { Box(Modifier.size(45.dp).clip(RoundedCornerShape(15.dp)).background(Indigo), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Add, "Add task", tint = Color.White) } },
            label = null,
        )
        BottomItem(page == AppPage.INSIGHTS, Icons.Rounded.BarChart, "Insights") { onPage(AppPage.INSIGHTS) }
        BottomItem(false, Icons.Rounded.Mic, "Voice", onVoice)
    }
}

@Composable
private fun RowScope.BottomItem(selected: Boolean, icon: ImageVector, label: String, onClick: () -> Unit) {
    NavigationBarItem(
        selected = selected,
        onClick = onClick,
        icon = { Icon(icon, null) },
        label = { Text(label, fontSize = 9.sp) },
        colors = NavigationBarItemDefaults.colors(
            selectedIconColor = Indigo,
            selectedTextColor = Indigo,
            indicatorColor = IndigoSoft,
            unselectedIconColor = Muted,
            unselectedTextColor = Muted,
        ),
    )
}

@Composable
private fun PlanScreen(
    modifier: Modifier,
    tasks: List<PlanTask>,
    area: Area,
    horizon: Horizon,
    onArea: (Area) -> Unit,
    onHorizon: (Horizon) -> Unit,
    onAdd: (String) -> Unit,
    onOpenComposer: () -> Unit,
    onToggleStep: (String, String) -> Unit,
) {
    var quickText by remember { mutableStateOf("") }
    val visible = tasks.filter { it.area == area && it.horizon == horizon }
    val periodTasks = tasks.filter { it.horizon == horizon }
    val stepCount = periodTasks.sumOf { it.steps.size }
    val doneCount = periodTasks.sumOf { task -> task.steps.count { it.done } }
    val progress = if (stepCount == 0) 0f else doneCount.toFloat() / stepCount
    val openMinutes = visible.sumOf { it.openMinutes }
    val focusTask = visible.firstOrNull { it.progress < 100 }
    val errands = tasks.filter { it.horizon == Horizon.DAY && it.kind == TaskKind.ERRAND && it.progress < 100 }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 22.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Text(if (area == Area.WORK) "WORKSPACE" else "PERSONAL SPACE", fontSize = 10.sp, color = Indigo, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    Spacer(Modifier.height(6.dp))
                    Text("Good morning.", fontSize = 29.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp)
                    Text("${visible.count { it.progress < 100 }} open tasks · about ${minutes(openMinutes)} planned", fontSize = 12.sp, color = Muted, modifier = Modifier.padding(top = 7.dp))
                }
                Box(Modifier.size(58.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(progress = { progress }, color = Indigo, trackColor = Line, strokeWidth = 6.dp, strokeCap = StrokeCap.Round)
                    Text("${(progress * 100).toInt()}%", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        item { AreaSwitch(area, onArea) }
        item { HorizonSwitch(horizon, onHorizon) }
        item {
            OutlinedTextField(
                value = quickText,
                onValueChange = { quickText = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Add a task — Flowday will compose the steps", fontSize = 12.sp) },
                leadingIcon = { Icon(Icons.Rounded.Add, null, tint = Indigo) },
                trailingIcon = {
                    IconButton(onClick = {
                        if (quickText.isBlank()) onOpenComposer() else { onAdd(quickText); quickText = "" }
                    }) { Icon(if (quickText.isBlank()) Icons.Rounded.AutoAwesome else Icons.AutoMirrored.Rounded.Send, "Compose", tint = Indigo) }
                },
                shape = RoundedCornerShape(15.dp),
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (quickText.isNotBlank()) { onAdd(quickText); quickText = "" } }),
            )
        }
        if (focusTask != null && horizon == Horizon.DAY) {
            item { FocusCard(focusTask) }
        }
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(if (area == Area.WORK) Indigo else Coral))
                Spacer(Modifier.width(7.dp))
                Text(if (area == Area.WORK) "Work plan" else "Personal plan", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Spacer(Modifier.weight(1f))
                Text("${visible.size} tasks", color = Muted, fontSize = 10.sp)
            }
        }
        if (visible.isEmpty()) {
            item { EmptyPlan(onOpenComposer) }
        } else {
            items(visible, key = { it.id }) { task -> TaskCard(task, onToggleStep) }
        }
        if (errands.isNotEmpty()) {
            item { ErrandPipelineCard(errands) }
        }
        item { Spacer(Modifier.height(18.dp)) }
    }
}

@Composable
private fun AreaSwitch(area: Area, onArea: (Area) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Area.entries.forEach { item ->
            FilterChip(
                selected = area == item,
                onClick = { onArea(item) },
                label = { Text(if (item == Area.WORK) "Work" else "Personal") },
                leadingIcon = { Box(Modifier.size(8.dp).clip(CircleShape).background(if (item == Area.WORK) Indigo else Coral)) },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = if (item == Area.WORK) IndigoSoft else CoralSoft, selectedLabelColor = if (item == Area.WORK) IndigoDark else Coral),
                border = FilterChipDefaults.filterChipBorder(enabled = true, selected = area == item, borderColor = Line, selectedBorderColor = Color.Transparent),
            )
        }
    }
}

@Composable
private fun HorizonSwitch(horizon: Horizon, onHorizon: (Horizon) -> Unit) {
    Surface(color = Color(0xFFEFEFF3), shape = RoundedCornerShape(14.dp)) {
        Row(Modifier.fillMaxWidth().padding(4.dp)) {
            Horizon.entries.forEach { item ->
                Surface(
                    modifier = Modifier.weight(1f).clickable { onHorizon(item) },
                    color = if (horizon == item) Paper else Color.Transparent,
                    shape = RoundedCornerShape(10.dp),
                    shadowElevation = if (horizon == item) 2.dp else 0.dp,
                ) {
                    Column(Modifier.padding(vertical = 9.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(item.name.lowercase().replaceFirstChar { it.uppercase() }, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (horizon == item) IndigoDark else Muted)
                        Text(when (item) { Horizon.DAY -> "Today"; Horizon.WEEK -> "Aug 3–9"; Horizon.MONTH -> "August"; Horizon.YEAR -> "2026" }, fontSize = 8.sp, color = Muted)
                    }
                }
            }
        }
    }
}

@Composable
private fun FocusCard(task: PlanTask) {
    var running by remember { mutableStateOf(false) }
    var seconds by remember { mutableIntStateOf(25 * 60) }
    LaunchedEffect(running) {
        while (running && seconds > 0) { delay(1_000); seconds -= 1 }
        if (seconds == 0) { running = false; seconds = 25 * 60 }
    }
    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF30344F)), shape = RoundedCornerShape(17.dp)) {
        Column(Modifier.padding(17.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text("✦  FOCUS NEXT", color = Color(0xFFAEB4FF), fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    Text(task.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.padding(top = 7.dp))
                    Text(task.steps.firstOrNull { !it.done }?.title ?: "Everything is complete", color = Color(0xFFBFC2D3), fontSize = 11.sp, modifier = Modifier.padding(top = 5.dp))
                }
                Text("%02d:%02d".format(seconds / 60, seconds % 60), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
            Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.LinearProgressIndicator(
                    progress = { task.progress / 100f },
                    modifier = Modifier.weight(1f).height(5.dp).clip(CircleShape),
                    color = Color(0xFF8F98FB),
                    trackColor = Color.White.copy(alpha = .13f),
                )
                Spacer(Modifier.width(12.dp))
                Button(
                    onClick = { running = !running },
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF3F4FF), contentColor = IndigoDark),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Icon(if (running) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, Modifier.size(17.dp))
                    Spacer(Modifier.width(4.dp)); Text(if (running) "Pause" else "Start", fontSize = 10.sp)
                }
            }
        }
    }
}

@Composable
private fun TaskCard(task: PlanTask, onToggleStep: (String, String) -> Unit) {
    var expanded by remember(task.id) { mutableStateOf(task.id == "launch-brief") }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Paper),
        border = CardDefaults.outlinedCardBorder(),
        shape = RoundedCornerShape(15.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(39.dp).clip(RoundedCornerShape(12.dp)).background(if (task.kind == TaskKind.ERRAND) CoralSoft else IndigoSoft),
                contentAlignment = Alignment.Center,
            ) { Icon(if (task.kind == TaskKind.ERRAND) Icons.Rounded.Route else Icons.Rounded.TaskAlt, null, tint = if (task.kind == TaskKind.ERRAND) Coral else Indigo, modifier = Modifier.size(19.dp)) }
            Column(Modifier.weight(1f).padding(horizontal = 11.dp)) {
                Text(task.title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${task.whenLabel} · ${minutes(task.steps.sumOf { it.minutes })} · ${task.steps.size} steps", color = Muted, fontSize = 9.sp, modifier = Modifier.padding(top = 4.dp))
                androidx.compose.material3.LinearProgressIndicator(
                    progress = { task.progress / 100f },
                    modifier = Modifier.fillMaxWidth(.45f).padding(top = 7.dp).height(4.dp).clip(CircleShape),
                    color = Indigo,
                    trackColor = Line,
                )
            }
            Text("${task.progress}%", color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Icon(Icons.Rounded.ExpandMore, "Show steps", tint = Muted)
        }
        AnimatedVisibility(expanded) {
            Column {
                HorizontalDivider(color = Line)
                task.steps.forEach { step ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onToggleStep(task.id, step.id) }.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = step.done,
                            onCheckedChange = { onToggleStep(task.id, step.id) },
                            colors = CheckboxDefaults.colors(checkedColor = Mint),
                        )
                        Column(Modifier.weight(1f)) {
                            Text(step.title, fontSize = 11.sp, color = if (step.done) Muted else Ink, textDecoration = if (step.done) TextDecoration.LineThrough else TextDecoration.None)
                            Text("${step.minutes} min", fontSize = 9.sp, color = Muted, modifier = Modifier.padding(top = 2.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ErrandPipelineCard(tasks: List<PlanTask>) {
    Card(colors = CardDefaults.cardColors(containerColor = Paper), border = CardDefaults.outlinedCardBorder(), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(17.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(36.dp).clip(RoundedCornerShape(11.dp)).background(CoralSoft), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Route, null, tint = Coral) }
                Column(Modifier.padding(start = 10.dp)) { Text("Errand pipeline", fontWeight = FontWeight.Bold, fontSize = 14.sp); Text("One route, fewer context switches", color = Muted, fontSize = 10.sp) }
            }
            Surface(Modifier.fillMaxWidth().padding(top = 15.dp), color = Canvas, shape = RoundedCornerShape(11.dp)) {
                Row(Modifier.padding(11.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Rounded.Route, null, tint = Indigo, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Column { Text("North loop", fontWeight = FontWeight.SemiBold, fontSize = 11.sp); Text("12:30–1:30 PM · saves about 25 min", color = Muted, fontSize = 9.sp) } }
            }
            tasks.forEachIndexed { index, task ->
                Row(Modifier.padding(top = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(25.dp).clip(CircleShape).background(IndigoSoft), contentAlignment = Alignment.Center) { Text("${index + 1}", color = Indigo, fontWeight = FontWeight.Bold, fontSize = 9.sp) }
                    Column(Modifier.padding(start = 10.dp)) { Text(task.title, fontWeight = FontWeight.SemiBold, fontSize = 11.sp); Text(task.steps.firstOrNull { !it.done }?.title.orEmpty(), color = Muted, fontSize = 9.sp) }
                }
            }
        }
    }
}

@Composable
private fun EmptyPlan(onAdd: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 42.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(54.dp).clip(RoundedCornerShape(17.dp)).background(IndigoSoft), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.AutoAwesome, null, tint = Indigo) }
        Text("This space is wide open", fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(top = 15.dp))
        Text("Add an outcome and Flowday will compose the next few steps.", color = Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
        Button(onClick = onAdd, modifier = Modifier.padding(top = 16.dp), shape = RoundedCornerShape(11.dp)) { Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(5.dp)); Text("Add the first task") }
    }
}

@Composable
private fun PipelineScreen(modifier: Modifier, tasks: List<PlanTask>, onBack: () -> Unit) {
    val active = tasks.filter { it.progress < 100 }
    val lanes = active.groupBy { it.lane }
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
            Text("SMART SEQUENCING", color = Indigo, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Text("Work in streams,\nnot a pile.", fontWeight = FontWeight.Bold, fontSize = 31.sp, lineHeight = 34.sp, modifier = Modifier.padding(top = 7.dp))
            Text("Independent tasks can move in parallel. Dependent steps stay in a clear sequence.", color = Muted, fontSize = 12.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 9.dp))
        }
        item {
            Surface(color = IndigoSoft, shape = RoundedCornerShape(14.dp)) {
                Row(Modifier.fillMaxWidth().padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Route, null, tint = Indigo)
                    Column(Modifier.padding(start = 10.dp)) { Text("${lanes.size} active lanes · ${active.size} outcomes moving", fontWeight = FontWeight.Bold, fontSize = 12.sp); Text("About 45 minutes saved through batching", color = Muted, fontSize = 10.sp) }
                }
            }
        }
        lanes.forEach { (lane, laneTasks) ->
            item { Text(lane, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.padding(top = 6.dp)) }
            items(laneTasks, key = { it.id }) { task ->
                Card(colors = CardDefaults.cardColors(containerColor = Paper), border = CardDefaults.outlinedCardBorder(), shape = RoundedCornerShape(15.dp)) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(8.dp).clip(CircleShape).background(if (task.area == Area.WORK) Indigo else Coral)); Spacer(Modifier.width(6.dp)); Text(task.area.name.lowercase(), color = Muted, fontSize = 9.sp) }
                        Text(task.title, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp))
                        Text(task.steps.firstOrNull { !it.done }?.title.orEmpty(), color = Muted, fontSize = 10.sp, modifier = Modifier.padding(top = 5.dp))
                        androidx.compose.material3.LinearProgressIndicator(progress = { task.progress / 100f }, modifier = Modifier.fillMaxWidth().padding(top = 13.dp).height(5.dp).clip(CircleShape), color = Indigo, trackColor = Line)
                    }
                }
            }
        }
        item { Spacer(Modifier.height(30.dp)) }
    }
}

@Composable
private fun InsightsScreen(modifier: Modifier, tasks: List<PlanTask>) {
    val completedMinutes = tasks.flatMap { it.steps }.filter { it.done }.sumOf { it.minutes }
    val completed = tasks.count { it.progress == 100 }
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            Text("A GENTLE REVIEW", color = Indigo, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Text("Your time is\nbecoming visible.", fontWeight = FontWeight.Bold, fontSize = 31.sp, lineHeight = 34.sp, modifier = Modifier.padding(top = 7.dp))
            Text("Use patterns as clues, not grades. The goal is a plan you can trust.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 9.dp))
        }
        item { InsightCard("THIS WEEK", minutes(completedMinutes), "of intentional progress", Icons.Rounded.BarChart, dark = true) }
        item { InsightCard("OUTCOMES", completed.toString(), "completed without crowding the day", Icons.Rounded.CheckCircle) }
        item { InsightCard("PLAN RELIABILITY", "72%", "realistic on five of the last seven days", Icons.Rounded.TaskAlt) }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = CoralSoft), shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.padding(20.dp)) {
                    Text("BEST PATTERN", color = Coral, fontWeight = FontWeight.Bold, fontSize = 9.sp, letterSpacing = 1.sp)
                    Text("Your strongest focus window begins around 9:00 AM.", color = Color(0xFF6F533B), fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(top = 10.dp))
                    Text("Protect the first 90 minutes for work that needs judgment; batch messages after.", color = Color(0xFF987359), fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp))
                }
            }
        }
        item { Spacer(Modifier.height(30.dp)) }
    }
}

@Composable
private fun InsightCard(label: String, value: String, helper: String, icon: ImageVector, dark: Boolean = false) {
    val background = if (dark) Color(0xFF30344F) else Paper
    val foreground = if (dark) Color.White else Ink
    Card(colors = CardDefaults.cardColors(containerColor = background), border = if (dark) null else CardDefaults.outlinedCardBorder(), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.fillMaxWidth().padding(20.dp)) {
            Icon(icon, null, tint = if (dark) Color(0xFFAEB4FF) else Indigo)
            Text(label, color = if (dark) Color(0xFFAEB4FF) else Indigo, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 18.dp))
            Text(value, color = foreground, fontSize = 36.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 5.dp))
            Text(helper, color = if (dark) Color(0xFFBFC2D3) else Muted, fontSize = 11.sp)
        }
    }
}

@Composable
private fun AddTaskDialog(area: Area, horizon: Horizon, onArea: (Area) -> Unit, onHorizon: (Horizon) -> Unit, onDismiss: () -> Unit, onAdd: (String) -> Unit) {
    var title by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.AutoAwesome, null, tint = Indigo) },
        title = { Text("What would you like to move forward?", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(title, { title = it }, modifier = Modifier.fillMaxWidth(), placeholder = { Text("Prepare the roadmap, pick up groceries…") }, minLines = 3, shape = RoundedCornerShape(13.dp))
                AreaSwitch(area, onArea)
                HorizonSwitch(horizon, onHorizon)
                Surface(color = Canvas, shape = RoundedCornerShape(10.dp)) { Text("Flowday will create a short sequence, estimate each step, and group related errands.", color = Muted, fontSize = 10.sp, lineHeight = 15.sp, modifier = Modifier.padding(11.dp)) }
            }
        },
        confirmButton = { Button(onClick = { if (title.isNotBlank()) onAdd(title) }, enabled = title.isNotBlank(), shape = RoundedCornerShape(10.dp)) { Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(17.dp)); Spacer(Modifier.width(6.dp)); Text("Compose task") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        shape = RoundedCornerShape(20.dp),
        containerColor = Paper,
    )
}

@Composable
private fun VoicePlannerSheet(
    text: String,
    reply: String,
    listening: Boolean,
    voiceAvailable: Boolean,
    onText: (String) -> Unit,
    onListen: () -> Unit,
    onCompose: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(20.dp).padding(bottom = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            BrandMark(); Spacer(Modifier.width(10.dp)); Column { Text("Plan with Flowday", fontWeight = FontWeight.Bold, fontSize = 16.sp); Text(if (voiceAvailable) "On-device voice + local planner" else "Local typed planner", color = Muted, fontSize = 10.sp) }
        }
        Surface(Modifier.fillMaxWidth().padding(top = 18.dp), color = Canvas, shape = RoundedCornerShape(14.dp)) { Text(reply, fontSize = 12.sp, lineHeight = 18.sp, modifier = Modifier.padding(14.dp)) }
        IconButton(
            onClick = onListen,
            modifier = Modifier.padding(top = 24.dp).size(72.dp).clip(CircleShape).background(if (listening) Coral else Indigo),
            enabled = voiceAvailable,
        ) { Icon(if (listening) Icons.Rounded.Pause else Icons.Rounded.Mic, if (listening) "Stop listening" else "Start listening", tint = Color.White, modifier = Modifier.size(29.dp)) }
        Text(if (listening) "Listening on device…" else if (voiceAvailable) "Tap to speak" else "Voice pack unavailable", color = Muted, fontSize = 10.sp, modifier = Modifier.padding(top = 8.dp))
        OutlinedTextField(
            value = text,
            onValueChange = onText,
            modifier = Modifier.fillMaxWidth().padding(top = 20.dp),
            placeholder = { Text("Or type what you need to do…") },
            trailingIcon = { IconButton(onClick = onCompose, enabled = text.isNotBlank()) { Icon(Icons.AutoMirrored.Rounded.Send, "Compose plan", tint = Indigo) } },
            shape = RoundedCornerShape(13.dp),
        )
        Text("Task decomposition and saved plans stay on this device.", color = Muted, fontSize = 9.sp, modifier = Modifier.padding(top = 11.dp))
    }
}

private fun minutes(value: Int): String = when {
    value < 60 -> "${value}m"
    value % 60 == 0 -> "${value / 60}h"
    else -> "${value / 60}h ${value % 60}m"
}
