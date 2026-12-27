package ro.sorin.sscaner

import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.window.DialogProperties
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Surface
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint as AndroidPaint
import android.graphics.Path as AndroidPath
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.runtime.DisposableEffect
import android.graphics.BitmapFactory
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.DateFormat
import java.util.Date
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

@Composable
fun AppRoot(activity: MainActivity) {
    val dark = when (activity.themeMode) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    SscanerTheme(dark = dark, accent = FolderAccents[activity.accentIndex]) {
        val doc = activity.preview
        when {
            !activity.unlocked -> LockScreen(activity)
            activity.showGuide -> GuideScreen(activity)
            activity.showSettings -> SettingsScreen(activity)
            doc != null -> PageEditorScreen(activity, doc)
            else -> BrowserScreen(activity)
        }
        activity.expiryPending?.let { doc ->
            ExpiryDialog(
                current = activity.store.getMeta(doc).expires,
                onDismiss = { activity.expiryPending = null },
                onPick = { date ->
                    activity.expiryPending = null
                    activity.setExpiry(doc, date)
                },
            )
        }
        activity.securePending?.let { pending ->
            SecureShareDialog(
                onDismiss = { activity.securePending = null },
                onConfirm = { password ->
                    activity.securePending = null
                    activity.shareDocSecure(pending, password)
                },
            )
        }
    }
}

/** Miniaturi ale primei pagini, păstrate în memorie ca să nu le randezi la fiecare derulare. */
private object ThumbCache {
    private val cache = LruCache<String, Bitmap>(60)

    fun get(file: File): Bitmap? {
        val key = "${file.absolutePath}:${file.lastModified()}"
        cache.get(key)?.let { return it }
        val bitmap = runCatching { PdfOps.renderPage(file, 0, 240) }.getOrNull() ?: return null
        cache.put(key, bitmap)
        return bitmap
    }
}

// ---------------------------------------------------------------------------
// Blocare și setări
// ---------------------------------------------------------------------------

