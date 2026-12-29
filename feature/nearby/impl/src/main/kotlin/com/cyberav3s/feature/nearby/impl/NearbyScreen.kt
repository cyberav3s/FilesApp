package com.cyberav3s.feature.nearby.impl

import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.navigationBarsPadding
import com.cyberav3s.core.designsystem.component.FilesSwitch
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.cyberav3s.core.designsystem.component.DialogButton
import com.cyberav3s.core.designsystem.component.DialogButtonStyle
import com.cyberav3s.core.designsystem.component.FilesBanner
import com.cyberav3s.core.designsystem.component.FilesDialog
import com.cyberav3s.core.designsystem.component.FilesHero
import com.cyberav3s.core.designsystem.component.FilesPrimaryButton
import com.cyberav3s.core.designsystem.component.FilesTextButton
import com.cyberav3s.core.designsystem.component.FilesTopBar
import com.cyberav3s.core.designsystem.icon.FilesIcon
import com.cyberav3s.core.designsystem.icon.FilesIcons
import com.cyberav3s.core.designsystem.theme.FilesTheme
import com.cyberav3s.core.ui.formatFileSize
import com.cyberav3s.core.ui.openAppDetailsSettings
import com.cyberav3s.feature.nearby.api.NearbyRoute
import com.cyberav3s.feature.nearby.api.NearbySendRoute
import java.io.File
import kotlin.math.cos
import kotlin.math.sin

fun NavGraphBuilder.nearbyScreen(onOpenTransfer: () -> Unit, onBack: () -> Unit) {
    composable<NearbyRoute> { NearbyDestination(initialSources = emptyList(), onOpenTransfer = onOpenTransfer, onBack = null) }
    composable<NearbySendRoute> { entry -> NearbyDestination(entry.toRoute<NearbySendRoute>().sources, onOpenTransfer, onBack) }
}

@Composable
private fun NearbyDestination(initialSources: List<String>, onOpenTransfer: () -> Unit, onBack: (() -> Unit)?, vm: NearbyViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val state by vm.uiState.collectAsStateWithLifecycle()
    var queued by rememberSaveable { mutableStateOf(false) }

    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        vm.onPermissionsResult(result.values.all { it })
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) { val src = uris.map { it.toString() }; if (vm.uiState.value.connected != null) vm.send(src) else vm.queue(src) }
    }

    LifecycleResumeEffect(vm) {
        vm.refreshReadiness()
        onPauseOrDispose { }
    }
    LaunchedEffect(state.blocker) {
        if (state.blocker != null) return@LaunchedEffect
        if (initialSources.isNotEmpty() && !queued) { vm.queue(initialSources); queued = true }
        vm.start()
    }
    DisposableEffect(vm) { onDispose { vm.onScreenHidden() } }
    LaunchedEffect(vm) {
        vm.events.collect { e ->
            when (e) {
                NearbyEvent.OpenTransfer -> onOpenTransfer()
                is NearbyEvent.Rejected -> com.cyberav3s.core.designsystem.component.FilesMessages.show(context, context.getString(R.string.nearby_rejected, e.peerName))
                NearbyEvent.ConnectFailed -> com.cyberav3s.core.designsystem.component.FilesMessages.show(context, R.string.nearby_connect_failed)
                is NearbyEvent.Disconnected -> com.cyberav3s.core.designsystem.component.FilesMessages.show(context, context.getString(R.string.nearby_disconnected, e.peerName))
            }
        }
    }

    NearbyScreen(
        state = state,
        onBack = onBack,
        onSend = { picker.launch(arrayOf("*/*")) },
        onPeer = vm::pair,
        onDisconnect = vm::disconnect,
        onFixBlocker = { blocker ->
            when {
                blocker == NearbyBlocker.PermissionsNeeded && state.permissionDenied -> context.openAppDetailsSettings()
                blocker == NearbyBlocker.PermissionsNeeded -> permissions.launch(NearbyReadiness.requestPermissions)
                else -> NearbyReadiness.settingsIntent(blocker)?.let { context.startSafely(it) }
            }
        },
        onWifiSettings = { context.startSafely(NearbyReadiness.wifiSettingsIntent()) },
        onChecklist = { item ->
            when (item) {
                ChecklistItem.Wifi -> context.startSafely(NearbyReadiness.wifiSettingsIntent())
                ChecklistItem.Bluetooth -> context.startSafely(
                    if (state.checklist.permissions) Intent(android.bluetooth.BluetoothAdapter.ACTION_REQUEST_ENABLE) else Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS),
                )
                ChecklistItem.Permissions -> if (state.permissionDenied) context.openAppDetailsSettings() else permissions.launch(NearbyReadiness.requestPermissions)
                ChecklistItem.Location -> NearbyReadiness.settingsIntent(NearbyBlocker.LocationOff)?.let { context.startSafely(it) }
            }
        },
        onRetryScan = vm::restart,
        onQuickShare = { if (!context.shareWithSystem(state.nearby.outbox.map { it.source })) com.cyberav3s.core.designsystem.component.FilesMessages.show(context, R.string.nearby_connect_failed) },
        onAccept = vm::accept,
        onReject = vm::reject,
        onCancelPairing = vm::cancelPairing,
    )
}

