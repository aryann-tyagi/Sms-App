package dev.localsms

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.provider.Telephony
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SmsActions(
    val back: () -> Unit = {}, val settings: () -> Unit = {}, val compose: () -> Unit = {},
    val open: (Long) -> Unit = {}, val markRead: (Long) -> Unit = {},
    val recipient: (String) -> Unit = {}, val draft: (String) -> Unit = {}, val send: () -> Unit = {},
    val clearError: () -> Unit = {}, val copy: (String) -> Boolean = { false },
    val categories: (Boolean) -> Unit = {}, val previews: (Boolean) -> Unit = {}, val autoCopy: (Boolean) -> Unit = {},
    val requestRole: () -> Unit = {}, val permissions: () -> Unit = {}, val defaultSettings: () -> Unit = {},
    val notifications: () -> Unit = {}, val appSettings: () -> Unit = {},
    val enableAutofill: () -> Unit = {}, val disableAutofill: () -> Unit = {},
    val contactsPermission: () -> Unit = {}, val simPermission: () -> Unit = {},
    val selectSim: (Int?) -> Unit = {}, val loadOlder: () -> Unit = {},
    val refreshInbox: () -> Unit = {}
)

@Composable fun SmsScreen(
    s: InboxState, model: InboxModel, requestRole: () -> Unit, defaultSettings: () -> Unit,
    contactsPermission: () -> Unit, simPermission: () -> Unit,
    requestPermissions: () -> Unit, notifications: () -> Unit, enableAutofill: () -> Unit,
    disableAutofill: () -> Unit, copy: (String) -> Boolean, appSettings: () -> Unit
) = SmsUi(s, SmsActions(model::back, model::settings, { model.compose() }, model::open,
    model::markRead, model::recipient, model::draft, model::send, { model.error(null) }, copy,
    model::categories, model::previews, model::autoCopy, requestRole, requestPermissions,
    defaultSettings, notifications, appSettings, enableAutofill, disableAutofill,
    contactsPermission, simPermission, model::selectSim, model::loadOlder, model::checkInbox))

private fun destination(s: InboxState) = when {
    s.settings -> "settings"
    !s.ready -> "setup"
    s.composing -> "compose"
    s.thread != null -> "thread:${s.thread}"
    else -> "inbox"
}