@Composable
private fun LockScreen(activity: MainActivity) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("SSCANER", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.docs_locked),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = { activity.authenticate() }) {
            Text(stringResource(R.string.unlock))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsScreen(activity: MainActivity) {
    var legal by remember { mutableStateOf<String?>(null) }
    BackHandler(enabled = legal == null) { activity.showSettings = false }
    val context = LocalContext.current
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings)) },
                navigationIcon = {
                    IconButton(onClick = { activity.showSettings = false }) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
            )
        },
    ) { padding ->
        // Derulabil: pe ecrane mici sau cu fontul mărit, linkurile de jos (confidențialitate, termeni) rămân accesibile.
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            SettingSwitch(
                title = stringResource(R.string.auto_rename),
                subtitle = stringResource(R.string.auto_rename_sub),
                checked = activity.autoRenameEnabled,
                onChange = { activity.setAutoRename(it) },
            )
            SettingSwitch(
                title = stringResource(R.string.grid_view),
                subtitle = null,
                checked = activity.gridView,
                onChange = { activity.setGrid(it) },
            )
            SettingSwitch(
                title = stringResource(R.string.lock),
                subtitle = stringResource(R.string.lock_sub),
                checked = activity.lockEnabled,
                onChange = { activity.setLock(it) },
            )

            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.sorting), style = MaterialTheme.typography.labelLarge)
            Row {
                ChoiceButton(stringResource(R.string.sort_date), activity.sortMode == SortMode.DATE) { activity.setSort(SortMode.DATE) }
                ChoiceButton(stringResource(R.string.sort_name), activity.sortMode == SortMode.NAME) { activity.setSort(SortMode.NAME) }
            }

            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.theme), style = MaterialTheme.typography.labelLarge)
            Row {
                ChoiceButton(stringResource(R.string.theme_system), activity.themeMode == "system") { activity.setTheme("system") }
                ChoiceButton(stringResource(R.string.theme_light), activity.themeMode == "light") { activity.setTheme("light") }
                ChoiceButton(stringResource(R.string.theme_dark), activity.themeMode == "dark") { activity.setTheme("dark") }
            }

            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.accent_title), style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                val accentNames = stringArrayResource(R.array.accent_names)
                FolderAccents.forEachIndexed { index, color ->
                    val isSelected = activity.accentIndex == index
                    // Zona de atingere are 48 dp, cercul desenat rămâne de 36 dp.
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable { activity.setAccent(index) }
                            .semantics {
                                contentDescription = accentNames[index]
                                selected = isSelected
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(color)
                                .border(
                                    width = if (isSelected) 3.dp else 0.dp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    shape = CircleShape,
                                ),
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            TextButton(onClick = { activity.showGuide = true }) {
                Text(stringResource(R.string.guide))
            }

            Spacer(Modifier.height(24.dp))
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    stringResource(R.string.settings_footer, version),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.Center) {
                    TextButton(onClick = { legal = "privacy" }) {
                        Text(stringResource(R.string.privacy), style = MaterialTheme.typography.labelSmall)
                    }
                    TextButton(onClick = { legal = "terms" }) {
                        Text(stringResource(R.string.terms), style = MaterialTheme.typography.labelSmall)
                    }
                    TextButton(onClick = { activity.openUrl("https://github.com/sorinminu") }) {
                        Text("GitHub", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }

    legal?.let { kind ->
        AlertDialog(
            onDismissRequest = { legal = null },
            title = { Text(if (kind == "privacy") stringResource(R.string.privacy) else stringResource(R.string.terms)) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        stringResource(if (kind == "privacy") R.string.legal_privacy else R.string.legal_terms),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { legal = null }) { Text(stringResource(R.string.close)) }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GuideScreen(activity: MainActivity) {
    BackHandler { activity.showGuide = false }
    val titles = stringArrayResource(R.array.guide_titles)
    val bodies = stringArrayResource(R.array.guide_bodies)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.guide)) },
                navigationIcon = {
                    IconButton(onClick = { activity.showGuide = false }) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            items(titles.size) { index ->
                val title = titles[index]
                val body = bodies[index]
                Column {
                    Text(title, style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(4.dp))
                    Text(body, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun SettingSwitch(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun ChoiceButton(label: String, selected: Boolean, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.semantics { this.selected = selected }) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// ---------------------------------------------------------------------------
// Ecranul principal: navigare, căutare, selecție, dialoguri
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun BrowserScreen(activity: MainActivity) {
    val store = activity.store
    val current = activity.folder ?: store.root
    val version = activity.version
    val isRoot = current == store.root
    val sort = activity.sortMode

    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var menuOpen by remember { mutableStateOf(false) }
    var selMenuOpen by remember { mutableStateOf(false) }
    var showNewFolder by remember { mutableStateOf(false) }
    var iconFor by remember { mutableStateOf<StoreItem.Folder?>(null) }
    var renaming by remember { mutableStateOf<StoreItem?>(null) }
    var deleting by remember { mutableStateOf<List<StoreItem>>(emptyList()) }
    var moving by remember { mutableStateOf<List<StoreItem>>(emptyList()) }
    var tagging by remember { mutableStateOf<StoreItem.Document?>(null) }
    var lanOpen by rememberSaveable { mutableStateOf(false) }
    var smartRemove by remember { mutableStateOf<String?>(null) }

    // Selecția ține de folderul în care a fost făcută: la schimbarea folderului se golește.
    LaunchedEffect(current) { selected = emptySet() }

    if (lanOpen) {
        LanShareDialog(root = store.root, onDismiss = { lanOpen = false })
    }

    val folderItems = remember(current, version, sort) { store.list(current, sort) }
    // Căutarea și documentele recente parcurg tot depozitul: în fundal, nu la fiecare tastă pe firul principal.
    val results by produceState(emptyList<StoreItem.Document>(), query, version) {
        value = withContext(Dispatchers.IO) { store.search(query) }
    }
    val recents by produceState(emptyList<StoreItem.Document>(), version, isRoot) {
        value = if (isRoot) withContext(Dispatchers.IO) { store.recents(6) } else emptyList()
    }
    // Documentele care expiră în cel mult 30 de zile (și cele deja expirate), afișate primele pe ecranul principal.
    val expiring by produceState(emptyList<Pair<StoreItem.Document, LocalDate>>(), version, isRoot) {
        value = if (isRoot) {
            withContext(Dispatchers.IO) {
                runCatching { store.expiringWithin(ExpiryReminders.MILESTONES.first().toLong()) }.getOrDefault(emptyList())
            }
        } else {
            emptyList()
        }
    }
    val crumbs = remember(current, version) { store.crumbs(current) }
    val selectedItems = folderItems.filter { it.file.absolutePath in selected }
    val selectedDocs = selectedItems.filterIsInstance<StoreItem.Document>()

    BackHandler(enabled = selected.isNotEmpty() || searching || !isRoot) {
        when {
            selected.isNotEmpty() -> selected = emptySet()
            searching -> {
                searching = false
                query = ""
            }
            else -> activity.goUp()
        }
    }

    Scaffold(
        topBar = {
            if (selected.isNotEmpty()) {
                TopAppBar(
                    title = { Text(stringResource(R.string.selected_count, selected.size)) },
                    navigationIcon = {
                        IconButton(onClick = { selected = emptySet() }) {
                            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.cancel))
                        }
                    },
                    actions = {
                        Box {
                            IconButton(onClick = { selMenuOpen = true }) {
                                Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.actions))
                            }
                            DropdownMenu(expanded = selMenuOpen, onDismissRequest = { selMenuOpen = false }) {
                                if (selectedItems.size == 1) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.rename)) },
                                        onClick = {
                                            selMenuOpen = false
                                            renaming = selectedItems.first()
                                        },
                                    )
                                }
                                if (selectedItems.size == 1 && selectedItems.first() is StoreItem.Folder) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.folder_icon_menu)) },
                                        onClick = {
                                            selMenuOpen = false
                                            iconFor = selectedItems.first() as StoreItem.Folder
                                        },
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.move)) },
                                    onClick = {
                                        selMenuOpen = false
                                        moving = selectedItems
                                    },
                                )
                                if (selectedDocs.isNotEmpty()) {
                                    val allFavorite = selectedDocs.all { store.getMeta(it).favorite }
                                    DropdownMenuItem(
                                        text = { Text(stringResource(if (allFavorite) R.string.unfavorite else R.string.favorite)) },
                                        onClick = {
                                            selMenuOpen = false
                                            activity.setFavoriteFor(selectedDocs, !allFavorite)
                                        },
                                    )
                                }
                                if (selectedDocs.size >= 2 && selectedDocs.size == selectedItems.size) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.merge)) },
                                        onClick = {
                                            selMenuOpen = false
                                            activity.combineDocs(selectedDocs)
                                            selected = emptySet()
                                        },
                                    )
                                }
                                if (selectedDocs.size == 1 && selectedItems.size == 1) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.tags)) },
                                        onClick = {
                                            selMenuOpen = false
                                            tagging = selectedDocs.first()
                                        },
                                    )
                                }
                                if (selectedDocs.size == 1 && selectedItems.size == 1) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.expiry_date)) },
                                        onClick = {
                                            selMenuOpen = false
                                            activity.askExpiry(selectedDocs.first())
                                        },
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.delete)) },
                                    onClick = {
                                        selMenuOpen = false
                                        deleting = selectedItems
                                    },
                                )
                            }
                        }
                    },
                )
            } else {
                TopAppBar(
                    title = {
                        Text(
                            if (isRoot) "SSCANER" else current.name,
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = if (isRoot) 2.sp else 0.sp,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    navigationIcon = {
                        if (!isRoot) {
                            IconButton(onClick = { activity.goUp() }) {
                                Icon(Icons.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                            }
                        }
                    },
                    actions = {
                        IconButton(onClick = {
                            searching = !searching
                            query = ""
                        }) {
                            Icon(
                                if (searching) Icons.Filled.Close else Icons.Filled.Search,
                                contentDescription = if (searching) stringResource(R.string.close) else stringResource(R.string.search),
                            )
                        }
                        if (searching && query.isNotBlank()) {
                            val saved = query.trim() in activity.smartFolders
                            IconButton(onClick = {
                                if (saved) activity.removeSmartFolder(query.trim()) else activity.saveSmartFolder(query)
                            }) {
                                Icon(
                                    if (saved) Icons.Filled.Star else StarOutlineIcon,
                                    contentDescription = if (saved) stringResource(R.string.smart_remove) else stringResource(R.string.smart_save),
                                )
                            }
                        }
                        if (!searching) {
                            IconButton(onClick = { showNewFolder = true }) {
                                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.new_folder))
                            }
                            Box {
                                IconButton(onClick = { menuOpen = true }) {
                                    Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.more))
                                }
                                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                    val gridOn = activity.gridView
                                    DropdownMenuItem(
                                        text = { Text(if (gridOn) "✓  ${stringResource(R.string.grid)}" else stringResource(R.string.grid)) },
                                        onClick = {
                                            menuOpen = false
                                            activity.setGrid(true)
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(if (!gridOn) "✓  ${stringResource(R.string.list)}" else stringResource(R.string.list)) },
                                        onClick = {
                                            menuOpen = false
                                            activity.setGrid(false)
                                        },
                                    )
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = { Text(if (sort == SortMode.NAME) "✓  ${stringResource(R.string.sort_name)}" else stringResource(R.string.sort_name)) },
                                        onClick = {
                                            menuOpen = false
                                            activity.setSort(SortMode.NAME)
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(if (sort == SortMode.DATE) "✓  ${stringResource(R.string.sort_date)}" else stringResource(R.string.sort_date)) },
                                        onClick = {
                                            menuOpen = false
                                            activity.setSort(SortMode.DATE)
                                        },
                                    )
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.id_card_both)) },
                                        onClick = {
                                            menuOpen = false
                                            activity.startIdScan()
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.lan_menu)) },
                                        onClick = {
                                            menuOpen = false
                                            lanOpen = true
                                        },
                                    )
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.reindex)) },
                                        onClick = {
                                            menuOpen = false
                                            activity.reindexAll()
                                        },
                                    )
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.settings)) },
                                        onClick = {
                                            menuOpen = false
                                            activity.showSettings = true
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.import_pdf)) },
                                        onClick = {
                                            menuOpen = false
                                            activity.pickPdf()
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.export_backup)) },
                                        onClick = {
                                            menuOpen = false
                                            activity.exportBackup()
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.restore_backup)) },
                                        onClick = {
                                            menuOpen = false
                                            activity.pickBackup()
                                        },
                                    )
                                }
                            }
                        }
                    },
                )
            }
        },
        floatingActionButton = {
            if (selected.isEmpty() && !searching) {
                ExtendedFloatingActionButton(
                    onClick = { activity.startScan() },
                    elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 0.dp, pressedElevation = 0.dp),
                    icon = { Icon(CameraIcon, contentDescription = null) },
                    text = { Text(stringResource(R.string.scan), style = MaterialTheme.typography.labelLarge) },
                )
            }
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (!searching) {
                BreadcrumbRow(crumbs = crumbs, onOpen = { activity.openFolder(it) })
            }
            if (activity.ocrRunning > 0) {
                OcrStatus()
            }
            if (searching) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.search_hint)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                )
            }
            val list: List<StoreItem> = if (searching) results else folderItems
            val folderRows = if (searching) emptyList<StoreItem.Folder>() else list.filterIsInstance<StoreItem.Folder>()
            val docRows = if (searching) list else list.filterIsInstance<StoreItem.Document>()
            val showSmart = !searching && activity.smartFolders.isNotEmpty()
            val showRecents = !searching && recents.isNotEmpty()
            val showExpiring = !searching && expiring.isNotEmpty()
            val listPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 96.dp)
            val smartRow: @Composable () -> Unit = {
                SmartFolderRow(
                    names = activity.smartFolders.toList(),
                    onOpen = {
                        query = it
                        searching = true
                    },
                    onRemove = { smartRemove = it },
                )
            }
            val expiringRow: @Composable () -> Unit = {
                ExpiringRow(items = expiring, onOpen = { activity.preview = it })
            }
            val recentsRow: @Composable () -> Unit = {
                RecentsRow(recents = recents, onOpen = { activity.preview = it })
            }
            val emptyBox: @Composable () -> Unit = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp, horizontal = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    EmptyState(searching = searching, hasQuery = query.isNotBlank())
                }
            }
            // Folderele inteligente și documentele recente se derulează odată cu lista,
            // ca pe ecrane mici sau în modul peisaj să rămână loc pentru documente.
            if (activity.gridView && !searching) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.weight(1f),
                    contentPadding = listPadding,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (showExpiring) item(span = { GridItemSpan(maxLineSpan) }) { expiringRow() }
                    if (showSmart) item(span = { GridItemSpan(maxLineSpan) }) { smartRow() }
                    if (showRecents) item(span = { GridItemSpan(maxLineSpan) }) { recentsRow() }
                    if (list.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { emptyBox() }
                    if (folderRows.isNotEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) { SectionTitle(stringResource(R.string.folders_title)) }
                        gridItems(folderRows, key = { it.file.absolutePath }, span = { GridItemSpan(maxLineSpan) }) { folder ->
                            FolderRow(
                                activity = activity,
                                folder = folder,
                                selected = folder.file.absolutePath in selected,
                                onClick = { handleClick(activity, folder, selected) { selected = it } },
                                onLongClick = { selected = selected + folder.file.absolutePath },
                            )
                        }
                        item(span = { GridItemSpan(maxLineSpan) }) { SectionTitle(stringResource(R.string.documents_title)) }
                    }
                    gridItems(docRows, key = { it.file.absolutePath }) { doc ->
                        val isSelected = doc.file.absolutePath in selected
                        ItemTile(
                            activity = activity,
                            item = doc,
                            selected = isSelected,
                            onClick = {
                                handleClick(activity, doc, selected) { selected = it }
                            },
                            onLongClick = { selected = selected + doc.file.absolutePath },
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = listPadding,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (showExpiring) item { expiringRow() }
                    if (showSmart) item { smartRow() }
                    if (showRecents) item { recentsRow() }
                    if (list.isEmpty()) item { emptyBox() }
                    if (folderRows.isNotEmpty()) {
                        item { SectionTitle(stringResource(R.string.folders_title)) }
                        items(folderRows, key = { it.file.absolutePath }) { folder ->
                            FolderRow(
                                activity = activity,
                                folder = folder,
                                selected = folder.file.absolutePath in selected,
                                onClick = { handleClick(activity, folder, selected) { selected = it } },
                                onLongClick = { selected = selected + folder.file.absolutePath },
                            )
                        }
                        item { SectionTitle(stringResource(R.string.documents_title)) }
                    }
                    items(docRows, key = { it.file.absolutePath }) { doc ->
                        val isSelected = doc.file.absolutePath in selected
                        val subtitle = if (searching) {
                            store.rel(doc.file).substringBeforeLast('/', "")
                        } else {
                            null
                        }
                        ItemCard(
                            activity = activity,
                            item = doc,
                            subtitle = subtitle,
                            selected = isSelected,
                            onClick = {
                                handleClick(activity, doc, selected) { selected = it }
                            },
                            onLongClick = {
                                if (!searching) selected = selected + doc.file.absolutePath
                            },
                        )
                    }
                }
            }
        }
    }

    activity.postScanPending?.let { PostScanDialog(activity, it) }
    activity.backupDialog?.let { BackupPasswordDialog(activity, it) }

    iconFor?.let { target ->
        val current = activity.store.folderIcon(target.file)
        AlertDialog(
            onDismissRequest = { iconFor = null },
            title = { Text(stringResource(R.string.folder_icon_title)) },
            text = {
                Column {
                    for (row in 0..1) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            for (col in 0..2) {
                                val idx = row * 3 + col
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (idx == current) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                                        .clickable {
                                            activity.setFolderIcon(target.file, idx)
                                            iconFor = null
                                        }
                                        .padding(8.dp)
                                        .width(96.dp),
                                ) {
                                    FolderGlyph(modifier = Modifier.size(width = 48.dp, height = 38.dp), variant = idx)
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        stringArrayResource(R.array.folder_icon_names)[idx],
                                        style = MaterialTheme.typography.labelSmall,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { iconFor = null }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }

    if (showNewFolder) {
        NameDialog(
            title = stringResource(R.string.new_folder),
            initial = "",
            confirmLabel = stringResource(R.string.create),
            onDismiss = { showNewFolder = false },
            onConfirm = { name ->
                if (activity.createFolder(name)) showNewFolder = false
            },
        )
    }

    renaming?.let { item ->
        NameDialog(
            title = stringResource(R.string.rename),
            initial = item.name,
            confirmLabel = stringResource(R.string.save),
            onDismiss = { renaming = null },
            onConfirm = { name ->
                if (activity.renameItem(item, name)) {
                    renaming = null
                    selected = emptySet()
                }
            },
        )
    }

    if (deleting.isNotEmpty()) {
        ConfirmDialog(
            title = stringResource(R.string.delete_items_confirm, deleting.size),
            text = stringResource(R.string.t_delete_selected),
            confirmLabel = stringResource(R.string.delete),
            onDismiss = { deleting = emptyList() },
            onConfirm = {
                activity.deleteItems(deleting)
                deleting = emptyList()
                selected = emptySet()
            },
        )
    }

    if (moving.isNotEmpty()) {
        MoveDialog(
            store = store,
            moving = moving,
            onDismiss = { moving = emptyList() },
            onPick = { target ->
                activity.moveItems(moving, target)
                moving = emptyList()
                selected = emptySet()
            },
        )
    }

    smartRemove?.let { name ->
        ConfirmDialog(
            title = stringResource(R.string.smart_remove_confirm, name),
            text = "",
            confirmLabel = stringResource(R.string.delete),
            onDismiss = { smartRemove = null },
            onConfirm = {
                activity.removeSmartFolder(name)
                smartRemove = null
            },
        )
    }

    tagging?.let { doc ->
        TagsDialog(
            initial = store.getMeta(doc).tags,
            onDismiss = { tagging = null },
            onSave = { tags ->
                activity.setTags(doc, tags)
                tagging = null
                selected = emptySet()
            },
        )
    }
}

/** Click: în modul selecție bifează elementul, altfel deschide folderul sau documentul. */
private fun handleClick(
    activity: MainActivity,
    item: StoreItem,
    selected: Set<String>,
    updateSelection: (Set<String>) -> Unit,
) {
    val key = item.file.absolutePath
    when {
        selected.isNotEmpty() -> updateSelection(if (key in selected) selected - key else selected + key)
        item is StoreItem.Folder -> activity.openFolder(item.file)
        item is StoreItem.Document -> activity.preview = item
    }
}

@Composable
private fun BreadcrumbRow(crumbs: List<Pair<String, File>>, onOpen: (File) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        crumbs.forEachIndexed { index, (label, file) ->
            val last = index == crumbs.lastIndex
            TextButton(onClick = { onOpen(file) }, enabled = !last) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (last) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!last) {
                Text("/", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun OcrStatus() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    ) {
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        Text(
            stringResource(R.string.recognizing_text),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Căutările salvate: atingi ca să deschizi, apăsare lungă ca să le ștergi (cu confirmare). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SmartFolderRow(names: List<String>, onOpen: (String) -> Unit, onRemove: (String) -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            stringResource(R.string.smart_folders_title),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 8.dp),
        ) {
            items(names, key = { it }) { name ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.combinedClickable(
                        onClick = { onOpen(name) },
                        onLongClick = { onRemove(name) },
                    ),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(name, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

/** Pornește serverul doar cât e deschisă fereastra; la închidere se oprește. */
private fun qrBitmap(text: String, size: Int = 640): android.graphics.Bitmap {
    val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size)
    val pixels = IntArray(size * size) { idx ->
        if (matrix.get(idx % size, idx / size)) android.graphics.Color.BLACK else android.graphics.Color.WHITE
    }
    return android.graphics.Bitmap.createBitmap(pixels, size, size, android.graphics.Bitmap.Config.ARGB_8888)
}

@Composable
private fun LanShareDialog(root: File, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val notFound = stringResource(R.string.lan_not_found)
    val noDocs = stringResource(R.string.lan_no_docs)
    val share = remember { LanShare(root, notFound, noDocs).also { it.start() } }
    DisposableEffect(share) {
        onDispose { share.stop() }
    }
    val ip = remember { LanShare.localAddress(context) }
    val url = ip?.let { "${if (share.secure) "https" else "http"}://$it:${share.port}/${share.token}/" }
    var copied by remember { mutableStateOf(false) }
    val qr = remember(url) { url?.let { qrBitmap(it).asImageBitmap() } }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        title = { Text(stringResource(R.string.lan_title)) },
        text = {
            Column {
                if (url == null) {
                    Text(stringResource(R.string.lan_no_wifi))
                } else {
                    Text(
                        stringResource(R.string.lan_open_hint),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        url.substringAfter("://"),
                        style = MaterialTheme.typography.headlineSmall,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        stringResource(R.string.lan_type_hint, if (share.secure) "https" else "http"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    qr?.let {
                        Spacer(Modifier.height(12.dp))
                        Image(
                            bitmap = it,
                            contentDescription = stringResource(R.string.qr_code),
                            modifier = Modifier.size(200.dp).align(Alignment.CenterHorizontally),
                        )
                    }
                    TextButton(onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("SSCANER", url))
                        copied = true
                    }) {
                        Text(if (copied) stringResource(R.string.address_copied) else stringResource(R.string.copy_address))
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.lan_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.stop_close)) }
        },
    )
}

@Composable
private fun RecentsRow(recents: List<StoreItem.Document>, onOpen: (StoreItem.Document) -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            stringResource(R.string.recent_title),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(vertical = 8.dp),
        ) {
            items(recents, key = { it.file.absolutePath }) { doc ->
                Column(
                    modifier = Modifier
                        .width(88.dp)
                        .clickable { onOpen(doc) },
                ) {
                    DocThumb(
                        file = doc.file,
                        modifier = Modifier
                            .width(88.dp)
                            .height(112.dp)
                            .shadow(3.dp)
                            .background(MaterialTheme.colorScheme.surface),
                    )
                    Text(
                        doc.name,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** „Expiră curând”: termenele din următoarele 30 de zile, cele mai apropiate primele. */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
private fun ExpiringRow(items: List<Pair<StoreItem.Document, LocalDate>>, onOpen: (StoreItem.Document) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            stringResource(R.string.expiring_title),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(vertical = 8.dp),
        ) {
            items(items, key = { it.first.file.absolutePath }) { (doc, date) ->
                val left = ExpiryReminders.daysLeft(date)
                val urgent = left <= 7
                OutlinedCard(
                    modifier = Modifier
                        .width(168.dp)
                        .clickable { onOpen(doc) },
                    colors = if (urgent) {
                        CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                    } else {
                        CardDefaults.outlinedCardColors()
                    },
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            doc.name,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            color = if (urgent) MaterialTheme.colorScheme.onErrorContainer else Color.Unspecified,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            expiryStatus(left),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (urgent) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            date.format(DateTimeFormatter.ofPattern("dd.MM.yyyy")),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (urgent) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/** „expiră azi”, „a expirat” sau „în N zile”. */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
private fun expiryStatus(daysLeft: Long): String = when {
    daysLeft < 0 -> stringResource(R.string.expiry_overdue)
    daysLeft == 0L -> stringResource(R.string.expiry_today)
    else -> pluralStringResource(R.plurals.expiry_in_days, daysLeft.toInt(), daysLeft.toInt())
}

@Composable
private fun SectionTitle(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FolderRow(
    activity: MainActivity,
    folder: StoreItem.Folder,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    // Listarea folderului citește și metadatele: în fundal, nu pe firul principal la fiecare reîmprospătare.
    val count by produceState<Int?>(null, folder.file.absolutePath, activity.version) {
        value = withContext(Dispatchers.IO) { runCatching { activity.store.list(folder.file, activity.sortMode).size }.getOrNull() }
    }
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .semantics { this.selected = selected }
                .combinedClickable(onClick = onClick, onLongClick = onLongClick)
                .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                .padding(horizontal = 4.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FolderGlyph(
                modifier = Modifier.size(width = 36.dp, height = 28.dp),
                variant = activity.store.folderIcon(folder.file),
            )
            Spacer(Modifier.width(14.dp))
            Text(
                folder.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                count?.toString().orEmpty(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(10.dp))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            )
            Spacer(Modifier.width(8.dp))
            Icon(
                Icons.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ItemCard(
    activity: MainActivity,
    item: StoreItem,
    subtitle: String?,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val cardColors = if (selected) {
        CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
    } else {
        CardDefaults.cardColors()
    }

    val cardShape = RoundedCornerShape(12.dp)
    // Metadatele se citesc o singură dată pe card.
    val meta = (item as? StoreItem.Document)?.let { activity.store.getMeta(it) }
    OutlinedCard(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(2.dp, cardShape)
            .semantics { this.selected = selected }
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = cardShape,
        colors = cardColors,
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (item is StoreItem.Document) {
                    StackedThumb(activity = activity, doc = item, modifier = Modifier.size(width = 56.dp, height = 72.dp))
                } else {
                    ItemPreview(item = item, modifier = Modifier.size(width = 56.dp, height = 72.dp), activity = activity)
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    if (item is StoreItem.Folder) {
                        Text(
                            stringResource(R.string.t_folder_label),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        item.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (item is StoreItem.Document && meta != null) {
                        DocInfo(activity = activity, doc = item, meta = meta)
                    }
                    if (subtitle != null) {
                        Text(
                            subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (meta?.favorite == true) {
                    FavoriteMark(style = MaterialTheme.typography.titleMedium)
                }
            }
            if (item is StoreItem.Document && !selected) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    IconButton(onClick = { activity.startAddPages(item) }) {
                        Icon(CameraIcon, contentDescription = stringResource(R.string.add_pages))
                    }
                    IconButton(onClick = { activity.openDoc(item) }) {
                        Icon(EyeIcon, contentDescription = stringResource(R.string.open))
                    }
                    IconButton(onClick = { activity.shareDoc(item) }) {
                        Icon(Icons.Filled.Share, contentDescription = stringResource(R.string.share))
                    }
                    IconButton(onClick = { activity.askSecureShare(item) }) {
                        Icon(Icons.Filled.Lock, contentDescription = stringResource(R.string.share_password))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ItemTile(
    activity: MainActivity,
    item: StoreItem,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val cardColors = if (selected) {
        CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
    } else {
        CardDefaults.cardColors()
    }

    OutlinedCard(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { this.selected = selected }
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        colors = cardColors,
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            val previewRatio = if (item is StoreItem.Folder) 2.6f else 0.72f
            ItemPreview(item = item, modifier = Modifier.fillMaxWidth().aspectRatio(previewRatio), activity = activity)
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    item.name,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (item is StoreItem.Document && activity.store.getMeta(item).favorite) {
                    FavoriteMark(style = MaterialTheme.typography.titleSmall)
                }
            }
        }
    }
}

/** Steluța de favorit, citită de TalkBack ca „Favorit”, nu ca „stea neagră”. */
@Composable
private fun FavoriteMark(style: androidx.compose.ui.text.TextStyle) {
    val label = stringResource(R.string.favorite)
    Text("★", style = style, modifier = Modifier.semantics { contentDescription = label })
}

@Composable
private fun ItemPreview(item: StoreItem, modifier: Modifier, activity: MainActivity) {
    when (item) {
        is StoreItem.Folder -> FolderGlyph(modifier, variant = activity.store.folderIcon(item.file))
        is StoreItem.Document -> DocThumb(file = item.file, modifier = modifier)
    }
}

/** Miniatura documentului, cu o a doua foaie în spate dacă are mai multe pagini. */
@Composable
private fun StackedThumb(activity: MainActivity, doc: StoreItem.Document, modifier: Modifier) {
    val pages by produceState<Int?>(null, doc.file.absolutePath, activity.version) {
        value = withContext(Dispatchers.IO) { runCatching { PdfOps.pageCount(doc.file) }.getOrNull() }
    }
    val multi = (pages ?: 1) > 1
    Box(modifier = modifier) {
        if (multi) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .offset(x = (-4).dp, y = 4.dp)
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant),
            )
        }
        DocThumb(file = doc.file, modifier = Modifier.matchParentSize())
    }
}

@Composable
private fun DocThumb(file: File, modifier: Modifier) {
    val bitmap by produceState<Bitmap?>(null, file.absolutePath, file.lastModified()) {
        value = withContext(Dispatchers.IO) { ThumbCache.get(file) }
    }
    Box(modifier = modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        bitmap?.let { bmp ->
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit,
            )
        }
    }
}

// pluralStringResource a fost experimentală în versiunile mai vechi de Compose; opt-in-ul nu strică în cele noi.
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
private fun DocInfo(activity: MainActivity, doc: StoreItem.Document, meta: DocMeta) {
    val version = activity.version
    val pages by produceState<Int?>(null, doc.file.absolutePath, version) {
        value = withContext(Dispatchers.IO) {
            runCatching { PdfOps.pageCount(doc.file) }.getOrNull()
        }
    }
    // Data în formatul limbii telefonului, nu fix în română.
    val date = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
        .format(Date(doc.modifiedAt))
    val pageText = pages?.let { pluralStringResource(R.plurals.pages_count, it, it) }.orEmpty()
    Text(
        "$pageText$date",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    meta.expires?.let { raw ->
        runCatching { LocalDate.parse(raw) }.getOrNull()?.let { date ->
            val soon = !date.isAfter(LocalDate.now().plusDays(7))
            Text(
                stringResource(R.string.expires_on, date.format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))),
                style = MaterialTheme.typography.bodySmall,
                color = if (soon) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    val tags = meta.tags
    if (tags.isNotEmpty()) {
        Text(
            tags.joinToString("  ") { "#$it" },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun EmptyState(searching: Boolean, hasQuery: Boolean) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        when {
            searching && hasQuery -> Text(stringResource(R.string.no_results), style = MaterialTheme.typography.titleMedium)
            searching -> Text(stringResource(R.string.search_empty), style = MaterialTheme.typography.titleMedium)
            else -> {
                Text(stringResource(R.string.empty_folder), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.t_empty_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Alegi data de expirare. Termenul e păstrat în UTC ca să nu se mute cu un zi din cauza fusului orar. */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
private fun ExpiryDialog(current: String?, onDismiss: () -> Unit, onPick: (String?) -> Unit) {
    val initial = current?.let { raw ->
        runCatching { LocalDate.parse(raw).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }.getOrNull()
    }
    val state = rememberDatePickerState(initialSelectedDateMillis = initial)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                val picked = state.selectedDateMillis?.let { ms ->
                    Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate().toString()
                }
                onPick(picked)
            }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            Row {
                // „Șterge termenul” apare doar dacă documentul are un termen; „Anulează” doar închide.
                if (current != null) {
                    TextButton(onClick = { onPick(null) }) { Text(stringResource(R.string.expiry_remove)) }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            }
        },
    ) {
        // Scurtături de la data de azi; data rămâne de ajustat în calendar.
        val today = LocalDate.now()
        val presets = listOf(
            pluralStringResource(R.plurals.months_n, 1, 1) to today.plusMonths(1),
            pluralStringResource(R.plurals.months_n, 6, 6) to today.plusMonths(6),
            pluralStringResource(R.plurals.years_n, 1, 1) to today.plusYears(1),
            pluralStringResource(R.plurals.years_n, 2, 2) to today.plusYears(2),
            pluralStringResource(R.plurals.years_n, 5, 5) to today.plusYears(5),
            pluralStringResource(R.plurals.years_n, 10, 10) to today.plusYears(10),
        )
        Text(
            stringResource(R.string.expiry_presets_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp),
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 24.dp),
        ) {
            items(presets) { (label, date) ->
                AssistChip(
                    onClick = {
                        val ms = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
                        state.selectedDateMillis = ms
                        state.displayedMonthMillis = ms
                    },
                    label = { Text("+$label") },
                )
            }
        }
        DatePicker(state = state)
    }
}

@Composable
private fun StampDialog(onDismiss: () -> Unit, onApply: (String?, Boolean) -> Unit) {
    var text by remember { mutableStateOf("") }
    var numbers by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.stamp)) },
        text = {
            Column {
                Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    listOf(stringResource(R.string.preset_copy), stringResource(R.string.preset_original), stringResource(R.string.preset_received), stringResource(R.string.preset_approved)).forEach { preset ->
                        TextButton(onClick = { text = preset }) {
                            Text(preset, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.text_optional)) },
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.number_pages), modifier = Modifier.weight(1f))
                    Switch(checked = numbers, onCheckedChange = { numbers = it })
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = text.isNotBlank() || numbers,
                onClick = { onApply(text.takeIf { it.isNotBlank() }, numbers) },
            ) { Text(stringResource(R.string.apply)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.dismiss)) }
        },
    )
}

@Composable
private fun CompressDialog(onDismiss: () -> Unit, onPick: (CompressLevel) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.compress_title)) },
        text = {
            Column {
                Text(
                    stringResource(R.string.compress_desc),
                    style = MaterialTheme.typography.bodyMedium,
                )
                CompressLevel.entries.forEach { level ->
                    TextButton(onClick = { onPick(level) }) {
                        Text(
                            when (level) {
                                CompressLevel.HIGH -> stringResource(R.string.quality_high)
                                CompressLevel.MEDIUM -> stringResource(R.string.quality_medium)
                                CompressLevel.LOW -> stringResource(R.string.quality_low)
                            },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.dismiss)) }
        },
    )
}

/** Desenezi dreptunghiuri peste zonele de ascuns, pe pagina aleasă. */
@Composable
private fun RedactDialog(
    doc: StoreItem.Document,
    count: Int,
    onDismiss: () -> Unit,
    onApply: (Int, List<FloatArray>) -> Unit,
) {
    var page by remember { mutableStateOf(0) }
    var rects by remember(page) { mutableStateOf(listOf<FloatArray>()) }
    var dragStart by remember(page) { mutableStateOf<Offset?>(null) }
    var dragNow by remember(page) { mutableStateOf<Offset?>(null) }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    val bitmap by produceState<Bitmap?>(null, doc.file.absolutePath, page) {
        value = withContext(Dispatchers.IO) {
            runCatching { PdfOps.renderPage(doc.file, page, 700) }.getOrNull()
        }
    }
    val ratio = bitmap?.let { it.width.toFloat() / it.height } ?: 0.72f

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.redact)) },
        text = {
            Column {
                Text(
                    stringResource(R.string.redact_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    for (i in 0 until count) {
                        TextButton(onClick = { page = i }, enabled = i != page) {
                            Text(stringResource(R.string.page_n, i + 1), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(ratio)
                        .onSizeChanged { boxSize = it }
                        .pointerInput(page) {
                            detectDragGestures(
                                onDragStart = { offset ->
                                    dragStart = offset
                                    dragNow = offset
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    dragNow = change.position
                                },
                                onDragEnd = {
                                    val s = dragStart
                                    val e = dragNow
                                    if (s != null && e != null && boxSize.width > 0) {
                                        val w = boxSize.width.toFloat()
                                        val h = boxSize.height.toFloat()
                                        val l = (min(s.x, e.x) / w).coerceIn(0f, 1f)
                                        val t = (min(s.y, e.y) / h).coerceIn(0f, 1f)
                                        val r = (max(s.x, e.x) / w).coerceIn(0f, 1f)
                                        val b = (max(s.y, e.y) / h).coerceIn(0f, 1f)
                                        if (r - l > 0.01f && b - t > 0.01f) {
                                            rects = rects + floatArrayOf(l, t, r, b)
                                        }
                                    }
                                    dragStart = null
                                    dragNow = null
                                },
                                onDragCancel = {
                                    dragStart = null
                                    dragNow = null
                                },
                            )
                        },
                ) {
                    bitmap?.let { bmp ->
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = stringResource(R.string.page_n, page + 1),
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        rects.forEach { r ->
                            drawRect(
                                color = Color.Black,
                                topLeft = Offset(r[0] * size.width, r[1] * size.height),
                                size = Size((r[2] - r[0]) * size.width, (r[3] - r[1]) * size.height),
                            )
                        }
                        val s = dragStart
                        val e = dragNow
                        if (s != null && e != null) {
                            drawRect(
                                color = Color.Black.copy(alpha = 0.35f),
                                topLeft = Offset(min(s.x, e.x), min(s.y, e.y)),
                                size = Size(abs(e.x - s.x), abs(e.y - s.y)),
                            )
                        }
                    }
                }
                TextButton(onClick = { rects = emptyList() }, enabled = rects.isNotEmpty()) {
                    Text(stringResource(R.string.redact_clear))
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = rects.isNotEmpty(),
                onClick = { onApply(page, rects) },
            ) { Text(stringResource(R.string.apply_on_page, page + 1)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.dismiss)) }
        },
    )
}

private class PlacementRequest(
    val stampText: String?,
    val numbers: Boolean,
    val signature: ByteArray?,
    val signaturePage: Int,
)

private enum class PlaceKind { STAMP, NUMBER, SIGNATURE }

/** Previzualizare pe pagina reală: ștampila, numărul și semnătura se trag și se măresc cu degetele. */
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun PlacementDialog(
    doc: StoreItem.Document,
    count: Int,
    request: PlacementRequest,
    onDismiss: () -> Unit,
    onApply: (Map<PlaceKind, PlaceRect>, Int) -> Unit,
) {
    var page by remember { mutableStateOf(request.signaturePage.coerceIn(0, (count - 1).coerceAtLeast(0))) }
    var overrides by remember { mutableStateOf(mapOf<PlaceKind, PlaceRect>()) }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    val bitmap by produceState<Bitmap?>(null, doc.file.absolutePath, page) {
        value = withContext(Dispatchers.IO) {
            runCatching { PdfOps.renderPage(doc.file, page, 900) }.getOrNull()
        }
    }
    val pageAspect = bitmap?.let { it.width.toFloat() / it.height } ?: 0.707f

    // Aceleași imagini ca în PDF, deci ce vezi aici este ce se scrie.
    val images = remember(request, count) {
        buildMap<PlaceKind, ImageBitmap> {
            request.stampText?.let { text ->
                val b = PdfOps.stampPng(text)
                put(PlaceKind.STAMP, BitmapFactory.decodeByteArray(b, 0, b.size).asImageBitmap())
            }
            if (request.numbers) {
                val b = PdfOps.numberPng("1 / $count")
                put(PlaceKind.NUMBER, BitmapFactory.decodeByteArray(b, 0, b.size).asImageBitmap())
            }
            request.signature?.let { b ->
                put(PlaceKind.SIGNATURE, BitmapFactory.decodeByteArray(b, 0, b.size).asImageBitmap())
            }
        }
    }

    fun heightOf(w: Float, kind: PlaceKind): Float {
        val img = images[kind] ?: return 0f
        return w * (img.height.toFloat() / img.width) * pageAspect
    }
    val defaults = buildMap<PlaceKind, PlaceRect> {
        if (images.containsKey(PlaceKind.STAMP)) put(PlaceKind.STAMP, PlaceRect(0.72f, 0.06f, 0.24f))
        if (images.containsKey(PlaceKind.NUMBER)) {
            put(PlaceKind.NUMBER, PlaceRect(0.4625f, 0.97f - heightOf(0.075f, PlaceKind.NUMBER), 0.075f))
        }
        if (images.containsKey(PlaceKind.SIGNATURE)) {
            put(PlaceKind.SIGNATURE, PlaceRect(0.66f, 0.92f - heightOf(0.20f, PlaceKind.SIGNATURE), 0.20f))
        }
    }
    val places = defaults + overrides

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.place_title)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    stringResource(R.string.place_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (count > 1) {
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        for (i in 0 until count) {
                            TextButton(onClick = { page = i }, enabled = i != page) {
                                Text(stringResource(R.string.page_n, i + 1), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(pageAspect)
                        .background(Color.White)
                        .onSizeChanged { boxSize = it },
                ) {
                    bitmap?.let { bmp ->
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = stringResource(R.string.page_n, page + 1),
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    if (boxSize.width > 0) {
                        places.forEach { (kind, rect) ->
                            val img = images[kind] ?: return@forEach
                            PlacedElement(
                                image = img,
                                rect = rect,
                                box = boxSize,
                                onChange = { overrides = overrides + (kind to it) },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onApply(places, page) }) { Text(stringResource(R.string.apply)) }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { overrides = emptyMap() }) { Text(stringResource(R.string.reset)) }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.dismiss)) }
            }
        },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlacedElement(
    image: ImageBitmap,
    rect: PlaceRect,
    box: IntSize,
    onChange: (PlaceRect) -> Unit,
) {
    val density = LocalDensity.current
    val ratio = image.height.toFloat() / image.width
    val widthPx = rect.w * box.width
    val heightPx = widthPx * ratio
    Image(
        bitmap = image,
        contentDescription = null,
        modifier = Modifier
            .offset { IntOffset((rect.x * box.width).roundToInt(), (rect.y * box.height).roundToInt()) }
            .size(with(density) { DpSize(widthPx.toDp(), heightPx.toDp()) })
            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
            .pointerInput(rect, box) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val w = (rect.w * zoom).coerceIn(0.04f, 0.9f)
                    val h = w * ratio * box.width / box.height
                    val x = (rect.x + pan.x / box.width).coerceIn(0f, (1f - w).coerceAtLeast(0f))
                    val y = (rect.y + pan.y / box.height).coerceIn(0f, (1f - h).coerceAtLeast(0f))
                    onChange(PlaceRect(x, y, w))
                }
            },
    )
}

@Composable
private fun SecureShareDialog(onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var password by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.share_password_title)) },
        text = {
            Column {
                Text(
                    stringResource(R.string.password_note),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.password_min)) },
                    visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        TextButton(onClick = { visible = !visible }) { Text(if (visible) stringResource(R.string.t_hide) else stringResource(R.string.t_show)) }
                    },
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(password) }, enabled = password.length >= 4) { Text(stringResource(R.string.share)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.dismiss)) }
        },
    )
}

@Composable
private fun NameDialog(
    title: String,
    initial: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                label = { Text(stringResource(R.string.name_label)) },
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name) }) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.dismiss)) }
        },
    )
}

