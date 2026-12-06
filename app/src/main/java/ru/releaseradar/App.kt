package ru.releaseradar

import android.Manifest
import android.app.Activity
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings as AndroidSettings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private const val DAY_MS = 24L * 60 * 60 * 1000

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App(onThemeChange: (String, Boolean) -> Unit, startInSettings: Boolean = false) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { Settings(context) }

    var artists by remember { mutableStateOf<List<Artist>>(emptyList()) }
    var releases by remember { mutableStateOf<List<Release>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var tab by remember { mutableIntStateOf(0) }
    var showAdd by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(startInSettings) }
    var importProgress by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var lastCheck by remember { mutableLongStateOf(prefs.lastCheck) }
    var pendingDelete by remember { mutableStateOf<Artist?>(null) }
    var showDeleteAll by remember { mutableStateOf(false) }
    var pendingRestore by remember { mutableStateOf<Backup.Parsed?>(null) }
    var updateInfo by remember { mutableStateOf<UpdateInfo?>(null) }
    var updateProgress by remember { mutableIntStateOf(-1) }
    var updateChecking by remember { mutableStateOf(false) }
    var updateChecked by remember { mutableStateOf(false) }
    var updateError by remember { mutableStateOf<String?>(null) }
    var updateBannerHidden by remember { mutableStateOf(false) }
    var pendingInstall by remember { mutableStateOf<File?>(null) }
    var showLogs by remember { mutableStateOf(false) }
    var logLines by remember { mutableStateOf<List<String>>(emptyList()) }
    var logsNewestFirst by remember { mutableStateOf(true) }
    var search by remember { mutableStateOf("") }
    var typeFilter by remember { mutableStateOf("all") }
    var preferredSource by remember { mutableStateOf(prefs.preferredSource) }
    /** Что показать после обновления; null — окно закрыто. */
    var whatsNew by remember { mutableStateOf<List<Changelog.Entry>?>(null) }
    /** Полная история версий из настроек. */
    var showChangelog by remember { mutableStateOf(false) }

    // Системная кнопка «назад»: из настроек и журнала возвращаемся на главный
    // экран, а не выходим из приложения.
    BackHandler(enabled = showSettings || showLogs) {
        if (showLogs) {
            showLogs = false
        } else {
            showSettings = false
            preferredSource = prefs.preferredSource
        }
    }

    fun reload() {
        artists = Store.loadArtists(context)
        releases = Store.loadReleases(context)
    }

    LaunchedEffect(Unit) {
        reload()

        // Окно «Что изменилось»: один раз после установки новой версии.
        val seenVersion = prefs.lastSeenVersion
        if (seenVersion == 0) {
            // Первая установка — окно не нужно, версию запоминаем сразу.
            // Если же человек уже пользовался приложением (были проверки или
            // артисты), значит это обновление с версии без истории изменений.
            val usedBefore = prefs.lastCheck > 0 || Store.loadArtists(context).isNotEmpty()
            if (usedBefore) {
                whatsNew = listOf(Changelog.latest())
            } else {
                prefs.lastSeenVersion = BuildConfig.VERSION_CODE
            }
        } else if (seenVersion < BuildConfig.VERSION_CODE) {
            whatsNew = Changelog.newerThan(seenVersion)
        }

        // Один раз дозаполняем фото артистам, добавленным до появления аватарок.
        if (!prefs.imageBackfillDone) {
            val all = withContext(Dispatchers.IO) {
                val list = Store.loadArtists(context).toMutableList()
                var changed = false
                for (i in list.indices) {
                    if (list[i].imageUrl != null) continue
                    val fixed = runCatching {
                        ReleaseApi.ensureIds(list[i], prefs.sources())
                    }.getOrNull() ?: continue
                    if (fixed != list[i]) {
                        list[i] = fixed
                        changed = true
                    }
                }
                if (changed) Store.saveArtists(context, list)
                list
            }
            prefs.imageBackfillDone = true
            artists = all
        }

        // Тихая проверка обновлений при запуске.
        UpdateChecker.check(context).onSuccess { info ->
            updateChecked = true
            if (info != null) {
                updateInfo = info
                updateBannerHidden = false
            }
        }
    }

    // Экран разрешения «Установка неизвестных приложений»: после возврата
    // продолжаем установку уже скачанного APK.
    val installPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        val file = pendingInstall
        if (file != null && UpdateInstaller.canInstall(context)) {
            pendingInstall = null
            if (!UpdateInstaller.install(context, file)) {
                updateError = context.getString(R.string.update_install_failed)
            }
        }
    }

    fun checkUpdates(manual: Boolean) {
        if (updateChecking) return
        scope.launch {
            updateChecking = true
            updateError = null
            val result = UpdateChecker.check(context)
            updateChecking = false
            updateChecked = true

            result.onSuccess { info ->
                if (info != null) {
                    AppLog.i("Update", "Доступна версия ${info.version}")
                    updateInfo = info
                    updateBannerHidden = false
                } else if (manual) {
                    AppLog.i("Update", "Обновлений нет")
                    updateInfo = null
                }
            }.onFailure { error ->
                AppLog.w("Update", "Не удалось проверить обновления: ${error.message}")
                if (manual) {
                    updateError = context.getString(
                        R.string.update_check_failed,
                        error.message ?: ""
                    )
                }
            }
        }
    }

    fun installUpdate() {
        val info = updateInfo ?: return
        if (updateProgress >= 0) return

        scope.launch {
            updateError = null
            updateProgress = 0
            AppLog.i("Update", "Скачивание ${info.version}: ${info.url}")
            val file = UpdateInstaller.download(context, info.url) { percent ->
                updateProgress = percent
            }
            updateProgress = -1

            if (file == null) {
                AppLog.e("Update", "Не удалось скачать обновление")
                updateError = context.getString(R.string.update_download_failed)
                return@launch
            }

            AppLog.i("Update", "Скачано: ${file.length()} байт")
            if (UpdateInstaller.canInstall(context)) {
                if (!UpdateInstaller.install(context, file)) {
                    updateError = context.getString(R.string.update_install_failed)
                }
            } else {
                pendingInstall = file
                runCatching {
                    installPermissionLauncher.launch(
                        UpdateInstaller.installPermissionIntent(context)
                    )
                }.onFailure {
                    updateError = context.getString(R.string.update_install_failed)
                }
            }
        }
    }

    // Разрешение на уведомления (Android 13+).
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    fun addArtists(rawNames: List<String>) {
        val todo = rawNames
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
        if (todo.isEmpty()) return

        val sources = prefs.sources()
        if (!sources.any) {
            status = context.getString(R.string.source_disabled)
            return
        }

        scope.launch {
            busy = true
            var added = 0
            val notFound = ArrayList<String>()
            val list = withContext(Dispatchers.IO) {
                Store.loadArtists(context).toMutableList()
            }
            val existing = list.map { it.name.lowercase() }.toMutableSet()

            todo.forEachIndexed { index, name ->
                status = context.getString(R.string.status_searching, name, index + 1, todo.size)
                if (name.lowercase() in existing) return@forEachIndexed

                val artist = withContext(Dispatchers.IO) { ReleaseApi.resolveArtist(name, sources) }
                if (artist != null) {
                    list.add(artist)
                    existing.add(artist.name.lowercase())
                    added++
                } else {
                    notFound.add(name)
                }
            }

            withContext(Dispatchers.IO) { Store.saveArtists(context, list) }
            reload()
            busy = false
            status = if (notFound.isEmpty()) {
                context.getString(R.string.status_added, added)
            } else {
                context.getString(R.string.status_added_notfound, added, notFound.size)
            }

            if (notFound.isNotEmpty()) {
                Notifier.notifyImportFailed(context, added, notFound)
            }
        }
    }

    fun startCheck() {
        scope.launch {
            busy = true
            status = context.getString(R.string.status_checking)
            AppLog.i("App", "Ручная проверка запущена")
            val result = ReleaseChecker.check(context) { message -> status = message }
            // Если проверка прошла, отменяем запланированный перенос.
            if (result.checked > 0 && result.failed < result.checked) {
                prefs.retryCount = 0
                Scheduler.cancelNetworkRetry(context)
            }
            reload()
            lastCheck = prefs.lastCheck
            busy = false
            status = buildString {
                append(
                    if (result.fresh > 0) context.getString(R.string.status_new_count, result.fresh)
                    else context.getString(R.string.status_no_new)
                )
                if (result.failed > 0) {
                    append(context.getString(R.string.status_failed_suffix, result.failed))
                }
            }
        }
    }

    val txtLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult

        scope.launch {
            busy = true
            status = context.getString(R.string.import_reading)
            val names = withContext(Dispatchers.IO) { readNames(context, uri) }
            AppLog.i("Import", "В файле имён: ${names.size}")
            if (names.isEmpty()) {
                busy = false
                status = context.getString(R.string.import_empty)
                return@launch
            }

            val sources = prefs.sources()
            val list = withContext(Dispatchers.IO) {
                Store.loadArtists(context).toMutableList()
            }
            val existing = list.map { it.name.lowercase() }.toMutableSet()
            val todo = names.filter { it.lowercase() !in existing }

            var added = 0
            val notFound = ArrayList<String>()

            todo.forEachIndexed { index, name ->
                importProgress = (index + 1) to todo.size
                val artist = withContext(Dispatchers.IO) { ReleaseApi.resolveArtist(name, sources) }
                if (artist != null) {
                    if (artist.name.lowercase() in existing) {
                        // Такой артист уже есть (например, другое написание имени).
                    } else {
                        list.add(artist)
                        existing.add(artist.name.lowercase())
                        added++
                    }
                } else {
                    notFound.add(name)
                }
                if (index % 3 == 2) {
                    val snapshot = list.toList()
                    withContext(Dispatchers.IO) { Store.saveArtists(context, snapshot) }
                    artists = snapshot
                }
            }

            withContext(Dispatchers.IO) { Store.saveArtists(context, list) }
            AppLog.i(
                "Import",
                "Импорт завершён: добавлено $added, не найдено ${notFound.size}"
            )
            reload()
            importProgress = null
            busy = false
            status = if (notFound.isEmpty()) {
                context.getString(R.string.status_added, added)
            } else {
                context.getString(R.string.status_added_notfound, added, notFound.size)
            }

            if (notFound.isNotEmpty()) {
                Notifier.notifyImportFailed(context, added, notFound)
            }
        }
    }

    // Экспорт списка артистов в TXT.
    val exportArtistsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val text = artists.joinToString("\n") { it.name }
            val ok = withContext(Dispatchers.IO) { writeText(context, uri, text) }
            status = context.getString(if (ok) R.string.export_done else R.string.export_error)
        }
    }

    // Резервная копия JSON.
    val backupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                writeText(context, uri, Backup.toJson(context))
            }
            status = context.getString(if (ok) R.string.backup_done else R.string.export_error)
        }
    }

    // Экспорт журнала событий в TXT.
    val logsExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val text = withContext(Dispatchers.IO) { AppLog.read().joinToString("\n") }
            val ok = withContext(Dispatchers.IO) { writeText(context, uri, text) }
            status = context.getString(if (ok) R.string.logs_export_done else R.string.export_error)
        }
    }

    // Восстановление из копии.
    val restoreLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val text = withContext(Dispatchers.IO) { readText(context, uri) }
            val parsed = text?.let { Backup.parse(it) }
            if (parsed == null) {
                status = context.getString(R.string.restore_invalid)
            } else {
                pendingRestore = parsed
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            stringResource(if (showSettings) R.string.settings_title else R.string.app_name),
                            fontWeight = FontWeight.Bold
                        )
                        if (!showSettings) {
                            Text(
                                stringResource(R.string.topbar_subtitle),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                navigationIcon = {
                    if (showSettings) {
                        IconButton(onClick = {
                            showSettings = false
                            preferredSource = prefs.preferredSource
                        }) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.settings_back)
                            )
                        }
                    }
                },
                actions = {
                    if (!showSettings) {
                        IconButton(
                            onClick = { startCheck() },
                            enabled = !busy && artists.isNotEmpty()
                        ) {
                            Icon(
                                Icons.Default.Refresh,
                                contentDescription = stringResource(R.string.action_check_now)
                            )
                        }
                        IconButton(onClick = {
                            PreviewPlayer.stop()
                            showSettings = true
                        }) {
                            Icon(
                                Icons.Default.Settings,
                                contentDescription = stringResource(R.string.action_settings)
                            )
                        }
                    }
                }
            )
        }
    ) { padding ->
        if (showSettings) {
            SettingsScreen(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize(),
                prefs = prefs,
                onBack = {
                    showSettings = false
                    preferredSource = prefs.preferredSource
                },
                onThemeChange = onThemeChange,
                onCheckNow = { startCheck() },
                updateInfo = updateInfo,
                updateProgress = updateProgress,
                updateError = updateError,
                updateChecking = updateChecking,
                updateChecked = updateChecked,
                onCheckUpdates = { checkUpdates(manual = true) },
                onInstallUpdate = { installUpdate() },
                onExportArtists = { exportArtistsLauncher.launch("artists.txt") },
                onBackup = { backupLauncher.launch("soundfound-backup.json") },
                onRestore = {
                    restoreLauncher.launch(
                        arrayOf("application/json", "text/plain", "application/octet-stream")
                    )
                },
                onDeleteAllArtists = { showDeleteAll = true },
                onOpenLogs = {
                    logLines = AppLog.read()
                    showLogs = true
                },
                onOpenChangelog = { showChangelog = true },
                onStatus = { message -> status = message }
            )
        } else {
            Column(
                Modifier
                    .padding(padding)
                    .fillMaxSize()
            ) {
                val today = LocalDate.now()
                val todayText = today.toString()
                val yesterdayText = today.minusDays(1).toString()

                val query = search.trim().lowercase()

                fun matchesQuery(release: Release): Boolean =
                    query.isEmpty() ||
                        release.title.lowercase().contains(query) ||
                        release.artist.lowercase().contains(query)

                fun matchesType(release: Release): Boolean = when (typeFilter) {
                    "album" -> release.type.equals("album", ignoreCase = true)
                    "ep" -> release.type.equals("EP", ignoreCase = true)
                    "single" -> release.type.equals("single", ignoreCase = true)
                    else -> true
                }

                // Лента «Релизы» — только вышедшее за последние сутки.
                val recentAll = releases
                    .filter { it.date != null && it.date in yesterdayText..todayText }
                    .sortedByDescending { it.date }

                // Всё, что выйдет в ближайшие 30 дней, — отдельно.
                val upcomingAll = releases
                    .filter { it.date != null && it.date > todayText }
                    .sortedBy { it.date }

                val recentReleases = recentAll.filter { matchesType(it) && matchesQuery(it) }
                val upcomingReleases = upcomingAll.filter { matchesType(it) && matchesQuery(it) }

                val visibleArtists = if (query.isEmpty()) artists
                else artists.filter { it.name.lowercase().contains(query) }

                // «Новых за сутки» — ровно то, что сейчас в ленте, а не вся
                // накопленная база с недавним firstSeen.
                val newCount = recentAll.size

                StatusCard(
                    artistCount = artists.size,
                    releaseCount = recentAll.size + upcomingAll.size,
                    newCount = newCount,
                    lastCheck = lastCheck,
                    nextCheck = Scheduler.nextPlannedCheck(context),
                    status = status,
                    busy = busy
                )

                updateInfo?.let { info ->
                    if (!updateBannerHidden) {
                        UpdateBanner(
                            version = info.version,
                            progress = updateProgress,
                            error = updateError,
                            onInstall = { installUpdate() },
                            onLater = { updateBannerHidden = true }
                        )
                    }
                }

                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            txtLauncher.launch(
                                arrayOf("text/plain", "text/*", "application/octet-stream")
                            )
                        },
                        enabled = !busy,
                        modifier = Modifier.weight(1.2f),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(stringResource(R.string.import_txt), fontSize = 13.sp, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { showAdd = true },
                        enabled = !busy,
                        modifier = Modifier.weight(0.9f),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            stringResource(R.string.add_artist_short),
                            fontSize = 13.sp,
                            maxLines = 1
                        )
                    }
                    OutlinedButton(
                        onClick = { startCheck() },
                        enabled = !busy && artists.isNotEmpty(),
                        modifier = Modifier.weight(1.1f),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(stringResource(R.string.check_short), fontSize = 13.sp, maxLines = 1)
                    }
                }

                Spacer(Modifier.height(8.dp))

                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    placeholder = {
                        Text(
                            stringResource(
                                if (tab == 2) R.string.search_artists
                                else R.string.search_releases
                            ),
                            fontSize = 13.sp
                        )
                    },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (search.isNotEmpty()) {
                            IconButton(onClick = { search = "" }) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = stringResource(R.string.cancel)
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )

                if (tab != 2) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "all" to R.string.filter_all,
                            "album" to R.string.filter_albums,
                            "ep" to R.string.type_ep,
                            "single" to R.string.filter_singles
                        ).forEach { (value, label) ->
                            FilterChip(
                                selected = typeFilter == value,
                                onClick = { typeFilter = value },
                                label = { Text(stringResource(label), fontSize = 12.sp) }
                            )
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))

                TabRow(selectedTabIndex = tab) {
                    Tab(
                        selected = tab == 0,
                        onClick = {
                            PreviewPlayer.stop()
                            tab = 0
                        },
                        text = {
                            Text(
                                "${stringResource(R.string.tab_releases)} (${recentAll.size})",
                                fontSize = 12.sp,
                                maxLines = 1
                            )
                        }
                    )
                    Tab(
                        selected = tab == 1,
                        onClick = {
                            PreviewPlayer.stop()
                            tab = 1
                        },
                        text = {
                            Text(
                                "${stringResource(R.string.tab_upcoming)} (${upcomingAll.size})",
                                fontSize = 11.sp,
                                maxLines = 1
                            )
                        }
                    )
                    Tab(
                        selected = tab == 2,
                        onClick = {
                            PreviewPlayer.stop()
                            tab = 2
                        },
                        text = {
                            Text(
                                "${stringResource(R.string.tab_artists)} (${artists.size})",
                                fontSize = 12.sp,
                                maxLines = 1
                            )
                        }
                    )
                }

                when (tab) {
                    0 -> ReleasesList(
                        recentReleases,
                        stringResource(
                            when {
                                artists.isEmpty() -> R.string.empty_releases_no_artists
                                recentAll.isNotEmpty() -> R.string.empty_search
                                else -> R.string.empty_releases
                            }
                        ),
                        preferredSource
                    )
                    1 -> ReleasesList(
                        upcomingReleases,
                        stringResource(
                            when {
                                artists.isEmpty() -> R.string.empty_releases_no_artists
                                upcomingAll.isNotEmpty() -> R.string.empty_search
                                else -> R.string.empty_upcoming
                            }
                        ),
                        preferredSource
                    )
                    else -> ArtistsList(
                        visibleArtists,
                        stringResource(
                            if (artists.isNotEmpty()) R.string.empty_search
                            else R.string.empty_artists
                        )
                    ) { artist -> pendingDelete = artist }
                }
            }
        }
    }

    if (showAdd) {
        var input by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text(stringResource(R.string.add_title)) },
            text = {
                Column {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        label = { Text(stringResource(R.string.add_hint)) },
                        singleLine = false,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(R.string.add_multiline_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val names = input.lines()
                        showAdd = false
                        addArtists(names)
                    },
                    enabled = input.isNotBlank()
                ) {
                    Text(stringResource(R.string.add_button))
                }
            },
            dismissButton = {
                TextButton(onClick = { showAdd = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    pendingDelete?.let { artist ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.delete_title)) },
            text = { Text(stringResource(R.string.delete_text, artist.name)) },
            confirmButton = {
                TextButton(onClick = {
                    val updated = Store.loadArtists(context)
                        .filterNot { it.name.equals(artist.name, ignoreCase = true) }
                    Store.saveArtists(context, updated)
                    pendingDelete = null
                    reload()
                    status = context.getString(R.string.status_deleted, artist.name)
                }) { Text(stringResource(R.string.delete_button)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showDeleteAll) {
        var clearReleases by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showDeleteAll = false },
            title = { Text(stringResource(R.string.delete_all_title)) },
            text = {
                Column {
                    Text(stringResource(R.string.delete_all_text, artists.size))
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = clearReleases,
                            onCheckedChange = { clearReleases = it }
                        )
                        Text(
                            stringResource(R.string.delete_all_clear_releases),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val count = artists.size
                    Store.saveArtists(context, emptyList())
                    if (clearReleases) Store.saveReleases(context, emptyList())
                    AppLog.i(
                        "App",
                        "Удалены все артисты: $count, история релизов очищена: $clearReleases"
                    )
                    showDeleteAll = false
                    reload()
                    ReleaseWidgetProvider.updateAll(context)
                    status = context.getString(R.string.status_deleted_all, count)
                }) {
                    Text(
                        stringResource(R.string.delete_all_button),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAll = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showLogs) {
        val visible = if (logsNewestFirst) logLines.asReversed() else logLines
        Dialog(onDismissRequest = { showLogs = false }) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                tonalElevation = 4.dp
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        stringResource(R.string.logs_title),
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                    Spacer(Modifier.height(8.dp))

                    if (visible.isEmpty()) {
                        Text(
                            stringResource(R.string.logs_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        LazyColumn(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(max = 420.dp)
                        ) {
                            items(visible) { line ->
                                Text(
                                    line,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                    modifier = Modifier.padding(vertical = 1.dp)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(
                            onClick = {
                                logLines = AppLog.read()
                                logsNewestFirst = !logsNewestFirst
                            }
                        ) {
                            Text(
                                stringResource(
                                    if (logsNewestFirst) R.string.logs_sort_old
                                    else R.string.logs_sort_new
                                ),
                                fontSize = 12.sp
                            )
                        }
                        TextButton(
                            enabled = logLines.isNotEmpty(),
                            onClick = { logsExportLauncher.launch("soundfound-log.txt") }
                        ) {
                            Text(stringResource(R.string.logs_export), fontSize = 12.sp)
                        }
                        TextButton(
                            enabled = logLines.isNotEmpty(),
                            onClick = {
                                AppLog.clear()
                                logLines = emptyList()
                                status = context.getString(R.string.logs_cleared)
                            }
                        ) {
                            Text(
                                stringResource(R.string.logs_clear),
                                color = MaterialTheme.colorScheme.error,
                                fontSize = 12.sp
                            )
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = { showLogs = false }) {
                            Text(stringResource(R.string.close))
                        }
                    }
                }
            }
        }
    }

    pendingRestore?.let { parsed ->
        AlertDialog(
            onDismissRequest = { pendingRestore = null },
            title = { Text(stringResource(R.string.restore_confirm_title)) },
            text = { Text(stringResource(R.string.restore_confirm_text)) },
            confirmButton = {
                TextButton(onClick = {
                    val (a, r) = Backup.restore(context, parsed)
                    AppLog.i("App", "Восстановление из копии: артистов $a, релизов $r")
                    pendingRestore = null
                    reload()
                    status = context.getString(R.string.restore_done, a, r)
                }) { Text(stringResource(R.string.restore_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestore = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    importProgress?.let { (done, total) ->
        Dialog(onDismissRequest = { }) {
            Surface(shape = RoundedCornerShape(16.dp)) {
                Column(
                    Modifier.padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(14.dp))
                    Text(stringResource(R.string.import_progress, done, total))
                    Spacer(Modifier.height(4.dp))
                    Text(
                        stringResource(R.string.import_wait),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    whatsNew?.let { entries ->
        ChangelogDialog(
            entries = entries,
            fullHistory = false,
            onDismiss = {
                // Отмечаем версию просмотренной только после закрытия окна:
                // если приложение свернуть, окно появится при следующем запуске.
                prefs.lastSeenVersion = BuildConfig.VERSION_CODE
                whatsNew = null
            }
        )
    }

    if (showChangelog) {
        ChangelogDialog(
            entries = Changelog.entries,
            fullHistory = true,
            onDismiss = { showChangelog = false }
        )
    }
}

@Composable
private fun StatusCard(
    artistCount: Int,
    releaseCount: Int,
    newCount: Int,
    lastCheck: Long,
    nextCheck: Long,
    status: String,
    busy: Boolean
) {
    Card(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(
                stringResource(R.string.status_summary, artistCount, releaseCount),
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(2.dp))
            Text(
                stringResource(R.string.status_new_week, newCount),
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                if (lastCheck > 0) stringResource(R.string.status_last_check, formatTime(lastCheck))
                else stringResource(R.string.status_never_checked),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                stringResource(R.string.status_next_check, formatTime(nextCheck)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (status.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    status,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            if (busy) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun UpdateBanner(
    version: String,
    progress: Int,
    error: String?,
    onInstall: () -> Unit,
    onLater: () -> Unit
) {
    Card(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(
                stringResource(R.string.update_banner_title, version),
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.update_available_text),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (progress >= 0) {
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { progress / 100f },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(R.string.update_downloading, progress),
                    style = MaterialTheme.typography.bodySmall
                )
            }
            error?.let {
                Spacer(Modifier.height(8.dp))
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onInstall,
                    enabled = progress < 0,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(stringResource(R.string.update_install_now), fontSize = 13.sp)
                }
                TextButton(onClick = onLater, enabled = progress < 0) {
                    Text(stringResource(R.string.later), fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
private fun ReleasesList(
    releases: List<Release>,
    emptyText: String,
    preferredSource: String
) {
    if (releases.isEmpty()) {
        EmptyState(emptyText)
        return
    }

    // Уходим с экрана — выключаем превью, чтобы звук не остался играть.
    DisposableEffect(Unit) { onDispose { PreviewPlayer.stop() } }

    val now = System.currentTimeMillis()
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(releases) { release ->
            ReleaseCard(release, release.firstSeen > now - DAY_MS, preferredSource)
        }
    }
}

@Composable
private fun ReleaseCard(release: Release, isNew: Boolean, preferredSource: String) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val url = release.bestUrl(preferredSource)
    val openSource = release.bestSource(preferredSource)
    var previewState by remember(release.key) { mutableIntStateOf(0) }

    // Превью умеют отдавать iTunes и Deezer; у Яндекса его нет.
    val previewCapable = release.previewUrl != null ||
        release.links.containsKey("itunes") ||
        release.links.containsKey("deezer")

    val clickModifier = if (url != null) {
        Modifier.clickable {
            PreviewPlayer.stop()
            previewState = 0
            runCatching { uriHandler.openUri(url) }
        }
    } else {
        Modifier
    }

    Card(
        Modifier
            .fillMaxWidth()
            .then(clickModifier)
    ) {
        Row(
            Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CoverArt(release.coverUrl)

            Spacer(Modifier.width(10.dp))

            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        release.title,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (isNew) {
                        Spacer(Modifier.width(6.dp))
                        Tag(stringResource(R.string.new_badge), MaterialTheme.colorScheme.primaryContainer)
                    }
                }
                Text(
                    release.artist,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Tag(typeLabel(release.type))
                    Tag(sourceLabel(openSource))
                    release.date?.let { Tag(it) }
                }
            }

            if (previewCapable) {
                Spacer(Modifier.width(4.dp))
                IconButton(
                    onClick = {
                        if (previewState != 0) {
                            PreviewPlayer.stop()
                            previewState = 0
                        } else {
                            previewState = 1
                            scope.launch {
                                val preview = withContext(Dispatchers.IO) {
                                    runCatching { Previews.resolve(release) }.getOrNull()
                                }
                                if (preview.isNullOrBlank()) {
                                    previewState = 0
                                    Toast.makeText(
                                        context,
                                        context.getString(R.string.preview_none),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                } else {
                                    PreviewPlayer.play(preview) { previewState = 0 }
                                    previewState = 2
                                }
                            }
                        }
                    }
                ) {
                    if (previewState == 1) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            if (previewState == 2) Icons.Default.Close
                            else Icons.Default.PlayArrow,
                            contentDescription = stringResource(
                                if (previewState == 2) R.string.preview_stop
                                else R.string.preview_play
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CoverArt(url: String?) {
    Box(
        Modifier
            .size(56.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        if (!url.isNullOrBlank()) {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun ArtistsList(
    artists: List<Artist>,
    emptyText: String,
    onDelete: (Artist) -> Unit
) {
    if (artists.isEmpty()) {
        EmptyState(emptyText)
        return
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(artists) { artist ->
            Card(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ArtistAvatar(artist.name, artist.imageUrl)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(artist.name, fontWeight = FontWeight.SemiBold)
                        val ids = listOfNotNull(
                            artist.itunesId?.let { "iTunes: $it" },
                            artist.yandexId?.let { "Яндекс: $it" },
                            artist.deezerId?.let { "Deezer: $it" },
                            artist.musicBrainzId?.let { "MB: $it" }
                        )
                        if (ids.isNotEmpty()) {
                            Text(
                                ids.joinToString(" · "),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(onClick = { onDelete(artist) }) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = stringResource(R.string.delete_button),
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ArtistAvatar(name: String, url: String?) {
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center
    ) {
        Text(
            name.trim().take(1).uppercase(),
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            fontSize = 18.sp
        )
        if (!url.isNullOrBlank()) {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
            )
        }
    }
}

@Composable
private fun SettingsScreen(
    modifier: Modifier,
    prefs: Settings,
    onBack: () -> Unit,
    onThemeChange: (String, Boolean) -> Unit,
    onCheckNow: () -> Unit,
    updateInfo: UpdateInfo?,
    updateProgress: Int,
    updateError: String?,
    updateChecking: Boolean,
    updateChecked: Boolean,
    onCheckUpdates: () -> Unit,
    onInstallUpdate: () -> Unit,
    onExportArtists: () -> Unit,
    onBackup: () -> Unit,
    onRestore: () -> Unit,
    onDeleteAllArtists: () -> Unit,
    onOpenLogs: () -> Unit,
    onOpenChangelog: () -> Unit,
    onStatus: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var useItunes by remember { mutableStateOf(prefs.useItunes) }
    var useYandex by remember { mutableStateOf(prefs.useYandex) }
    var useDeezer by remember { mutableStateOf(prefs.useDeezer) }
    var useMusicBrainz by remember { mutableStateOf(prefs.useMusicBrainz) }
    var checkHour by remember { mutableIntStateOf(prefs.checkHour) }
    var checkMinute by remember { mutableIntStateOf(prefs.checkMinute) }
    var themeMode by remember { mutableStateOf(prefs.themeMode) }
    var dynamicColor by remember { mutableStateOf(prefs.dynamicColor) }
    var telegramEnabled by remember { mutableStateOf(prefs.telegramEnabled) }
    var telegramToken by remember { mutableStateOf(prefs.telegramToken) }
    var telegramChat by remember { mutableStateOf(prefs.telegramChatId) }
    var preferredSource by remember { mutableStateOf(prefs.preferredSource) }

    fun applyTheme(mode: String, dynamic: Boolean) {
        themeMode = mode
        dynamicColor = dynamic
        prefs.themeMode = mode
        prefs.dynamicColor = dynamic
        onThemeChange(mode, dynamic)
    }

    fun pickTime() {
        TimePickerDialog(
            context,
            { _, hour, minute ->
                checkHour = hour
                checkMinute = minute
                prefs.checkHour = hour
                prefs.checkMinute = minute
                Scheduler.scheduleNext(context)
            },
            checkHour,
            checkMinute,
            true
        ).show()
    }

    val hasSources = useItunes || useYandex || useDeezer || useMusicBrainz

    LazyColumn(
        modifier,
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            SectionTitle(stringResource(R.string.section_sources))
            SourceRow(
                title = stringResource(R.string.source_itunes),
                subtitle = stringResource(R.string.source_itunes_desc),
                checked = useItunes
            ) { v ->
                useItunes = v
                prefs.useItunes = v
                if (!v && !useYandex && !useDeezer && !useMusicBrainz) {
                    useYandex = true
                    prefs.useYandex = true
                }
            }
            SourceRow(
                title = stringResource(R.string.source_yandex),
                subtitle = stringResource(R.string.source_yandex_desc),
                checked = useYandex
            ) { v ->
                useYandex = v
                prefs.useYandex = v
                if (!v && !useItunes && !useDeezer && !useMusicBrainz) {
                    useItunes = true
                    prefs.useItunes = true
                }
            }
            SourceRow(
                title = stringResource(R.string.source_deezer),
                subtitle = stringResource(R.string.source_deezer_desc),
                checked = useDeezer
            ) { v ->
                useDeezer = v
                prefs.useDeezer = v
                if (!v && !useItunes && !useYandex && !useMusicBrainz) {
                    useItunes = true
                    prefs.useItunes = true
                }
            }
            SourceRow(
                title = stringResource(R.string.source_musicbrainz),
                subtitle = stringResource(R.string.source_musicbrainz_desc),
                checked = useMusicBrainz
            ) { v ->
                useMusicBrainz = v
                prefs.useMusicBrainz = v
                if (!v && !useItunes && !useYandex && !useDeezer) {
                    useItunes = true
                    prefs.useItunes = true
                }
            }
            if (!hasSources) {
                Text(
                    stringResource(R.string.source_disabled),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        item {
            HorizontalDivider()
            SectionTitle(stringResource(R.string.section_opening))
            Text(
                stringResource(R.string.preferred_source),
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    "auto" to stringResource(R.string.preferred_auto),
                    "yandex" to stringResource(R.string.source_label_yandex),
                    "itunes" to stringResource(R.string.source_label_itunes),
                    "deezer" to stringResource(R.string.source_label_deezer)
                ).forEach { (value, label) ->
                    FilterChip(
                        selected = preferredSource == value,
                        onClick = {
                            preferredSource = value
                            prefs.preferredSource = value
                        },
                        label = { Text(label, fontSize = 12.sp) }
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.preferred_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        item {
            HorizontalDivider()
            SectionTitle(stringResource(R.string.section_schedule))
        }

        item {
            Card(
                Modifier
                    .fillMaxWidth()
                    .clickable { pickTime() }
            ) {
                Row(
                    Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        stringResource(R.string.check_time, formatHourMinute(checkHour, checkMinute)),
                        modifier = Modifier.weight(1f),
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        stringResource(R.string.check_short),
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 13.sp
                    )
                }
            }
        }

        item {
            if (Build.VERSION.SDK_INT >= 31) {
                val alarmManager = context.getSystemService(android.app.AlarmManager::class.java)
                if (alarmManager != null && !alarmManager.canScheduleExactAlarms()) {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp)) {
                            Text(
                                stringResource(R.string.exact_alarm),
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                stringResource(R.string.exact_alarm_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(
                                            AndroidSettings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                            Uri.parse("package:${context.packageName}")
                                        )
                                    )
                                }
                            }) {
                                Text(stringResource(R.string.exact_alarm_grant))
                            }
                        }
                    }
                }
            }
        }

        item {
            HorizontalDivider()
            SectionTitle(stringResource(R.string.section_theme))
            Text(stringResource(R.string.theme), fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    "system" to stringResource(R.string.theme_system),
                    "light" to stringResource(R.string.theme_light),
                    "dark" to stringResource(R.string.theme_dark)
                ).forEach { (value, label) ->
                    FilterChip(
                        selected = themeMode == value,
                        onClick = { applyTheme(value, dynamicColor) },
                        label = { Text(label) }
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            SourceRow(
                title = stringResource(R.string.dynamic_color),
                subtitle = stringResource(R.string.dynamic_color_desc),
                checked = dynamicColor
            ) { v -> applyTheme(themeMode, v) }
        }

        item {
            HorizontalDivider()
            SectionTitle(stringResource(R.string.section_language))
            Text(stringResource(R.string.language), fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    Locales.SYSTEM to stringResource(R.string.language_system),
                    Locales.RU to "Русский",
                    Locales.EN to "English"
                ).forEach { (value, label) ->
                    FilterChip(
                        selected = prefs.language.ifEmpty { Locales.SYSTEM } == value,
                        onClick = {
                            if (prefs.language != value) {
                                prefs.language = value
                                // Пересоздаём экран, чтобы применился язык,
                                // и возвращаемся обратно в настройки.
                                findActivity(context)?.let { activity ->
                                    activity.intent.putExtra(
                                        MainActivity.EXTRA_OPEN_SETTINGS,
                                        true
                                    )
                                    activity.recreate()
                                }
                            }
                        },
                        label = { Text(label) }
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.language_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        item {
            HorizontalDivider()
            SectionTitle(stringResource(R.string.section_telegram))
            SourceRow(
                title = stringResource(R.string.telegram_enabled),
                subtitle = stringResource(R.string.telegram_desc),
                checked = telegramEnabled
            ) { v ->
                telegramEnabled = v
                prefs.telegramEnabled = v
            }
            OutlinedTextField(
                value = telegramToken,
                onValueChange = {
                    telegramToken = it
                    prefs.telegramToken = it
                },
                label = { Text(stringResource(R.string.telegram_token)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = telegramChat,
                onValueChange = {
                    telegramChat = it
                    prefs.telegramChatId = it
                },
                label = { Text(stringResource(R.string.telegram_chat)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    enabled = telegramToken.isNotBlank(),
                    onClick = {
                        scope.launch {
                            val id = Telegram.getChatId(telegramToken)
                            if (id != null) {
                                telegramChat = id
                                prefs.telegramChatId = id
                                onStatus(context.getString(R.string.telegram_get_ok, id))
                            } else {
                                onStatus(context.getString(R.string.telegram_get_fail))
                            }
                        }
                    }
                ) { Text(stringResource(R.string.telegram_get_chat), fontSize = 12.sp) }

                OutlinedButton(
                    enabled = telegramToken.isNotBlank() && telegramChat.isNotBlank(),
                    onClick = {
                        scope.launch {
                            val text = Telegram.buildDigest(
                                context,
                                Store.loadReleases(context).take(10)
                            )
                            val id = telegramChat
                            val token = telegramToken
                            val ok = withContext(Dispatchers.IO) {
                                Telegram.sendMessage(token, id, text)
                            }
                            onStatus(
                                context.getString(
                                    if (ok) R.string.telegram_test_ok
                                    else R.string.telegram_test_fail
                                )
                            )
                            AppLog.i(
                                "Telegram",
                                if (ok) "Тестовое сообщение отправлено"
                                else "Тестовое сообщение не отправлено"
                            )
                        }
                    }
                ) { Text(stringResource(R.string.telegram_test), fontSize = 12.sp) }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.telegram_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        item {
            HorizontalDivider()
            SectionTitle(stringResource(R.string.section_data))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onExportArtists) {
                    Text(stringResource(R.string.export_artists), fontSize = 12.sp)
                }
                OutlinedButton(onClick = onBackup) {
                    Text(stringResource(R.string.backup), fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onRestore) {
                Text(stringResource(R.string.restore), fontSize = 12.sp)
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onOpenLogs) {
                Text(stringResource(R.string.logs_open), fontSize = 12.sp)
            }
            Spacer(Modifier.height(4.dp))
            TextButton(onClick = onDeleteAllArtists) {
                Text(
                    stringResource(R.string.delete_all_artists),
                    color = MaterialTheme.colorScheme.error,
                    fontSize = 12.sp
                )
            }
        }

        item {
            HorizontalDivider()
            SectionTitle(stringResource(R.string.section_update))
            Text(
                stringResource(R.string.current_version, BuildConfig.VERSION_NAME),
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onOpenChangelog) {
                Text(stringResource(R.string.whats_new_title), fontSize = 12.sp)
            }
            Spacer(Modifier.height(8.dp))

            if (updateInfo != null) {
                Text(
                    stringResource(R.string.update_available_title, updateInfo.version),
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium
                )
                if (updateProgress >= 0) {
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { updateProgress / 100f },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        stringResource(R.string.update_downloading, updateProgress),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = onInstallUpdate,
                    enabled = updateProgress < 0,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(stringResource(R.string.update_install_now), fontSize = 13.sp)
                }
            } else {
                OutlinedButton(
                    enabled = !updateChecking,
                    onClick = onCheckUpdates
                ) {
                    Text(
                        stringResource(
                            if (updateChecking) R.string.update_checking
                            else R.string.check_updates
                        ),
                        fontSize = 12.sp
                    )
                }
                if (updateChecked && !updateChecking) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        stringResource(R.string.update_none),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            updateError?.let {
                Spacer(Modifier.height(6.dp))
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }

        item {
            HorizontalDivider()
            SectionTitle(stringResource(R.string.section_stats))

            var users by remember { mutableIntStateOf(prefs.usersCount) }
            var downloads by remember { mutableStateOf<Int?>(null) }
            var syncing by remember { mutableStateOf(false) }
            var statsEnabled by remember { mutableStateOf(prefs.statsEnabled) }

            Text(
                stringResource(R.string.stats_users, users),
                style = MaterialTheme.typography.bodyMedium
            )
            downloads?.let { count ->
                Spacer(Modifier.height(2.dp))
                Text(
                    stringResource(R.string.stats_downloads, count),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                enabled = !syncing,
                onClick = {
                    syncing = true
                    scope.launch {
                        val freshUsers = withContext(Dispatchers.IO) { Stats.fetchUsers() }
                        val freshDownloads = withContext(Dispatchers.IO) { Stats.fetchDownloads() }
                        if (freshUsers != null) {
                            users = freshUsers
                            prefs.usersCount = freshUsers
                            prefs.usersCountAt = System.currentTimeMillis()
                        }
                        downloads = freshDownloads
                        syncing = false
                        if (freshUsers == null && freshDownloads == null) {
                            onStatus(context.getString(R.string.stats_fail))
                        }
                    }
                }
            ) {
                Text(
                    stringResource(
                        if (syncing) R.string.stats_loading else R.string.stats_refresh
                    ),
                    fontSize = 12.sp
                )
            }

            Spacer(Modifier.height(6.dp))
            SourceRow(
                title = stringResource(R.string.stats_switch),
                subtitle = stringResource(R.string.stats_hint),
                checked = statsEnabled,
                onChange = { enabled ->
                    statsEnabled = enabled
                    prefs.statsEnabled = enabled
                    if (enabled && !prefs.statsCounted) {
                        scope.launch {
                            withContext(Dispatchers.IO) { Stats.registerInstall(context) }
                            val counted = Settings(context).usersCount
                            if (counted > 0) users = counted
                        }
                    }
                }
            )
        }

        item {
            HorizontalDivider()
            SectionTitle(stringResource(R.string.section_links))
            val uriHandler = LocalUriHandler.current
            val isRu = context.resources.configuration.locales[0].language
                .startsWith("ru", ignoreCase = true)
            OutlinedButton(
                onClick = {
                    runCatching {
                        uriHandler.openUri(
                            "https://superomanello.github.io/SoundFound/?lang=" +
                                if (isRu) "ru" else "en"
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.link_site), fontSize = 12.sp)
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = {
                    runCatching {
                        uriHandler.openUri("https://github.com/Superomanello/SoundFound")
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.link_github), fontSize = 12.sp)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.links_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        item {
            HorizontalDivider()
            OutlinedButton(onClick = { onCheckNow(); onBack() }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.action_check_now))
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp,
        modifier = Modifier.padding(top = 6.dp, bottom = 4.dp)
    )
}

/** Контекст Compose может быть обёрнут — ищем внутри него Activity. */
private fun findActivity(context: Context): Activity? {
    var current: Context = context
    while (current is android.content.ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return current as? Activity
}

@Composable
private fun SourceRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Medium)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun typeLabel(type: String): String = when (type.lowercase()) {
    "single" -> stringResource(R.string.type_single)
    "ep" -> stringResource(R.string.type_ep)
    "album" -> stringResource(R.string.type_album)
    else -> stringResource(R.string.type_other)
}

@Composable
private fun sourceLabel(source: String): String = when (source.lowercase()) {
    "itunes" -> stringResource(R.string.source_label_itunes)
    "yandex" -> stringResource(R.string.source_label_yandex)
    "deezer" -> stringResource(R.string.source_label_deezer)
    "musicbrainz" -> stringResource(R.string.source_label_musicbrainz)
    else -> stringResource(R.string.source_unknown)
}

@Composable
private fun Tag(text: String, color: Color = MaterialTheme.colorScheme.secondaryContainer) {
    Box(
        Modifier
            .background(color, RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text,
            fontSize = 10.sp,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            maxLines = 1
        )
    }
}

@Composable
private fun EmptyState(text: String) {
    Box(
        Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun readNames(context: Context, uri: Uri): List<String> {
    val bytes = runCatching {
        context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
    }.getOrNull() ?: return emptyList()

    val utf8 = String(bytes, Charsets.UTF_8)
    val text = if (utf8.contains('\uFFFD')) {
        runCatching { String(bytes, charset("windows-1251")) }.getOrDefault(utf8)
    } else {
        utf8
    }

    return text.lineSequence()
        .map { it.removePrefix("\uFEFF").trim() }
        .filter { it.isNotEmpty() && !it.startsWith("#") }
        .distinctBy { it.lowercase() }
        .toList()
}

private fun readText(context: Context, uri: Uri): String? = runCatching {
    context.contentResolver.openInputStream(uri)?.use { String(it.readBytes(), Charsets.UTF_8) }
}.getOrNull()

private fun writeText(context: Context, uri: Uri, text: String): Boolean = runCatching {
    context.contentResolver.openOutputStream(uri)?.use { out ->
        out.write(text.toByteArray(Charsets.UTF_8))
    }
    true
}.getOrDefault(false)

private fun formatTime(millis: Long): String {
    val formatter = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")
    return Instant.ofEpochMilli(millis)
        .atZone(ZoneId.systemDefault())
        .format(formatter)
}

private fun formatHourMinute(hour: Int, minute: Int): String =
    "%02d:%02d".format(hour, minute)