@Composable fun SmsUi(s: InboxState, actions: SmsActions) {
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    var roleWarning by remember { mutableStateOf(false) }
    var fillWarning by remember { mutableStateOf(false) }
    val copy: (String) -> Unit = { value ->
        if (actions.copy(value)) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            scope.launch { snackbar.currentSnackbarData?.dismiss(); snackbar.showSnackbar("Copied to clipboard", duration = SnackbarDuration.Short) }
        }
    }
    BackHandler(s.settings || s.thread != null || s.composing) { if (!s.sending) actions.back() }
    LaunchedEffect(s.thread, s.messages.firstOrNull()?.id, s.settings) {
        if (!s.settings && s.messages.any { it.incoming && !it.read }) s.thread?.let(actions.markRead)
    }
    val inbox = s.ready && !s.settings && !s.composing && s.thread == null
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            AnimatedVisibility(inbox, enter = fadeIn(tween(180)) + scaleIn(initialScale = .92f), exit = fadeOut(tween(100))) {
                val interactions = remember { MutableInteractionSource() }
                val pressed by interactions.collectIsPressedAsState()
                val scale by animateFloatAsState(if (pressed) .96f else 1f, spring(stiffness = Spring.StiffnessMedium), label = "compose press")
                ExtendedFloatingActionButton(onClick = actions.compose, modifier = Modifier.scale(scale),
                    icon = { Icon(Icons.Default.Add, null) }, text = { Text("New message") },
                    shape = RoundedCornerShape(22.dp), containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary, interactionSource = interactions)
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding()) {
            AnimatedVisibility(s.error != null, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                Surface(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.errorContainer) {
                    Row(Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(s.error.orEmpty(), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        IconButton(onClick = actions.clearError) { Icon(Icons.Default.Close, "Dismiss message") }
                    }
                }
            }
            AnimatedContent(targetState = destination(s), modifier = Modifier.weight(1f),
                transitionSpec = {
                    (fadeIn(tween(180, 35)) + slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) { it / 12 }) togetherWith
                        (fadeOut(tween(120)) + slideOutHorizontally(tween(180)) { -it / 18 }) using SizeTransform(clip = false)
                }, label = "screen transition") { route ->
                val previous = remember(route) { s }
                val page = if (route == destination(s)) s else previous
                when {
                    page.settings -> SettingsPage(page, actions, { fillWarning = true })
                    !page.ready -> SetupPage(page, actions, { roleWarning = true })
                    page.thread != null || page.composing -> ConversationPage(page, actions, copy)
                    else -> InboxPage(page, actions, copy)
                }
            }
        }
    }
    if (roleWarning) AlertDialog(onDismissRequest = { roleWarning = false }, icon = { Icon(Icons.Default.Email, null) },
        title = { Text("Make room for simpler SMS") },
        text = { Text("Foldnote will handle your text messages. Pictures, MMS groups and RCS aren’t supported. Incoming MMS cannot be recovered here. You can change your default app anytime.") },
        confirmButton = { TextButton(onClick = { roleWarning = false; actions.requestRole() }) { Text("Continue") } },
        dismissButton = { TextButton(onClick = { roleWarning = false }) { Text("Not now") } })
    if (fillWarning) AlertDialog(onDismissRequest = { fillWarning = false }, icon = { Icon(Icons.Default.Lock, null) },
        title = { Text("Fill a code with a tap") },
        text = { Text("Choose Foldnote as your Android autofill provider. This may replace your password manager. Compatible native OTP fields are supported; you approve every code and destination. Websites and arbitrary fields aren’t supported.") },
        confirmButton = { TextButton(onClick = { fillWarning = false; actions.enableAutofill() }) { Text("Open Android settings") } },
        dismissButton = { TextButton(onClick = { fillWarning = false }) { Text("Not now") } })
}