@Composable
internal fun NearbyScreen(
    state: NearbyUiState,
    onBack: (() -> Unit)?,
    onSend: () -> Unit,
    onPeer: (Peer) -> Unit,
    onDisconnect: () -> Unit,
    onFixBlocker: (NearbyBlocker) -> Unit,
    onWifiSettings: () -> Unit,
    onQuickShare: () -> Unit,
    onChecklist: (ChecklistItem) -> Unit = {},
    onRetryScan: () -> Unit = {},
    onAccept: (IncomingRequest) -> Unit,
    onReject: (IncomingRequest) -> Unit,
    onCancelPairing: () -> Unit,
    animateRadar: Boolean = true,
) {
    val colors = FilesTheme.colors
    val nearby = state.nearby
    val connected = state.connected
    Box(Modifier.fillMaxSize().background(colors.bgApp)) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            if (onBack != null) {
                FilesTopBar(stringResource(R.string.nearby_title), onBack, stringResource(R.string.nearby_back))
            } else {
                Row(
                    Modifier.fillMaxWidth().statusBarsPadding().heightIn(min = 52.dp).padding(start = 20.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.nearby_title),
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                    )
                }
            }
            val blocker = state.blocker
            if (blocker == NearbyBlocker.PermissionsNeeded || blocker == NearbyBlocker.BluetoothOff || blocker == NearbyBlocker.LocationOff) {
                Checklist(state.checklist, onChecklist, Modifier.weight(1f))
            } else if (blocker != null) {
                Blocker(blocker, state.permissionDenied, onFixBlocker, Modifier.weight(1f))
            } else if (connected == null && noDevices(nearby)) {
                Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Spacer(Modifier.weight(1f))
                    FilesHero(FilesIcons.Phone, stringResource(R.string.nearby_none_title), stringResource(R.string.nearby_none_body))
                    Spacer(Modifier.height(32.dp))
                    FilesPrimaryButton(stringResource(R.string.nearby_try_again), onRetryScan)
                    if (nearby.outbox.isNotEmpty()) FilesTextButton(stringResource(R.string.nearby_quick_share), onQuickShare, Modifier.padding(top = 8.dp))
                    Spacer(Modifier.weight(1f))
                    Spacer(Modifier.height(if (onBack == null) 96.dp else 32.dp))
                }
            } else {
                Column(Modifier.weight(1f).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Radar(
                        peers = if (connected == null && nearby.mode == NearbyMode.Scanning) nearby.peers else emptyList(),
                        connected = connected,
                        pulsing = animateRadar && (nearby.mode != NearbyMode.Idle || connected != null),
                        onPeer = onPeer,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.height(40.dp))
                    StatusText(state)
                    if (state.wifiOff && (nearby.mode != NearbyMode.Idle || connected != null)) {
                        FilesBanner(FilesIcons.WifiOff, stringResource(R.string.nearby_wifi_off), Modifier.padding(horizontal = 20.dp, vertical = 12.dp).clickable(onClick = onWifiSettings))
                    }
                }
                Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        ActionButton(FilesIcons.Send, stringResource(R.string.nearby_send), primary = true, enabled = nearby.transfer?.active != true, onClick = onSend, modifier = Modifier.weight(1f))
                        if (connected != null) ActionButton(FilesIcons.Close, stringResource(R.string.nearby_disconnect), primary = false, enabled = true, onClick = onDisconnect, modifier = Modifier.weight(1f))
                    }
                    if (connected == null && nearby.outbox.isNotEmpty()) {
                        FilesTextButton(stringResource(R.string.nearby_quick_share), onQuickShare, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall)
                    }
                    Spacer(Modifier.navigationBarsPadding())
                    Spacer(Modifier.height(if (onBack == null) com.cyberav3s.core.ui.TabBottomGap + com.cyberav3s.core.ui.LocalBottomOverlayPadding.current else 36.dp))
                }
            }
        }
        Dialogs(state, onAccept, onReject, onCancelPairing)
    }
}

