package ro.sorin.sscaner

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
import java.util.Locale

@Composable
fun AppRoot(activity: MainActivity) {
    val dark = when (activity.themeMode) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    SscanerTheme(dark = dark) {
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
            "Documentele sunt blocate.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = { activity.authenticate() }) {
            Text("Deblochează")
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
                title = { Text("Setări") },
                navigationIcon = {
                    TextButton(onClick = { activity.showSettings = false }) { Text("Înapoi") }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            SettingSwitch(
                title = "Redenumire automată după OCR",
                subtitle = "Scanările noi primesc un nume din text",
                checked = activity.autoRenameEnabled,
                onChange = { activity.setAutoRename(it) },
            )
            SettingSwitch(
                title = "Vizualizare în grilă",
                subtitle = null,
                checked = activity.gridView,
                onChange = { activity.setGrid(it) },
            )
            SettingSwitch(
                title = "Blocare cu amprentă",
                subtitle = "Cere amprenta la deschidere și după ce ieși din aplicație",
                checked = activity.lockEnabled,
                onChange = { activity.setLock(it) },
            )

            Spacer(Modifier.height(16.dp))
            Text("Sortare", style = MaterialTheme.typography.labelLarge)
            Row {
                ChoiceButton("După dată", activity.sortMode == SortMode.DATE) { activity.setSort(SortMode.DATE) }
                ChoiceButton("După nume", activity.sortMode == SortMode.NAME) { activity.setSort(SortMode.NAME) }
            }

            Spacer(Modifier.height(16.dp))
            Text("Temă", style = MaterialTheme.typography.labelLarge)
            Row {
                ChoiceButton("Sistem", activity.themeMode == "system") { activity.setTheme("system") }
                ChoiceButton("Luminoasă", activity.themeMode == "light") { activity.setTheme("light") }
                ChoiceButton("Întunecată", activity.themeMode == "dark") { activity.setTheme("dark") }
            }

            Spacer(Modifier.height(16.dp))
            TextButton(onClick = { activity.showGuide = true }) {
                Text("Ghid de utilizare")
            }

            Spacer(Modifier.weight(1f))
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    "SSCANER $version · Dezvoltat de Minu Sorin",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.Center) {
                    TextButton(onClick = { legal = "privacy" }) {
                        Text("Confidențialitate", style = MaterialTheme.typography.labelSmall)
                    }
                    TextButton(onClick = { legal = "terms" }) {
                        Text("Termeni și condiții", style = MaterialTheme.typography.labelSmall)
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
            title = { Text(if (kind == "privacy") "Confidențialitate" else "Termeni și condiții") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        if (kind == "privacy") PRIVACY_TEXT else TERMS_TEXT,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { legal = null }) { Text("Închide") }
            },
        )
    }
}