@Composable
private fun ConfirmDialog(
    title: String,
    text: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = if (text.isNotEmpty()) {
            { Text(text) }
        } else {
            null
        },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.dismiss)) }
        },
    )
}

@Composable
private fun TagsDialog(
    initial: List<String>,
    onDismiss: () -> Unit,
    onSave: (List<String>) -> Unit,
) {
    var text by remember { mutableStateOf(initial.joinToString(", ")) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.tags)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                label = { Text(stringResource(R.string.tags_hint)) },
            )
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(text.split(",").map { it.trim() }.filter { it.isNotEmpty() }.distinct())
            }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.dismiss)) }
        },
    )
}

@Composable
private fun MoveDialog(
    store: DocumentStore,
    moving: List<StoreItem>,
    onDismiss: () -> Unit,
    onPick: (File) -> Unit,
) {
    // Folderele în care nu putem muta: cele selectate și descendenții lor
    val blocked = moving
        .filterIsInstance<StoreItem.Folder>()
        .map { it.file.canonicalPath }
    val targets = listOf(store.root) + store.allFolders()
    val valid = targets.filter { target ->
        val path = target.canonicalPath
        // Nici folderul în care se află deja toate elementele: mutarea acolo n-ar schimba nimic.
        blocked.none { path == it || path.startsWith(it + File.separator) } &&
            !moving.all { it.file.parentFile?.canonicalPath == path }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.move_to)) },
        text = {
            LazyColumn(modifier = Modifier.fillMaxWidth()) {
                items(valid, key = { it.absolutePath }) { target ->
                    val label = if (target == store.root) stringResource(R.string.root_crumb) else store.rel(target)
                    TextButton(onClick = { onPick(target) }) { Text(label) }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.dismiss)) }
        },
    )
}