/**
 * Sonar-style radar: soft discs ripple out from the centre and fade, and each discovered device
 * appears where a blip would, glowing briefly whenever a wave passes over it.
 */
@Composable
private fun Radar(
    peers: List<Peer>,
    connected: Link?,
    pulsing: Boolean,
    onPeer: (Peer) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FilesTheme.colors
    val still = com.cyberav3s.core.designsystem.motion.reduceMotion
    val period = if (pulsing) RADAR_WAVE_MS else RADAR_WAVE_MS * 2
    val phase = if (!still) {
        val transition = rememberInfiniteTransition(label = "radar")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(animation = tween(durationMillis = period, easing = LinearEasing), repeatMode = RepeatMode.Restart),
            label = "radarWave",
        ).value
    } else null

    // Stable slot per device so bubbles don't jump around as the list changes.
    val slots = remember { HashMap<String, Int>() }
    val ids = peers.map { it.endpointId }
    slots.keys.retainAll(ids.toSet())
    peers.forEach { p ->
        if (p.endpointId !in slots) {
            val free = RadarSlots.indices.firstOrNull { it !in slots.values }
            if (free != null) slots[p.endpointId] = free
        }
    }

    BoxWithConstraints(modifier.fillMaxWidth(0.82f).heightIn(max = 320.dp).aspectRatio(1f, matchHeightConstraintsFirst = false), contentAlignment = Alignment.Center) {
        val half = minOf(maxWidth, maxHeight) / 2
        val tint = if (connected != null) colors.success else colors.brand
        val placed = if (connected != null) listOf(Triple(Peer(connected.endpointId, connected.name), 0.62f, -90f))
        else peers.mapNotNull { p -> slots[p.endpointId]?.let { Triple(p, RadarRadius[it], RadarSlots[it]) } }

        Canvas(Modifier.fillMaxSize()) {
            val maxR = half.toPx()
            val coreR = 30.dp.toPx()
            val waves = if (phase == null) listOf(0.45f) else List(RADAR_WAVES) { k -> (phase + k / RADAR_WAVES.toFloat()) % 1f }
            val radii = waves.map { t -> val e = 1f - (1f - t) * (1f - t); coreR + (maxR - coreR) * e }
            waves.forEachIndexed { k, t ->
                val r = radii[k]
                val fade = if (phase == null) 0.8f else (1f - t) * minOf(1f, t / 0.08f)
                drawCircle(
                    brush = androidx.compose.ui.graphics.Brush.radialGradient(
                        0f to tint.copy(alpha = 0f), 0.55f to tint.copy(alpha = 0.05f * fade), 1f to tint.copy(alpha = 0.32f * fade),
                        center = center, radius = r,
                    ),
                    radius = r,
                )
                drawCircle(tint.copy(alpha = 0.7f * fade), radius = r, style = Stroke(width = 1.5.dp.toPx()))
            }

            // Glow under each device as a wave sweeps across it.
            placed.forEach { (_, frac, angle) ->
                val rad = Math.toRadians(angle.toDouble())
                val d = frac * maxR
                val at = androidx.compose.ui.geometry.Offset(center.x + d * cos(rad).toFloat(), center.y + d * sin(rad).toFloat() - 11.dp.toPx())
                val hit = if (phase == null) 0.4f else radii.zip(waves).maxOf { (r, t) -> (1f - kotlin.math.abs(r - d) / 36.dp.toPx()).coerceAtLeast(0f) * (1f - t) }
                if (hit > 0f) drawCircle(
                    brush = androidx.compose.ui.graphics.Brush.radialGradient(
                        0f to tint.copy(alpha = 0.55f * hit), 1f to tint.copy(alpha = 0f), center = at, radius = 44.dp.toPx(),
                    ),
                    radius = 44.dp.toPx(), center = at,
                )
            }
            if (connected != null) {
                drawLine(
                    color = colors.success.copy(alpha = 0.7f),
                    start = center,
                    end = center.copy(y = center.y - 0.62f * maxR + 24.dp.toPx()),
                    strokeWidth = 2.dp.toPx(),
                    pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx())),
                )
            }
        }

        Box(Modifier.size(56.dp).clip(CircleShape).background(colors.brand), contentAlignment = Alignment.Center) {
            FilesIcon(FilesIcons.Phone, stringResource(R.string.nearby_me), Modifier.size(26.dp), tint = colors.onBrand)
        }

        placed.forEach { (peer, frac, angle) ->
            androidx.compose.runtime.key(peer.endpointId) {
                val rad = Math.toRadians(angle.toDouble())
                val d = half * frac
                val appear = remember { androidx.compose.animation.core.Animatable(if (still) 1f else 0f) }
                LaunchedEffect(Unit) { appear.animateTo(1f, tween(380, easing = com.cyberav3s.core.designsystem.motion.FilesMotion.EaseOut)) }
                PeerBubble(
                    peer = peer,
                    onPeer = if (connected != null) ({ _: Peer -> }) else onPeer,
                    connected = connected != null,
                    modifier = Modifier
                        .offset(x = d * cos(rad).toFloat(), y = d * sin(rad).toFloat())
                        .graphicsLayer { alpha = appear.value; scaleX = 0.6f + 0.4f * appear.value; scaleY = 0.6f + 0.4f * appear.value },
                )
            }
        }
    }
}