@Composable private fun InboxPage(s: InboxState, actions: SmsActions, copy: (String) -> Unit) {
    var search by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf<String?>(null) }
    var unreadOnly by rememberSaveable { mutableStateOf(false) }
    val now by produceState(System.currentTimeMillis()) { while (true) { delay(30_000); value = System.currentTimeMillis() } }
    val unread = remember(s.conversations) { s.conversations.sumOf { it.unread } }
    val recent = remember(s.conversations, now) { s.conversations.map { it.latest }.firstOrNull { it.incoming && MessageRules.recent(it.date, now) && MessageRules.otp(it.body) != null } }
    val rows = remember(s.conversations, search, category, unreadOnly, s.categories) {
        s.conversations.filter { row -> (!unreadOnly || row.unread > 0) &&
            (!s.categories || category == null || MessageRules.category(row.latest.body).name == category) &&
            (search.isBlank() || row.displayName.contains(search, true) || row.latest.address.contains(search, true) || row.latest.body.contains(search, true)) }
    }
    val listState = rememberLazyListState()
    LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = 18.dp, bottom = 110.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item(key = "heading") {
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Eyebrow("FOLDNOTE")
                    Text("Messages", style = MaterialTheme.typography.displaySmall, modifier = Modifier.padding(top = 5.dp))
                    Text(if (unread == 0) "A quiet space for your conversations." else "$unread unread ${if (unread == 1) "message" else "messages"}. All in one place.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                }
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surface) {
                    IconButton(onClick = actions.settings) { Icon(Icons.Default.Settings, "Settings", tint = MaterialTheme.colorScheme.onSurface) }
                }
            }
        }
        if (!s.receiveAllowed) item { OutlinedButton(onClick = actions.permissions) { Text("Allow incoming SMS") } }
        if (!s.contactsAllowed) item { TextButton(onClick = actions.contactsPermission) { Text("Show saved contact names") } }
        item(key = "search") {
            OutlinedTextField(search, { search = it }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                placeholder = { Text("Search your messages", style = MaterialTheme.typography.bodyMedium) },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                trailingIcon = { if (search.isNotEmpty()) IconButton(onClick = { search = "" }) { Icon(Icons.Default.Close, "Clear search") } },
                shape = RoundedCornerShape(20.dp), colors = OutlinedTextFieldDefaults.colors(
                    unfocusedBorderColor = Color.Transparent, focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = .45f),
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface, focusedContainerColor = MaterialTheme.colorScheme.surface))
        }
        item(key = "otp") {
            AnimatedVisibility(recent != null && search.isBlank(), enter = expandVertically(tween(220)) + fadeIn(), exit = shrinkVertically(tween(180)) + fadeOut()) {
                recent?.let { RecentCodeCard(it, s.autoCopy, copy) }
            }
        }
        item(key = "filters") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 4.dp)) {
                item { FilterPill("All", !unreadOnly && category == null) { unreadOnly = false; category = null } }
                item { FilterPill(if (unread > 0) "Unread $unread" else "Unread", unreadOnly) { unreadOnly = !unreadOnly; category = null } }
                if (s.categories) items(Category.entries, key = { it.name }) { c ->
                    FilterPill(c.label, category == c.name) { category = if (category == c.name) null else c.name; unreadOnly = false }
                }
            }
        }
        item(key = "label") {
            Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Eyebrow(if (search.isNotBlank()) "SEARCH RESULTS" else "CONVERSATIONS", Modifier.weight(1f))
                TextButton(onClick = actions.refreshInbox, enabled = !s.checkingInbox) {
                    Text(if (s.checkingInbox) "Refreshing…" else "Refresh")
                }
            }
            s.lastManualCheck?.let { checked ->
                Text("Inbox checked at " + DateFormat.getTimeInstance(DateFormat.MEDIUM).format(Date(checked)),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (s.loading && s.conversations.isEmpty()) item(key = "loading") {
            LinearProgressIndicator(Modifier.fillMaxWidth().clip(CircleShape), color = MaterialTheme.colorScheme.primary)
        }
        items(rows, key = { it.id }, contentType = { "conversation" }) { row ->
            ConversationCard(row, Modifier.animateItem(fadeInSpec = tween(180), placementSpec = spring(stiffness = Spring.StiffnessMediumLow))) { actions.open(row.id) }
        }
        if (rows.isEmpty() && !s.loading) item(key = "empty") {
            EmptyState(if (search.isNotBlank()) "Nothing matches yet" else if (unreadOnly) "You’re all caught up" else "Your inbox starts here",
                if (search.isNotBlank()) "Try another sender or a word from the latest message." else if (unreadOnly) "Take a breath. There’s nothing left to read." else "Your SMS conversations will appear here. Say hello to someone to get started.")
        }
        item(key = "privacy") {
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Lock, null, Modifier.size(12.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("  On your phone. Always yours.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable private fun RecentCodeCard(sms: Sms, autoCopy: Boolean, copy: (String) -> Unit) {
    val code = remember(sms.body) { MessageRules.otp(sms.body).orEmpty() }
    Box(Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(26.dp))
        .background(Brush.linearGradient(listOf(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.primaryContainer.copy(alpha = .55f))))) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Lock, null, Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                Text("  YOUR LATEST CODE", Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                StatusPill(if (autoCopy) "Auto-copy on" else "Ready to copy")
            }
            val largeText = LocalDensity.current.fontScale > 1.2f
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val details: @Composable () -> Unit = {
                    Column {
                        Text(code, fontFamily = FontFamily.Monospace, fontSize = if (code.length > 6) 27.sp else 32.sp,
                            fontWeight = FontWeight.Bold, letterSpacing = 2.sp, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text(sms.address, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = .75f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                val button: @Composable () -> Unit = {
                    FilledTonalButton(onClick = { copy(code) }, shape = RoundedCornerShape(15.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(containerColor = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.primary)) { Text("Copy code") }
                }
                if (maxWidth < 290.dp || largeText) Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { details(); button() }
                else Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.weight(1f)) { details() }; button() }
            }
        }
    }
}

@Composable private fun ConversationCard(row: Conversation, modifier: Modifier = Modifier, open: () -> Unit) {
    val unread = row.unread > 0
    val category = remember(row.latest.body) { MessageRules.category(row.latest.body) }
    Surface(onClick = open, modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface) {
        Row(Modifier.padding(15.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)) {
            SenderAvatar(row.displayName, category)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(row.displayName.ifBlank { "Unknown sender" }, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
                        fontWeight = if (unread) FontWeight.Bold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.width(8.dp))
                    Text(shortTime(row.latest.date), style = MaterialTheme.typography.labelSmall, color = if (unread) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(row.latest.body, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (unread) {
                        Spacer(Modifier.width(10.dp))
                        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary) {
                            Text(if (row.unread > 99) "99+" else row.unread.toString(), Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable private fun SenderAvatar(address: String, category: Category = Category.PERSONAL, small: Boolean = false) {
    val background = when (category) { Category.CODES -> MaterialTheme.colorScheme.primaryContainer; Category.TRANSACTIONS -> MaterialTheme.colorScheme.secondaryContainer; else -> MaterialTheme.colorScheme.surfaceContainer }
    val foreground = when (category) { Category.CODES -> MaterialTheme.colorScheme.onPrimaryContainer; Category.TRANSACTIONS -> MaterialTheme.colorScheme.onSecondaryContainer; else -> MaterialTheme.colorScheme.onSurfaceVariant }
    Box(Modifier.size(if (small) 42.dp else 50.dp).clip(RoundedCornerShape(if (small) 14.dp else 17.dp)).background(background), contentAlignment = Alignment.Center) {
        if (category == Category.CODES) Icon(Icons.Default.Lock, null, Modifier.size(21.dp), foreground)
        else Text(if (address.any(Char::isLetter)) address.filter(Char::isLetter).take(2).uppercase() else address.filter(Char::isDigit).takeLast(2).ifBlank { "?" },
            color = foreground, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable private fun ConversationPage(s: InboxState, actions: SmsActions, copy: (String) -> Unit) {
    val address = s.messages.firstOrNull()?.address.orEmpty()
    val sender = s.conversations.firstOrNull { it.id == s.thread }?.displayName ?: address
    val listState = rememberLazyListState()
    var lastMessage by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(s.messages.firstOrNull()?.id) {
        val id = s.messages.firstOrNull()?.id
        if (lastMessage != null && id != lastMessage && listState.firstVisibleItemIndex <= 1) listState.animateScrollToItem(0)
        lastMessage = id
    }
    Column(Modifier.fillMaxSize()) {
        PageHeader(if (s.composing) "New message" else sender.ifBlank { "Conversation" }, actions.back, enabled = !s.sending,
            subtitle = if (s.composing) "A little hello goes a long way" else if (sender != address) address else "Text message · SMS", trailing = {
                IconButton(onClick = actions.settings, enabled = !s.sending) { Icon(Icons.Default.Settings, "Settings") }
            })
        if (s.composing) OutlinedTextField(s.recipient, actions.recipient,
            Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 8.dp), label = { Text("To") }, placeholder = { Text("Phone number or short code") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true, enabled = !s.sending, shape = RoundedCornerShape(18.dp))
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = listState, reverseLayout = true, contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            itemsIndexed(s.messages, key = { _, sms -> sms.id }, contentType = { _, sms -> if (sms.incoming) "incoming" else "outgoing" }) { index, sms ->
                Column(Modifier.animateItem(fadeInSpec = tween(160), placementSpec = spring(stiffness = Spring.StiffnessMediumLow))) {
                    if (s.messages.getOrNull(index + 1)?.let { dayKey(it.date) != dayKey(sms.date) } != false) {
                        Text(dayLabel(sms.date), Modifier.fillMaxWidth().padding(vertical = 18.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    MessageBubble(sms, copy)
                }
            }
            if (s.hasOlder && !s.composing) item { TextButton(onClick = actions.loadOlder) { Text("Load older messages") } }
            if (s.messages.isEmpty()) item {
                EmptyState(if (s.composing) "Start a conversation" else "Opening your conversation",
                    if (s.composing) "Simple words can make someone’s day." else "Your messages will appear here.")
            }
        }
        Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 8.dp, shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 10.dp)) {
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(s.draft, actions.draft, Modifier.weight(1f), placeholder = { Text("Write a message…") }, maxLines = 5, enabled = !s.sending,
                        shape = RoundedCornerShape(20.dp), keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = Color.Transparent, focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = .35f),
                            unfocusedContainerColor = MaterialTheme.colorScheme.background, focusedContainerColor = MaterialTheme.colorScheme.background))
                    FilledIconButton(onClick = actions.send, enabled = !s.sending && s.draft.isNotBlank(), modifier = Modifier.size(56.dp), shape = RoundedCornerShape(18.dp)) {
                        Crossfade(s.sending, label = "send state") { sending ->
                            if (sending) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                            else Icon(Icons.AutoMirrored.Filled.Send, "Send SMS", Modifier.size(23.dp))
                        }
                    }
                }
                var chooseLine by remember { mutableStateOf(false) }
                Box {
                    val label = s.selectedSim?.let { id -> s.sims.firstOrNull { it.id == id }?.label ?: "SIM unavailable" } ?: "Phone default"
                    TextButton(onClick = { chooseLine = true }, enabled = !s.sending) { Text("Send using: $label ▾") }
                    DropdownMenu(expanded = chooseLine, onDismissRequest = { chooseLine = false }) {
                        DropdownMenuItem(text = { Text("Phone default") }, onClick = { actions.selectSim(null); chooseLine = false })
                        s.sims.forEach { line ->
                            DropdownMenuItem(text = { Text(line.label) }, onClick = { actions.selectSim(line.id); chooseLine = false })
                        }
                        if (!s.simAccess) DropdownMenuItem(text = { Text("Allow Phone access to list SIMs") }, onClick = { chooseLine = false; actions.simPermission() })
                        else if (s.sims.isEmpty()) DropdownMenuItem(text = { Text("No active SIMs found") }, onClick = {}, enabled = false)
                    }
                }
            }
        }
    }
}

@Composable private fun MessageBubble(sms: Sms, copy: (String) -> Unit) {
    val otp = remember(sms.body) { MessageRules.otp(sms.body) }
    val bubble = if (sms.incoming) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.primaryContainer
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (sms.incoming) Arrangement.Start else Arrangement.End) {
        Column(Modifier.widthIn(max = 340.dp).fillMaxWidth(.92f), horizontalAlignment = if (sms.incoming) Alignment.Start else Alignment.End) {
            Surface(shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = if (sms.incoming) 6.dp else 22.dp, bottomEnd = if (sms.incoming) 22.dp else 6.dp), color = bubble) {
                Column(Modifier.padding(17.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (otp != null) {
                        Eyebrow("VERIFICATION CODE")
                        Text(otp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 29.sp, letterSpacing = 3.sp, color = MaterialTheme.colorScheme.primary)
                    }
                    Text(sms.body, style = MaterialTheme.typography.bodyLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (otp != null) AssistChip(onClick = { copy(otp) }, label = { Text("Copy code") }, shape = RoundedCornerShape(12.dp))
                        AssistChip(onClick = { copy(sms.body) }, label = { Text("Copy SMS") }, shape = RoundedCornerShape(12.dp))
                    }
                }
            }
            val status = when (sms.type) {
                Telephony.Sms.MESSAGE_TYPE_SENT -> "Sent to carrier"
                Telephony.Sms.MESSAGE_TYPE_FAILED -> "Failed · some parts may be sent"
                Telephony.Sms.MESSAGE_TYPE_OUTBOX -> "Awaiting carrier"
                Telephony.Sms.MESSAGE_TYPE_QUEUED -> "Queued"
                Telephony.Sms.MESSAGE_TYPE_DRAFT -> "Draft"
                else -> null
            }
            Text(clockTime(sms.date) + (status?.let { " · $it" } ?: ""), Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                style = MaterialTheme.typography.labelSmall, color = if (sms.type == Telephony.Sms.MESSAGE_TYPE_FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable private fun SettingsPage(s: InboxState, a: SmsActions, enableAutofill: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        PageHeader("Make it yours", a.back, subtitle = "A few thoughtful little preferences")
        LazyColumn(contentPadding = PaddingValues(start = 22.dp, end = 22.dp, bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            item { Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                Row(Modifier.padding(20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Lock, null, Modifier.size(28.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                    Column { Text("Private comes standard", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text("No accounts. No trackers. No internet access.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = .8f)) }
                }
            } }
            item { Eyebrow("APPEARANCE") }
            item { SettingsCard {
                SettingSwitch("Light theme", "Turn off to use dark mode.", LocalLightTheme.current, LocalSelectLightTheme.current)
            } }
            item { Eyebrow("CODES & CONVENIENCE") }
            item { SettingsCard {
                SettingSwitch("Automatically copy OTPs", "New codes go to your clipboard while the phone is awake and unlocked. Replaces the current clipboard text.", s.autoCopy, a.autoCopy)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) { Text("Android autofill", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium); StatusPill(if (s.autofill && s.systemAutofill) "On" else "Optional") }
                    Text("Fill a recent code in supported apps, with your confirmation. May replace your password autofill provider.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = enableAutofill, enabled = s.ready) { Text("Set up") }
                        TextButton(onClick = a.disableAutofill) { Text("Turn off") }
                    }
                }
            } }
            item { Eyebrow("YOUR INBOX") }
            item { SettingsCard {
                SettingSwitch("Smart categories", "Organize conversations into codes, transactions, offers and personal messages. All on your phone.", s.categories, a.categories)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SettingSwitch("Notification previews", "Show message content while unlocked. Lock-screen notifications stay hidden.", s.previews, a.previews)
            } }
            item { Eyebrow("PHONE SETTINGS") }
            item { SettingsCard {
                SettingsLink("Contact names", if (s.contactsAllowed) "Allowed" else "Allow Contacts access", Icons.Default.Person, if (s.contactsAllowed) a.appSettings else a.contactsPermission)
                SettingsLink("SIM selection", if (s.simAccess) "Choose a SIM below each message" else "Allow Phone access to show active SIMs", Icons.Default.Settings, if (s.simAccess) a.appSettings else a.simPermission)
            } }
            item { SettingsCard {
                SettingsLink("Default SMS app", if (s.isDefault) "Foldnote is selected" else "Choose Foldnote", Icons.Default.Email, a.defaultSettings)
                HorizontalDivider(Modifier.padding(horizontal = 18.dp), color = MaterialTheme.colorScheme.outlineVariant)
                SettingsLink("Notifications", "Sounds, alerts and permission", Icons.Default.Settings, a.notifications)
                HorizontalDivider(Modifier.padding(horizontal = 18.dp), color = MaterialTheme.colorScheme.outlineVariant)
                SettingsLink("Background SMS delivery", "Open App info and check Battery or background activity if alerts stop.", Icons.Default.Email, a.appSettings)
                SettingsLink("App permissions", "Manage access in Android", Icons.Default.Lock, a.appSettings)
            } }
            item { SettingsCard {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("A note on privacy", style = MaterialTheme.typography.titleMedium)
                    Text("Copied text is marked sensitive. Apps you paste into and your keyboard may retain it. Codes arriving while locked are not copied later automatically; use Copy OTP after unlocking. Your phone may restrict automatic clipboard writes.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("SMS only: no MMS, pictures, RCS or group MMS. Android and other authorized apps may back up the shared SMS store. Foldnote disables its own backup.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } }
            item { Text("FOLDNOTE  /  1.3.2", Modifier.fillMaxWidth().padding(top = 10.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

@Composable private fun SetupPage(s: InboxState, a: SmsActions, requestRole: () -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(26.dp), verticalArrangement = Arrangement.spacedBy(22.dp)) {
        item { Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Eyebrow("FOLDNOTE", Modifier.weight(1f)); IconButton(onClick = a.settings) { Icon(Icons.Default.Settings, "Settings") }
        } }
        item {
            Box(Modifier.fillMaxWidth().height(185.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(172.dp).border(1.dp, MaterialTheme.colorScheme.primaryContainer, CircleShape))
                Box(Modifier.size(130.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = .45f)))
                Surface(Modifier.size(85.dp), shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.primary, shadowElevation = 10.dp) {
                    Box(contentAlignment = Alignment.Center) { Icon(Icons.Default.Email, null, Modifier.size(38.dp), tint = MaterialTheme.colorScheme.onPrimary) }
                }
            }
        }
        item { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Less noise.\nMore connection.", style = MaterialTheme.typography.displaySmall)
            Text("A calmer home for your messages. Quick codes, thoughtful details, and privacy built right in.", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } }
        item { SettingsCard {
            SetupBenefit("01", "Your messages, together", "Existing SMS conversations stay on your phone.")
            SetupBenefit("02", "Codes without the effort", "Auto-copy is on for new OTPs while unlocked. Turn it off anytime in Settings.")
            SetupBenefit("03", "Private from the start", "No internet access, accounts or tracking.")
        } }
        item { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = { if (s.isDefault) a.permissions() else requestRole() }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp), shape = RoundedCornerShape(18.dp)) {
                Text(if (s.isDefault) "Allow SMS access" else "Make Foldnote your default")
            }
            OutlinedButton(onClick = a.defaultSettings, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp), shape = RoundedCornerShape(18.dp)) { Text("Open default app settings") }
            Text("SMS only. MMS, pictures and RCS aren’t supported. Carrier charges may apply. Auto-copy replaces your current clipboard text.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = a.appSettings) { Text("Manage app permissions") }
        } }
    }
}

@Composable private fun SetupBenefit(number: String, title: String, description: String) {
    Row(Modifier.padding(18.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(number, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 3.dp))
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { Text(title, style = MaterialTheme.typography.titleMedium); Text(description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}
@Composable private fun PageHeader(title: String, back: () -> Unit, subtitle: String, enabled: Boolean = true, trailing: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 14.dp, top = 10.dp, bottom = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = back, enabled = enabled) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
        Column(Modifier.weight(1f).padding(start = 3.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        trailing()
    }
}
@Composable private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(23.dp), color = MaterialTheme.colorScheme.surface) { Column(content = content) }
}
@Composable private fun SettingSwitch(title: String, detail: String, checked: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) { Text(title, style = MaterialTheme.typography.titleMedium); Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        Switch(checked, change)
    }
}
@Composable private fun SettingsLink(title: String, detail: String, icon: ImageVector, click: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = click).padding(18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)) {
        Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f)) { Text(title, style = MaterialTheme.typography.titleMedium); Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
@Composable private fun FilterPill(label: String, selected: Boolean, click: () -> Unit) {
    val color by animateColorAsState(if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.surface, tween(150), label = "filter background")
    val text by animateColorAsState(if (selected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurfaceVariant, tween(150), label = "filter text")
    Surface(onClick = click, color = color, contentColor = text, shape = CircleShape) {
        Text(label, Modifier.padding(horizontal = 18.dp, vertical = 12.dp), style = MaterialTheme.typography.labelMedium)
    }
}
@Composable private fun StatusPill(text: String) {
    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surface.copy(alpha = .65f)) {
        Text(text, Modifier.padding(horizontal = 9.dp, vertical = 5.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
    }
}
@Composable private fun Eyebrow(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, style = MaterialTheme.typography.labelSmall, letterSpacing = 1.3.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
@Composable private fun EmptyState(title: String, description: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 36.dp, horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(66.dp).clip(RoundedCornerShape(23.dp)).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.Email, null, Modifier.size(28.dp), tint = MaterialTheme.colorScheme.primary)
        }
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Text(description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}
private fun clockTime(date: Long): String = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(date))
private fun dayKey(date: Long): String = SimpleDateFormat("yyyyMMdd", Locale.ROOT).format(Date(date))
private fun dayLabel(date: Long): String = if (dayKey(date) == dayKey(System.currentTimeMillis())) "Today" else DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(date))
private fun shortTime(date: Long): String = if (dayKey(date) == dayKey(System.currentTimeMillis())) clockTime(date) else SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(date))