// ---------------------------------------------------------------------------
// Editorul de pagini: previzualizare, ordine, rotire, semnătură, filtre, etichete
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PageEditorScreen(activity: MainActivity, doc: StoreItem.Document) {
    val version = activity.version
    val count by produceState(0, doc.file.absolutePath, version) {
        value = withContext(Dispatchers.IO) {
            runCatching { PdfOps.pageCount(doc.file) }.getOrDefault(0)
        }
    }
    val favorite = activity.store.getMeta(doc).favorite
    val tags = activity.store.getMeta(doc).tags

    var menuOpen by remember { mutableStateOf(false) }
    var tagging by remember { mutableStateOf(false) }
    var signingIndex by remember { mutableStateOf<Int?>(null) }
    var stampOpen by remember { mutableStateOf(false) }
    var compressOpen by remember { mutableStateOf(false) }
    var redactOpen by remember { mutableStateOf(false) }
    var placeRequest by remember { mutableStateOf<PlacementRequest?>(null) }
    var pendingFilter by remember { mutableStateOf<PdfFilter?>(null) }

    BackHandler { activity.preview = null }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(doc.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = { activity.preview = null }) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
                    IconButton(onClick = { activity.toggleFavorite(doc) }) {
                        Icon(
                            if (favorite) Icons.Filled.Star else StarOutlineIcon,
                            contentDescription = stringResource(if (favorite) R.string.unfavorite else R.string.favorite),
                        )
                    }
                    IconButton(onClick = { activity.openDoc(doc) }) {
                        Icon(EyeIcon, contentDescription = stringResource(R.string.open))
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.more))
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.share)) },
                                onClick = {
                                    menuOpen = false
                                    activity.shareDoc(doc)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.share_password)) },
                                onClick = {
                                    menuOpen = false
                                    activity.askSecureShare(doc)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.expiry_date)) },
                                onClick = {
                                    menuOpen = false
                                    activity.askExpiry(doc)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.stamp_numbering)) },
                                onClick = {
                                    menuOpen = false
                                    stampOpen = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.redact_page)) },
                                onClick = {
                                    menuOpen = false
                                    redactOpen = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.compress_copy)) },
                                onClick = {
                                    menuOpen = false
                                    compressOpen = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.filter_gray)) },
                                onClick = {
                                    menuOpen = false
                                    pendingFilter = PdfFilter.GRAY
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.filter_bw)) },
                                onClick = {
                                    menuOpen = false
                                    pendingFilter = PdfFilter.BLACK_WHITE
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.filter_contrast)) },
                                onClick = {
                                    menuOpen = false
                                    pendingFilter = PdfFilter.CONTRAST
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.tags)) },
                                onClick = {
                                    menuOpen = false
                                    tagging = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.export_word)) },
                                onClick = {
                                    menuOpen = false
                                    activity.exportWord(doc)
                                },
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (tags.isNotEmpty()) {
                item {
                    Text(
                        tags.joinToString("  ") { "#$it" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(count) { index ->
                PageRow(
                    activity = activity,
                    doc = doc,
                    index = index,
                    count = count,
                    onSign = { signingIndex = index },
                )
            }
        }
    }

    if (tagging) {
        TagsDialog(
            initial = tags,
            onDismiss = { tagging = false },
            onSave = {
                activity.setTags(doc, it)
                tagging = false
            },
        )
    }

    if (stampOpen) {
        StampDialog(
            onDismiss = { stampOpen = false },
            onApply = { text, numbers ->
                stampOpen = false
                placeRequest = PlacementRequest(stampText = text, numbers = numbers, signature = null, signaturePage = 0)
            },
        )
    }
    // Filtrul transformă paginile în imagini și nu se poate anula: cere confirmare.
    pendingFilter?.let { filter ->
        ConfirmDialog(
            title = stringResource(R.string.filter_confirm_title),
            text = stringResource(R.string.filter_confirm_text),
            confirmLabel = stringResource(R.string.apply),
            onDismiss = { pendingFilter = null },
            onConfirm = {
                pendingFilter = null
                activity.applyFilter(doc, filter)
            },
        )
    }
    if (compressOpen) {
        CompressDialog(
            onDismiss = { compressOpen = false },
            onPick = { level ->
                compressOpen = false
                activity.compressDoc(doc, level)
            },
        )
    }
    if (redactOpen) {
        RedactDialog(
            doc = doc,
            count = count,
            onDismiss = { redactOpen = false },
            onApply = { page, rects ->
                redactOpen = false
                activity.runPageEdit(doc) { PdfOps.redactPage(doc.file, page, rects) }
            },
        )
    }

    placeRequest?.let { request ->
        PlacementDialog(
            doc = doc,
            count = count,
            request = request,
            onDismiss = { placeRequest = null },
            onApply = { places, page ->
                placeRequest = null
                val stamp = request.stampText?.let { text -> places[PlaceKind.STAMP]?.let { text to it } }
                val numbers = places[PlaceKind.NUMBER]
                val signature = request.signature?.let { png -> places[PlaceKind.SIGNATURE]?.let { Triple(page, png, it) } }
                activity.runPageEdit(doc) { PdfOps.placeElements(doc.file, stamp, numbers, signature) }
            },
        )
    }

    signingIndex?.let { pageIndex ->
        SignatureDialog(
            onDismiss = { signingIndex = null },
            onSave = { png ->
                signingIndex = null
                placeRequest = PlacementRequest(stampText = null, numbers = false, signature = png, signaturePage = pageIndex)
            },
        )
    }
}

@Composable
private fun PageRow(
    activity: MainActivity,
    doc: StoreItem.Document,
    index: Int,
    count: Int,
    onSign: () -> Unit,
) {
    val version = activity.version
    var confirmDelete by remember { mutableStateOf(false) }
    if (confirmDelete) {
        // Ștergerea unei pagini nu se poate anula.
        ConfirmDialog(
            title = stringResource(R.string.delete_page_confirm, index + 1),
            text = stringResource(R.string.undo_warning),
            confirmLabel = stringResource(R.string.delete),
            onDismiss = { confirmDelete = false },
            onConfirm = {
                confirmDelete = false
                activity.runPageEdit(doc) { PdfOps.deletePage(doc.file, index) }
            },
        )
    }
    val bitmap by produceState<Bitmap?>(null, doc.file.absolutePath, index, version) {
        value = withContext(Dispatchers.IO) {
            runCatching { PdfOps.renderPage(doc.file, index, 480) }.getOrNull()
        }
    }

    val cardShape = RoundedCornerShape(12.dp)
    OutlinedCard(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(2.dp, cardShape),
        shape = cardShape,
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                stringResource(R.string.page_of, index + 1, count),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            bitmap?.let { bmp ->
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = stringResource(R.string.page_n, index + 1),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                // Cât rulează o editare, indexurile paginilor din ecran pot fi deja depășite.
                val idle = activity.editsRunning == 0
                IconButton(
                    onClick = { activity.runPageEdit(doc) { PdfOps.movePage(doc.file, index, index - 1) } },
                    enabled = idle && index > 0,
                ) { Icon(Icons.Filled.KeyboardArrowUp, contentDescription = stringResource(R.string.up)) }
                IconButton(
                    onClick = { activity.runPageEdit(doc) { PdfOps.movePage(doc.file, index, index + 1) } },
                    enabled = idle && index < count - 1,
                ) { Icon(Icons.Filled.KeyboardArrowDown, contentDescription = stringResource(R.string.down)) }
                IconButton(
                    onClick = { activity.runPageEdit(doc) { PdfOps.rotatePage(doc.file, index) } },
                    enabled = idle,
                ) { Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.rotate)) }
                IconButton(onClick = onSign) { Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.sign)) }
                IconButton(onClick = { activity.extractPage(doc, index) }) {
                    Icon(ExtractIcon, contentDescription = stringResource(R.string.extract))
                }
                IconButton(
                    onClick = { confirmDelete = true },
                    enabled = idle && count > 1,
                ) { Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.delete)) }
            }
        }
    }
}