private const val RADAR_WAVES = 2
private const val RADAR_WAVE_MS = 2_400

/** Distance of each radar slot from the centre, as a fraction of the radar radius (pairs with [RadarSlots]). */
private val RadarRadius = listOf(0.66f, 0.58f, 0.72f, 0.76f, 0.62f, 0.7f, 0.56f, 0.74f)

@Composable
private fun PeerBubble(peer: Peer, onPeer: (Peer) -> Unit, modifier: Modifier, connected: Boolean = false) {
    val colors = FilesTheme.colors
    Column(
        modifier.width(88.dp).clip(MaterialTheme.shapes.small)
            .clickable(enabled = !connected, role = Role.Button, onClickLabel = stringResource(R.string.nearby_pair)) { onPeer(peer) }
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(contentAlignment = Alignment.BottomEnd) {
            Box(
                Modifier.size(48.dp).clip(CircleShape).background(if (connected) colors.success else colors.surfaceHigh),
                contentAlignment = Alignment.Center,
            ) {
                FilesIcon(FilesIcons.Phone, null, Modifier.size(24.dp), tint = if (connected) colors.onBrand else colors.textPrimary)
            }
            if (connected) Box(
                Modifier.size(20.dp).clip(CircleShape).background(colors.bgApp).padding(2.dp).clip(CircleShape).background(colors.success),
                contentAlignment = Alignment.Center,
            ) { FilesIcon(FilesIcons.Check, null, Modifier.size(12.dp), tint = colors.onBrand) }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            peer.name, style = MaterialTheme.typography.bodySmall,
            color = if (connected) colors.textPrimary else colors.textSecondary,
            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun StatusText(state: NearbyUiState) {
    val colors = FilesTheme.colors
    val nearby = state.nearby
    val connected = state.connected
    val ready = nearby.outbox.takeIf { it.isNotEmpty() }?.let {
        pluralStringResource(R.plurals.nearby_ready, it.size, it.size, formatFileSize(it.sumOf { f -> f.sizeBytes }))
    }
    val (line1, line2) = when {
        connected != null -> stringResource(R.string.nearby_connected_to, connected.name) to stringResource(R.string.nearby_connected_hint)
        nearby.startFailed -> stringResource(R.string.nearby_start_failed) to null
        nearby.mode == NearbyMode.Scanning && nearby.peers.isEmpty() -> stringResource(R.string.nearby_looking) to (ready ?: stringResource(R.string.nearby_open_on_other))
        nearby.mode == NearbyMode.Scanning -> stringResource(R.string.nearby_tap_to_pair) to (ready ?: stringResource(R.string.nearby_visible_as, nearby.localName))
        else -> stringResource(R.string.nearby_idle) to stringResource(R.string.nearby_idle_hint)
    }
    Text(line1, Modifier.fillMaxWidth().padding(horizontal = 20.dp), style = MaterialTheme.typography.bodyLarge, color = if (connected != null) colors.textPrimary else colors.textSecondary, textAlign = TextAlign.Center)
    if (line2 != null) {
        Spacer(Modifier.height(6.dp))
        Text(line2, Modifier.fillMaxWidth().padding(horizontal = 32.dp), style = MaterialTheme.typography.labelMedium, color = colors.textTertiary, textAlign = TextAlign.Center)
    }
}

@Composable
private fun ActionButton(icon: Int, text: String, primary: Boolean, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = FilesTheme.colors
    val bg = if (primary) colors.brand else colors.surface
    val fg = if (primary) colors.onBrand else colors.textPrimary
    Row(
        modifier.heightIn(min = 52.dp).clip(CircleShape).background(bg.copy(alpha = if (enabled) 1f else 0.35f))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 18.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        FilesIcon(icon, null, Modifier.size(20.dp), tint = fg.copy(alpha = if (enabled) 1f else 0.6f))
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, color = fg.copy(alpha = if (enabled) 1f else 0.6f), maxLines = 1)
    }
}

@Composable
private fun Blocker(blocker: NearbyBlocker, denied: Boolean, onFix: (NearbyBlocker) -> Unit, modifier: Modifier) {
    val (icon, title, body) = when (blocker) {
        NearbyBlocker.PlayServicesMissing -> Triple(FilesIcons.Error, R.string.nearby_block_gms_title, R.string.nearby_block_gms_body)
        NearbyBlocker.NoBluetoothHardware -> Triple(FilesIcons.Error, R.string.nearby_block_hw_title, R.string.nearby_block_hw_body)
        NearbyBlocker.PermissionsNeeded -> Triple(FilesIcons.Nearby, R.string.nearby_block_perm_title, R.string.nearby_block_perm_body)
        NearbyBlocker.BluetoothOff -> Triple(FilesIcons.WifiOff, R.string.nearby_block_bt_title, R.string.nearby_block_bt_body)
        NearbyBlocker.LocationOff -> Triple(FilesIcons.WifiOff, R.string.nearby_block_loc_title, R.string.nearby_block_loc_body)
    }
    val action = when (blocker) {
        NearbyBlocker.PermissionsNeeded -> if (denied) R.string.nearby_open_settings else R.string.nearby_allow
        NearbyBlocker.BluetoothOff, NearbyBlocker.LocationOff -> R.string.nearby_open_settings
        else -> null
    }
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        FilesHero(icon, stringResource(title), stringResource(body))
        if (action != null) {
            Spacer(Modifier.height(40.dp))
            FilesPrimaryButton(stringResource(action), { onFix(blocker) }, Modifier.padding(horizontal = 56.dp))
        }
        Spacer(Modifier.height(96.dp))
    }
}

@Composable
private fun Dialogs(state: NearbyUiState, onAccept: (IncomingRequest) -> Unit, onReject: (IncomingRequest) -> Unit, onCancelPairing: () -> Unit) {
    state.nearby.incoming?.let { req ->
        FilesDialog(
            onDismissRequest = { onReject(req) },
            title = stringResource(R.string.nearby_pair_request_title, req.name),
            body = stringResource(R.string.nearby_incoming_body, req.code),
            actions = {
                DialogButton(stringResource(R.string.nearby_decline), { onReject(req) })
                DialogButton(stringResource(R.string.nearby_pair), { onAccept(req) }, style = DialogButtonStyle.Primary)
            },
        )
    }
    val link = state.nearby.link
    if (link != null && !link.connected) {
        FilesDialog(
            onDismissRequest = {},
            dismissible = false,
            title = stringResource(R.string.nearby_pairing_title, link.name),
            body = when {
                link.outgoing && link.code != null -> stringResource(R.string.nearby_waiting_body, link.code)
                else -> stringResource(R.string.nearby_connecting)
            },
            actions = { DialogButton(stringResource(R.string.nearby_cancel), onCancelPairing) },
        )
    }
}

private fun Context.startSafely(intent: Intent) {
    try { startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: ActivityNotFoundException) { }
}

private fun Context.shareWithSystem(sources: List<String>): Boolean {
    val uris = ArrayList(sources.mapNotNull { s ->
        if (s.startsWith("content://")) Uri.parse(s)
        else File(s).takeIf { it.isFile }?.let { FileProvider.getUriForFile(this, "$packageName.fileprovider", it) }
    })
    if (uris.isEmpty()) return false
    val intent = if (uris.size == 1) Intent(Intent.ACTION_SEND).setType("*/*").putExtra(Intent.EXTRA_STREAM, uris.first())
    else Intent(Intent.ACTION_SEND_MULTIPLE).setType("*/*").putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
    return try {
        startActivity(Intent.createChooser(intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) { false }
}

@Composable
private fun noDevices(nearby: NearbyState): Boolean {
    var timedOut by remember { mutableStateOf(false) }
    val scanning = nearby.mode == NearbyMode.Scanning && nearby.peers.isEmpty() && nearby.link == null
    LaunchedEffect(scanning) {
        timedOut = false
        if (scanning) { kotlinx.coroutines.delay(20_000); timedOut = true }
    }
    return scanning && timedOut
}

@Composable
private fun Checklist(list: NearbyChecklist, onItem: (ChecklistItem) -> Unit, modifier: Modifier) {
    val colors = FilesTheme.colors
    Column(modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp)) {
        Text(stringResource(R.string.nearby_checklist_title), Modifier.padding(top = 24.dp, bottom = 16.dp), style = MaterialTheme.typography.headlineSmall, color = colors.textPrimary)
        val rows = buildList {
            add(Triple(ChecklistItem.Wifi, list.wifi, Triple(FilesIcons.WifiTether, R.string.nearby_check_wifi, R.string.nearby_check_wifi_sub)))
            add(Triple(ChecklistItem.Bluetooth, list.bluetooth, Triple(FilesIcons.Network, R.string.nearby_check_bt, R.string.nearby_check_bt_sub)))
            add(Triple(ChecklistItem.Permissions, list.permissions, Triple(FilesIcons.Phone, R.string.nearby_check_perm, R.string.nearby_check_perm_sub)))
            list.location?.let { add(Triple(ChecklistItem.Location, it, Triple(FilesIcons.Pin, R.string.nearby_check_loc, R.string.nearby_check_loc_sub))) }
        }
        rows.forEach { (item, on, ui) ->
            val (icon, title, sub) = ui
            Row(
                Modifier.fillMaxWidth().heightIn(min = 60.dp).clickable(enabled = !on, role = Role.Switch) { onItem(item) }.padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilesIcon(icon, null, Modifier.size(22.dp), tint = if (on) colors.brand else colors.textSecondary)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(title), style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
                    Text(stringResource(sub), style = MaterialTheme.typography.bodySmall, color = colors.textTertiary)
                }
                FilesSwitch(on, if (on) null else ({ onItem(item) }))
            }
        }
        Spacer(Modifier.weight(1f))
        val next = rows.firstOrNull { (item, on, _) -> !on && item != ChecklistItem.Wifi }?.first ?: rows.firstOrNull { !it.second }?.first
        FilesPrimaryButton(stringResource(R.string.nearby_continue), { next?.let(onItem) }, Modifier.padding(bottom = 24.dp))
        Spacer(Modifier.height(64.dp))
    }
}