/** Ghidul din aplicație: scurt, pe secțiuni. Versiunea completă este în store/manual-utilizare.md. */
private val GUIDE_SECTIONS = listOf(
    "Prima scanare" to "Apasă Scanează din dreapta jos. Așază documentul pe o suprafață plană, cu lumină bună, și apasă declanșatorul. Poți adăuga mai multe pagini. Din galerie poți importa poze sau PDF-uri.",
    "Foldere" to "Apasă + ca să creezi un folder. Ține apăsat pe un document sau folder ca să-l selectezi, apoi folosește meniul cu trei puncte pentru redenumire, mutare, favorit, combinare, etichete, expirare sau ștergere. Favoritele apar primele.",
    "Documente" to "Ochiul deschide PDF-ul în altă aplicație, iar Partajează îl trimite mai departe. Camera adaugă pagini noi, iar lacătul creează o copie criptată cu parolă. Aplicația nu păstrează parola, deci noteaz-o undeva sigur. Atinge documentul ca să deschizi editorul de pagini.",
    "Editorul de pagini" to "Poți reordona, roti, extrage sau șterge pagini și poți semna o pagină. Din meniul cu trei puncte găsești filtrele (gri, alb-negru, contrast), ștampila cu text și numerotarea, redactarea, copia comprimată și exportul Word.",
    "Redactare" to "Desenezi dreptunghiuri peste zonele pe care vrei să le ascunzi. Redactarea este permanentă, așa că verifică pagina înainte să confirmi.",
    "Copie comprimată" to "Creează un document nou lângă original, iar originalul rămâne neschimbat. Textul devine imagine, deci nu mai poate fi selectat din copie.",
    "Căutare" to "Lupa caută după nume, text recunoscut (OCR) și etichete. Apasă steaua ca să salvezi căutarea ca folder inteligent. Folderul apare pe ecranul principal, iar apăsarea lungă îl șterge.",
    "Carte de identitate" to "Din Mai mult alege Carte de identitate (ambele fețe). Scanezi fața, apoi spatele, iar rezultatul este un singur PDF pe o pagină A4.",
    "Partajare în rețea" to "Din Mai mult alege Partajează în rețea și deschide adresa afișată pe alt dispozitiv din același Wi‑Fi. Serverul se oprește când închizi fereastra, iar accesul este doar în rețeaua locală.",
    "Expirare" to "Setează un termen pentru documentele importante. Cu 7 zile înainte primești o notificare.",
    "Setări și backup" to "Din Setări poți activa redenumirea automată, blocarea cu amprentă și tema. Din Mai mult, Exportă backup salvează documentele într-un fișier, iar Restaurează backup le readuce.",
    "Sfaturi" to "Scanează cu lumină difuză, fără reflexii. Fă backup periodic, pentru că dezinstalarea aplicației șterge documentele.",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GuideScreen(activity: MainActivity) {
    BackHandler { activity.showGuide = false }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Ghid de utilizare") },
                navigationIcon = {
                    TextButton(onClick = { activity.showGuide = false }) { Text("Înapoi") }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            items(GUIDE_SECTIONS) { (title, body) ->
                Column {
                    Text(title, style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(4.dp))
                    Text(body, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

private const val PRIVACY_TEXT = """SSCANER nu colectează, nu trimite și nu partajează date personale. Nu cere cont și nu afișează reclame.

Documentele, miniaturile, textul recunoscut (OCR) și setările rămân pe telefonul tău. Recunoașterea textului se face pe dispozitiv.

Exportul, partajarea și backup-ul se fac doar când apeși tu butonul, iar fișierul îl trimiți tu prin meniul Android.

Blocarea cu amprentă folosește sistemul Android. Aplicația nu primește și nu păstrează datele biometrice.

Ștergerea: ștergi documentele din aplicație sau dezinstalezi aplicația, ceea ce șterge toate datele ei.

Contact: minusorin@gmail.com"""

private const val TERMS_TEXT = """Prin folosirea SSCANER accepți aceste condiții.

1. Aplicația este oferită gratuit, „așa cum este”, fără garanții de niciun fel.

2. Ești responsabil pentru documentele tale și pentru copiile de siguranță. Fă backup periodic din meniul cu trei puncte, „Exportă backup”.

3. Dezvoltatorul nu răspunde pentru pierderi de date, documente incorecte sau daune rezultate din folosirea aplicației.

4. Nu folosi aplicația pentru conținut ilegal sau pentru a încălca drepturile altora.

5. Funcțiile pot fi modificate sau actualizate în orice moment.

6. Pentru întrebări: minusorin@gmail.com."""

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
    TextButton(onClick = onClick) {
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
    var renaming by remember { mutableStateOf<StoreItem?>(null) }
    var deleting by remember { mutableStateOf<List<StoreItem>>(emptyList()) }
    var moving by remember { mutableStateOf<List<StoreItem>>(emptyList()) }
    var tagging by remember { mutableStateOf<StoreItem.Document?>(null) }
    var lanOpen by remember { mutableStateOf(false) }

    if (lanOpen) {
        LanShareDialog(root = store.root, onDismiss = { lanOpen = false })
    }

    val folderItems = remember(current, version, sort) { store.list(current, sort) }
    val results = remember(query, version) { store.search(query) }
    val recents = remember(version, isRoot) { if (isRoot) store.recents(6) else emptyList() }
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
                    title = { Text("${selected.size} selectate") },
                    navigationIcon = {
                        IconButton(onClick = { selected = emptySet() }) {
                            Icon(Icons.Filled.Close, contentDescription = "Anulează")
                        }
                    },
                    actions = {
                        Box {
                            IconButton(onClick = { selMenuOpen = true }) {
                                Icon(Icons.Filled.MoreVert, contentDescription = "Acțiuni")
                            }
                            DropdownMenu(expanded = selMenuOpen, onDismissRequest = { selMenuOpen = false }) {
                                if (selectedItems.size == 1) {
                                    DropdownMenuItem(
                                        text = { Text("Redenumește") },
                                        onClick = {
                                            selMenuOpen = false
                                            renaming = selectedItems.first()
                                        },
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("Mută") },
                                    onClick = {
                                        selMenuOpen = false
                                        moving = selectedItems
                                    },
                                )
                                if (selectedDocs.isNotEmpty()) {
                                    val allFavorite = selectedDocs.all { store.getMeta(it).favorite }
                                    DropdownMenuItem(
                                        text = { Text(if (allFavorite) "Nefavorit" else "Favorit") },
                                        onClick = {
                                            selMenuOpen = false
                                            activity.setFavoriteFor(selectedDocs, !allFavorite)
                                        },
                                    )
                                }
                                if (selectedDocs.size >= 2 && selectedDocs.size == selectedItems.size) {
                                    DropdownMenuItem(
                                        text = { Text("Combină") },
                                        onClick = {
                                            selMenuOpen = false
                                            activity.combineDocs(selectedDocs)
                                            selected = emptySet()
                                        },
                                    )
                                }
                                if (selectedDocs.size == 1 && selectedItems.size == 1) {
                                    DropdownMenuItem(
                                        text = { Text("Etichete") },
                                        onClick = {
                                            selMenuOpen = false
                                            tagging = selectedDocs.first()
                                        },
                                    )
                                }
                                if (selectedDocs.size == 1 && selectedItems.size == 1) {
                                    DropdownMenuItem(
                                        text = { Text("Termen de expirare") },
                                        onClick = {
                                            selMenuOpen = false
                                            activity.askExpiry(selectedDocs.first())
                                        },
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("Șterge") },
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
                                Icon(Icons.Filled.ArrowBack, contentDescription = "Înapoi")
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
                                contentDescription = if (searching) "Închide" else "Caută",
                            )
                        }
                        if (searching && query.isNotBlank()) {
                            val saved = query.trim() in activity.smartFolders
                            IconButton(onClick = {
                                if (saved) activity.removeSmartFolder(query.trim()) else activity.saveSmartFolder(query)
                            }) {
                                Icon(
                                    if (saved) Icons.Filled.Star else StarOutlineIcon,
                                    contentDescription = if (saved) "Șterge folderul inteligent" else "Salvează ca folder inteligent",
                                )
                            }
                        }
                        if (!searching) {
                            IconButton(onClick = { showNewFolder = true }) {
                                Icon(Icons.Filled.Add, contentDescription = "Folder nou")
                            }
                            Box {
                                IconButton(onClick = { menuOpen = true }) {
                                    Icon(Icons.Filled.MoreVert, contentDescription = "Mai mult")
                                }
                                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                    val gridOn = activity.gridView
                                    DropdownMenuItem(
                                        text = { Text(if (gridOn) "✓  Grilă" else "Grilă") },
                                        onClick = {
                                            menuOpen = false
                                            activity.setGrid(true)
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(if (!gridOn) "✓  Listă" else "Listă") },
                                        onClick = {
                                            menuOpen = false
                                            activity.setGrid(false)
                                        },
                                    )
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = { Text(if (sort == SortMode.NAME) "✓  După nume" else "După nume") },
                                        onClick = {
                                            menuOpen = false
                                            activity.setSort(SortMode.NAME)
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(if (sort == SortMode.DATE) "✓  După dată" else "După dată") },
                                        onClick = {
                                            menuOpen = false
                                            activity.setSort(SortMode.DATE)
                                        },
                                    )
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = { Text("Carte de identitate (ambele fețe)") },
                                        onClick = {
                                            menuOpen = false
                                            activity.startIdScan()
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Partajează în rețea") },
                                        onClick = {
                                            menuOpen = false
                                            lanOpen = true
                                        },
                                    )
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = { Text("Reindexează textul (OCR)") },
                                        onClick = {
                                            menuOpen = false
                                            activity.reindexAll()
                                        },
                                    )
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = { Text("Setări") },
                                        onClick = {
                                            menuOpen = false
                                            activity.showSettings = true
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Exportă backup") },
                                        onClick = {
                                            menuOpen = false
                                            activity.exportBackup()
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Restaurează backup") },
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
                    text = { Text("Scanează", style = MaterialTheme.typography.labelLarge) },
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
                    label = { Text("Caută după nume, text sau etichetă") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                )
            }
            if (!searching && activity.smartFolders.isNotEmpty()) {
                SmartFolderRow(
                    names = activity.smartFolders.toList(),
                    onOpen = {
                        query = it
                        searching = true
                    },
                    onRemove = { activity.removeSmartFolder(it) },
                )
            }
            if (!searching && recents.isNotEmpty()) {
                RecentsRow(recents = recents, onOpen = { activity.preview = it })
            }

            val list: List<StoreItem> = if (searching) results else folderItems
            val folderRows = if (searching) emptyList<StoreItem.Folder>() else list.filterIsInstance<StoreItem.Folder>()
            val docRows = if (searching) list else list.filterIsInstance<StoreItem.Document>()
            if (list.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    EmptyState(searching = searching, hasQuery = query.isNotBlank())
                }
            } else if (activity.gridView && !searching) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (folderRows.isNotEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) { SectionTitle("FOLDERE") }
                        gridItems(folderRows, key = { it.file.absolutePath }, span = { GridItemSpan(maxLineSpan) }) { folder ->
                            FolderRow(
                                activity = activity,
                                folder = folder,
                                selected = folder.file.absolutePath in selected,
                                onClick = { handleClick(activity, folder, selected) { selected = it } },
                                onLongClick = { selected = selected + folder.file.absolutePath },
                            )
                        }
                        item(span = { GridItemSpan(maxLineSpan) }) { SectionTitle("DOCUMENTE") }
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
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (folderRows.isNotEmpty()) {
                        item { SectionTitle("FOLDERE") }
                        items(folderRows, key = { it.file.absolutePath }) { folder ->
                            FolderRow(
                                activity = activity,
                                folder = folder,
                                selected = folder.file.absolutePath in selected,
                                onClick = { handleClick(activity, folder, selected) { selected = it } },
                                onLongClick = { selected = selected + folder.file.absolutePath },
                            )
                        }
                        item { SectionTitle("DOCUMENTE") }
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

    if (showNewFolder) {
        NameDialog(
            title = "Folder nou",
            initial = "",
            confirmLabel = "Creează",
            onDismiss = { showNewFolder = false },
            onConfirm = { name ->
                if (activity.createFolder(name)) showNewFolder = false
            },
        )
    }

    renaming?.let { item ->
        NameDialog(
            title = "Redenumește",
            initial = item.name,
            confirmLabel = "Salvează",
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
            title = "Ștergi ${deleting.size} element(e)?",
            text = "Documentele și folderele selectate vor fi șterse definitiv.",
            confirmLabel = "Șterge",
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
            "Recunosc textul…",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Căutările salvate: atingi ca să deschizi, apăsare lungă ca să le ștergi. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SmartFolderRow(names: List<String>, onOpen: (String) -> Unit, onRemove: (String) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(
            "FOLDERE INTELIGENTE",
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
@Composable
private fun LanShareDialog(root: File, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val share = remember { LanShare(root).also { it.start() } }
    DisposableEffect(share) {
        onDispose { share.stop() }
    }
    val ip = remember { LanShare.localAddress() }
    val url = ip?.let { "http://$it:${share.port}/${share.token}/" }
    var copied by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Partajare în rețea") },
        text = {
            Column {
                if (url == null) {
                    Text("Nu ești conectat la o rețea Wi‑Fi. Conectează telefonul și încearcă din nou.")
                } else {
                    Text(
                        "Deschide această adresă pe un dispozitiv din aceeași rețea Wi‑Fi:",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(url, style = MaterialTheme.typography.labelLarge)
                    TextButton(onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("SSCANER", url))
                        copied = true
                    }) {
                        Text(if (copied) "Adresa a fost copiată" else "Copiază adresa")
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Accesul este doar în rețeaua locală și e protejat de codul din adresă. Serverul se oprește când închizi fereastra.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Oprește și închide") }
        },
    )
}

@Composable
private fun RecentsRow(recents: List<StoreItem.Document>, onOpen: (StoreItem.Document) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(
            "RECENTE",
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
    val count = remember(folder.file.absolutePath, activity.version) {
        activity.store.list(folder.file, activity.sortMode).size
    }
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(onClick = onClick, onLongClick = onLongClick)
                .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                .padding(horizontal = 4.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FolderGlyph(modifier = Modifier.size(width = 36.dp, height = 28.dp))
            Spacer(Modifier.width(14.dp))
            Text(
                folder.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                count.toString(),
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
    OutlinedCard(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(2.dp, cardShape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = cardShape,
        colors = cardColors,
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (item is StoreItem.Document) {
                    StackedThumb(activity = activity, doc = item, modifier = Modifier.size(width = 56.dp, height = 72.dp))
                } else {
                    ItemPreview(item = item, modifier = Modifier.size(width = 56.dp, height = 72.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    if (item is StoreItem.Folder) {
                        Text(
                            "FOLDER",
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
                    if (item is StoreItem.Document) {
                        DocInfo(activity = activity, doc = item)
                    }
                    if (subtitle != null) {
                        Text(
                            subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (item is StoreItem.Document && activity.store.getMeta(item).favorite) {
                    Text("★", style = MaterialTheme.typography.titleMedium)
                }
            }
            if (item is StoreItem.Document && !selected) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    IconButton(onClick = { activity.startAddPages(item) }) {
                        Icon(CameraIcon, contentDescription = "Adaugă pagini")
                    }
                    IconButton(onClick = { activity.openDoc(item) }) {
                        Icon(EyeIcon, contentDescription = "Deschide")
                    }
                    IconButton(onClick = { activity.shareDoc(item) }) {
                        Icon(Icons.Filled.Share, contentDescription = "Partajează")
                    }
                    IconButton(onClick = { activity.askSecureShare(item) }) {
                        Icon(Icons.Filled.Lock, contentDescription = "Partajează cu parolă")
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
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        colors = cardColors,
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            val previewRatio = if (item is StoreItem.Folder) 2.6f else 0.72f
            ItemPreview(item = item, modifier = Modifier.fillMaxWidth().aspectRatio(previewRatio))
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
                    Text("★", style = MaterialTheme.typography.titleSmall)
                }
            }
        }
    }
}

@Composable
private fun ItemPreview(item: StoreItem, modifier: Modifier) {
    when (item) {
        is StoreItem.Folder -> FolderGlyph(modifier)
        is StoreItem.Document -> DocThumb(file = item.file, modifier = modifier)
    }
}

/** Un folder cu tab, umplut subtil și cu contur fin, în stilul paginii tipărite. */
@Composable
private fun FolderGlyph(modifier: Modifier) {
    val line = MaterialTheme.colorScheme.onSurfaceVariant
    val fill = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)
    Box(
        modifier = modifier.drawBehind {
            val stroke = 1.5.dp.toPx()
            val radius = CornerRadius(8.dp.toPx())
            val tabWidth = size.width * 0.36f
            val tabTop = size.height * 0.14f
            val bodyTop = size.height * 0.24f
            val bodyHeight = size.height * 0.68f
            // Tab-ul, care se unește cu corpul.
            drawRoundRect(
                color = fill,
                topLeft = Offset(0f, tabTop),
                size = Size(tabWidth, bodyTop - tabTop + radius.x),
                cornerRadius = radius,
            )
            drawRoundRect(
                color = line,
                topLeft = Offset(0f, tabTop),
                size = Size(tabWidth, bodyTop - tabTop + radius.x),
                cornerRadius = radius,
                style = Stroke(stroke),
            )
            // Corpul folderului.
            drawRoundRect(
                color = fill,
                topLeft = Offset(0f, bodyTop),
                size = Size(size.width, bodyHeight),
                cornerRadius = radius,
            )
            drawRoundRect(
                color = line,
                topLeft = Offset(0f, bodyTop),
                size = Size(size.width, bodyHeight),
                cornerRadius = radius,
                style = Stroke(stroke),
            )
        },
    )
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

@Composable
private fun DocInfo(activity: MainActivity, doc: StoreItem.Document) {
    val version = activity.version
    val pages by produceState<Int?>(null, doc.file.absolutePath, version) {
        value = withContext(Dispatchers.IO) {
            runCatching { PdfOps.pageCount(doc.file) }.getOrNull()
        }
    }
    val date = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, Locale("ro"))
        .format(Date(doc.modifiedAt))
    val pageText = pages?.let { "$it pagini · " }.orEmpty()
    Text(
        "$pageText$date",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    activity.store.getMeta(doc).expires?.let { raw ->
        runCatching { LocalDate.parse(raw) }.getOrNull()?.let { date ->
            val soon = !date.isAfter(LocalDate.now().plusDays(7))
            Text(
                "Expiră ${date.format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))}",
                style = MaterialTheme.typography.bodySmall,
                color = if (soon) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    val tags = activity.store.getMeta(doc).tags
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
            searching && hasQuery -> Text("Niciun rezultat", style = MaterialTheme.typography.titleMedium)
            searching -> Text("Scrie ceva ca să cauți", style = MaterialTheme.typography.titleMedium)
            else -> {
                Text("Nimic încă aici", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Apasă Scanează ca să adaugi un document, sau creează un folder nou.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Alegi data de expirare. Termenul e păstrat în UTC ca să nu se mute cu un zi din cauza fusului orar. */
@OptIn(ExperimentalMaterial3Api::class)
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
            }) { Text("Salvează") }
        },
        dismissButton = {
            TextButton(onClick = { onPick(null) }) { Text("Șterge termenul") }
        },
    ) {
        DatePicker(state = state)
    }
}

@Composable
private fun StampDialog(onDismiss: () -> Unit, onApply: (String?, Boolean) -> Unit) {
    var text by remember { mutableStateOf("") }
    var numbers by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ștampilă") },
        text = {
            Column {
                Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    listOf("COPIE CONFORMĂ CU ORIGINALUL", "ORIGINAL", "PRIMIT", "APROBAT").forEach { preset ->
                        TextButton(onClick = { text = preset }) {
                            Text(preset, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    label = { Text("Text (opțional)") },
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Numerotează paginile", modifier = Modifier.weight(1f))
                    Switch(checked = numbers, onCheckedChange = { numbers = it })
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = text.isNotBlank() || numbers,
                onClick = { onApply(text.takeIf { it.isNotBlank() }, numbers) },
            ) { Text("Aplică") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Renunță") }
        },
    )
}

@Composable
private fun CompressDialog(onDismiss: () -> Unit, onPick: (CompressLevel) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Comprimă o copie") },
        text = {
            Column {
                Text(
                    "Se creează un document nou, lângă cel original, care rămâne neschimbat. Textul devine imagine, deci nu mai poate fi selectat.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                CompressLevel.entries.forEach { level ->
                    TextButton(onClick = { onPick(level) }) {
                        Text(
                            when (level) {
                                CompressLevel.HIGH -> "Calitate mare"
                                CompressLevel.MEDIUM -> "Mediu"
                                CompressLevel.LOW -> "Cel mai mic fișier"
                            },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Renunță") }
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
        title = { Text("Redactare") },
        text = {
            Column {
                Text(
                    "Trage cu degetul peste zonele de ascuns.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    for (i in 0 until count) {
                        TextButton(onClick = { page = i }, enabled = i != page) {
                            Text("Pagina ${i + 1}", style = MaterialTheme.typography.labelSmall)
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
                            contentDescription = "Pagina ${page + 1}",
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
                    Text("Șterge zonele")
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = rects.isNotEmpty(),
                onClick = { onApply(page, rects) },
            ) { Text("Aplică pe pagina ${page + 1}") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Renunță") }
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
        title = { Text("Așază elementele") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "Trage cu degetul ca să muți. Cu două degete mărești sau micșorezi. Ștampila și numerotarea apar pe toate paginile, semnătura doar pe pagina aleasă.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (count > 1) {
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        for (i in 0 until count) {
                            TextButton(onClick = { page = i }, enabled = i != page) {
                                Text("Pagina ${i + 1}", style = MaterialTheme.typography.labelSmall)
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
                            contentDescription = "Pagina ${page + 1}",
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
            TextButton(onClick = { onApply(places, page) }) { Text("Aplică") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { overrides = emptyMap() }) { Text("Resetează") }
                TextButton(onClick = onDismiss) { Text("Renunță") }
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
        title = { Text("Partajare cu parolă") },
        text = {
            Column {
                Text(
                    "Destinatarul va avea nevoie de parolă ca să deschidă PDF-ul. Parola nu se salvează în aplicație.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    singleLine = true,
                    label = { Text("Parolă (minim 4 caractere)") },
                    visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        TextButton(onClick = { visible = !visible }) { Text(if (visible) "Ascunde" else "Arată") }
                    },
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(password) }, enabled = password.length >= 4) { Text("Partajează") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Renunță") }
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
                label = { Text("Nume") },
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name) }) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Renunță") }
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
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Renunță") }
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
        title = { Text("Etichete") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                label = { Text("Separate prin virgulă") },
            )
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(text.split(",").map { it.trim() }.filter { it.isNotEmpty() }.distinct())
            }) { Text("Salvează") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Renunță") }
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
        blocked.none { path == it || path.startsWith(it + File.separator) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Mută în") },
        text = {
            LazyColumn(modifier = Modifier.fillMaxWidth()) {
                items(valid, key = { it.absolutePath }) { target ->
                    val label = if (target == store.root) "Rădăcină" else store.rel(target)
                    TextButton(onClick = { onPick(target) }) { Text(label) }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Renunță") }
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

    BackHandler { activity.preview = null }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(doc.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = { activity.preview = null }) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "Înapoi")
                    }
                },
                actions = {
                    TextButton(onClick = { activity.toggleFavorite(doc) }) {
                        Text(if (favorite) "★" else "☆")
                    }
                    IconButton(onClick = { activity.openDoc(doc) }) {
                        Icon(EyeIcon, contentDescription = "Deschide")
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "Mai mult")
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("Partajează") },
                                onClick = {
                                    menuOpen = false
                                    activity.shareDoc(doc)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Partajează cu parolă") },
                                onClick = {
                                    menuOpen = false
                                    activity.askSecureShare(doc)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Termen de expirare") },
                                onClick = {
                                    menuOpen = false
                                    activity.askExpiry(doc)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Ștampilă și numerotare") },
                                onClick = {
                                    menuOpen = false
                                    stampOpen = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Redactează pagină") },
                                onClick = {
                                    menuOpen = false
                                    redactOpen = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Comprimă (copie)") },
                                onClick = {
                                    menuOpen = false
                                    compressOpen = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Filtru: gri") },
                                onClick = {
                                    menuOpen = false
                                    activity.applyFilter(doc, PdfFilter.GRAY)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Filtru: alb-negru") },
                                onClick = {
                                    menuOpen = false
                                    activity.applyFilter(doc, PdfFilter.BLACK_WHITE)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Filtru: contrast") },
                                onClick = {
                                    menuOpen = false
                                    activity.applyFilter(doc, PdfFilter.CONTRAST)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Etichete") },
                                onClick = {
                                    menuOpen = false
                                    tagging = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Exportă Word") },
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
                "Pagina ${index + 1} din $count",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            bitmap?.let { bmp ->
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "Pagina ${index + 1}",
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                IconButton(
                    onClick = { activity.runPageEdit(doc) { PdfOps.movePage(doc.file, index, index - 1) } },
                    enabled = index > 0,
                ) { Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Sus") }
                IconButton(
                    onClick = { activity.runPageEdit(doc) { PdfOps.movePage(doc.file, index, index + 1) } },
                    enabled = index < count - 1,
                ) { Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Jos") }
                IconButton(
                    onClick = { activity.runPageEdit(doc) { PdfOps.rotatePage(doc.file, index) } },
                ) { Icon(Icons.Filled.Refresh, contentDescription = "Rotește") }
                IconButton(onClick = onSign) { Icon(Icons.Filled.Edit, contentDescription = "Semnează") }
                IconButton(onClick = { activity.extractPage(doc, index) }) {
                    Icon(ExtractIcon, contentDescription = "Extrage")
                }
                IconButton(
                    onClick = { activity.runPageEdit(doc) { PdfOps.deletePage(doc.file, index) } },
                    enabled = count > 1,
                ) { Icon(Icons.Filled.Delete, contentDescription = "Șterge") }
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
        title = { Text("Semnătură") },
        text = {
            Column {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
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
                    Text("Șterge desenul")
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = strokes.isNotEmpty(),
                onClick = { onSave(renderSignature(strokes, boxSize)) },
            ) { Text("Pune pe pagină") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Renunță") }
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