/** Desenezi o semnătură cu degetul. Se salvează ca PNG cu fundal transparent. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SignatureDialog(onDismiss: () -> Unit, onSave: (ByteArray) -> Unit) {
    var strokes by remember { mutableStateOf(listOf<List<Offset>>()) }
    var current by remember { mutableStateOf(listOf<Offset>()) }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.signature)) },
        text = {
            Column {
                // Fundal alb ca hârtia: în tema întunecată, liniile negre n-ar fi vizibile pe fundalul dialogului.
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .background(Color.White)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        .onSizeChanged { boxSize = it }
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { offset -> current = listOf(offset) },
                                onDrag = { change, _ ->
                                    change.consume()
                                    current = current + change.position
                                },
                                onDragEnd = {
                                    strokes = strokes + listOf(current)
                                    current = emptyList()
                                },
                                onDragCancel = { current = emptyList() },
                            )
                        },
                ) {
                    (strokes + listOf(current)).forEach { points ->
                        if (points.size > 1) {
                            val path = Path()
                            path.moveTo(points[0].x, points[0].y)
                            points.drop(1).forEach { path.lineTo(it.x, it.y) }
                            drawPath(
                                path = path,
                                color = Color.Black,
                                style = Stroke(width = 5f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                            )
                        }
                    }
                }
                TextButton(onClick = { strokes = emptyList(); current = emptyList() }) {
                    Text(stringResource(R.string.clear_drawing))
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = strokes.isNotEmpty(),
                onClick = { onSave(renderSignature(strokes, boxSize)) },
            ) { Text(stringResource(R.string.place_on_page)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.dismiss)) }
        },
    )
}

/** Randează traseele într-un PNG cu fundal transparent, la rezoluție dublă. */
private fun renderSignature(strokes: List<List<Offset>>, size: IntSize): ByteArray {
    val scale = 2
    val width = maxOf(size.width, 1) * scale
    val height = maxOf(size.height, 1) * scale
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bitmap)
    val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.BLACK
        style = AndroidPaint.Style.STROKE
        strokeWidth = 10f
        strokeCap = AndroidPaint.Cap.ROUND
        strokeJoin = AndroidPaint.Join.ROUND
    }
    strokes.forEach { points ->
        if (points.size > 1) {
            val path = AndroidPath()
            path.moveTo(points[0].x * scale, points[0].y * scale)
            points.drop(1).forEach { path.lineTo(it.x * scale, it.y * scale) }
            canvas.drawPath(path, paint)
        }
    }
    return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
}

@Composable
private fun PostScanDialog(activity: MainActivity, doc: StoreItem.Document) {
    var askSend by remember { mutableStateOf(false) }
    var withPassword by remember { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    var askExpiry by remember { mutableStateOf(false) }
    if (askExpiry) {
        // Termenul se salvează înainte de OCR și de redenumirea automată, care mută și metadatele.
        ExpiryDialog(
            current = null,
            onDismiss = { askExpiry = false },
            onPick = { date ->
                if (date != null) activity.setExpiry(doc, date)
                activity.finishPostScan(doc)
            },
        )
    } else if (!askSend) {
        AlertDialog(
            onDismissRequest = { activity.finishPostScan(doc) },
            title = { Text(stringResource(R.string.post_scan_title)) },
            text = {
                Column {
                    Text(stringResource(R.string.post_scan_text))
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = { askExpiry = true }) { Text(stringResource(R.string.post_scan_expiry)) }
                }
            },
            confirmButton = {
                TextButton(onClick = { activity.finishPostScan(doc) }) { Text(stringResource(R.string.post_scan_save)) }
            },
            dismissButton = {
                TextButton(onClick = { askSend = true }) { Text(stringResource(R.string.post_scan_send)) }
            },
        )
    } else {
        AlertDialog(
            onDismissRequest = { activity.finishPostScan(doc) },
            title = { Text(stringResource(R.string.post_scan_send)) },
            text = {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.transient_pass), modifier = Modifier.weight(1f))
                        Switch(checked = withPassword, onCheckedChange = { withPassword = it })
                    }
                    if (withPassword) {
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            singleLine = true,
                            label = { Text(stringResource(R.string.transient_password)) },
                            supportingText = { Text(stringResource(R.string.password_min)) },
                            visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            trailingIcon = {
                                TextButton(onClick = { visible = !visible }) {
                                    Text(stringResource(if (visible) R.string.t_hide else R.string.t_show))
                                }
                            },
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(R.string.transient_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !withPassword || password.length >= 4,
                    onClick = { activity.sendTransient(doc, if (withPassword) password else null) },
                ) { Text(stringResource(R.string.transient_send)) }
            },
            dismissButton = {
                TextButton(onClick = { activity.finishPostScan(doc) }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

/**
 * Parola backup-ului. La export se cere de două ori și are minim 8 caractere: o greșeală de tastare
 * ar face backup-ul imposibil de restaurat, iar fișierul poate ajunge oriunde (email, cloud).
 * La restaurare se acceptă orice lungime, pentru backup-urile vechi făcute cu minim 4 caractere.
 */
@Composable
private fun BackupPasswordDialog(activity: MainActivity, state: BackupDialog) {
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    val exporting = state is BackupDialog.Export
    val mismatch = exporting && confirm.isNotEmpty() && confirm != password
    val canConfirm = if (exporting) password.length >= 8 && confirm == password else password.isNotEmpty()
    val transformation = if (visible) VisualTransformation.None else PasswordVisualTransformation()
    AlertDialog(
        onDismissRequest = { activity.closeBackupDialog() },
        title = { Text(stringResource(R.string.backup_password_title)) },
        text = {
            Column {
                Text(
                    stringResource(
                        if (exporting) R.string.backup_password_export_text else R.string.backup_password_restore_text
                    )
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    singleLine = true,
                    visualTransformation = transformation,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    label = { Text(stringResource(R.string.transient_password)) },
                    supportingText = if (exporting) {
                        { Text(stringResource(R.string.password_min8)) }
                    } else {
                        null
                    },
                    trailingIcon = {
                        TextButton(onClick = { visible = !visible }) {
                            Text(stringResource(if (visible) R.string.t_hide else R.string.t_show))
                        }
                    },
                )
                if (exporting) {
                    OutlinedTextField(
                        value = confirm,
                        onValueChange = { confirm = it },
                        singleLine = true,
                        visualTransformation = transformation,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        label = { Text(stringResource(R.string.password_confirm)) },
                        isError = mismatch,
                        supportingText = if (mismatch) {
                            { Text(stringResource(R.string.password_mismatch)) }
                        } else {
                            null
                        },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = canConfirm,
                onClick = { activity.confirmBackupDialog(password) },
            ) { Text(stringResource(R.string.backup_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = { activity.closeBackupDialog() }) { Text(stringResource(R.string.cancel)) }
        },
    )
}
