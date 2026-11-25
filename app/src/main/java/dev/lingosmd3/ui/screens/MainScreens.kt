@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package dev.lingosmd3.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.lingosmd3.BuildConfig
import dev.lingosmd3.R
import dev.lingosmd3.data.Challenge
import dev.lingosmd3.data.DashboardPage
import dev.lingosmd3.data.DayCell
import dev.lingosmd3.data.Flashcard
import dev.lingosmd3.data.ProgressDay
import dev.lingosmd3.data.Wordset
import dev.lingosmd3.data.WordsetDetailPage
import dev.lingosmd3.data.WordsetsData
import dev.lingosmd3.ui.CountsBar
import dev.lingosmd3.ui.ErrorState
import dev.lingosmd3.ui.Load
import dev.lingosmd3.ui.LoadViewModel
import dev.lingosmd3.ui.LoadingState
import dev.lingosmd3.ui.htmlToAnnotated
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** Wspólna ramka: ładowanie / błąd / zawartość z przeciąganiem do odświeżenia i odświeżaniem po powrocie na ekran. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> LoadScreen(
    vm: LoadViewModel<T>,
    onLogin: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (T) -> Unit,
) {
    val state by vm.state.collectAsStateWithLifecycle()
    var firstResume by remember { mutableStateOf(true) }
    LifecycleResumeEffect(Unit) {
        if (firstResume) firstResume = false else vm.load()
        onPauseOrDispose {}
    }
    when (val s = state) {
        Load.Loading -> LoadingState(modifier)
        is Load.Failed -> ErrorState(s.error, onRetry = vm::load, onLogin = onLogin, modifier = modifier)
        is Load.Ok -> PullToRefreshBox(isRefreshing = s.refreshing, onRefresh = vm::load, modifier = modifier) { content(s.data) }
    }
}

// ============================== START ===========================================================

data class HomeData(val page: DashboardPage, val wordsets: WordsetsData?)

@Composable
fun HomeScreen(
    vm: LoadViewModel<HomeData>,
    onStartLesson: () -> Unit,
    onLogin: () -> Unit,
    onActivateChallenge: (Int) -> Unit = {},
) {
    Scaffold(
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onStartLesson,
                icon = { Icon(Icons.Rounded.PlayArrow, contentDescription = null) },
                text = { Text(stringResource(R.string.home_start_lesson)) },
            )
        },
        containerColor = Color.Transparent,
    ) { inner ->
        LoadScreen(vm, onLogin, Modifier.padding(inner)) { data ->
            val d = data.page.dashboard
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 96.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item {
                    Column(Modifier.widthIn(max = 720.dp)) {
                        Text(
                            d.currentGroup?.name.orEmpty(),
                            style = MaterialTheme.typography.headlineMedium,
                            modifier = Modifier.semantics { heading() },
                        )
                        Text(
                            stringResource(R.string.home_to_review, d.counts.toRemind),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                if (data.wordsets?.lessonLimitReached == true) item {
                    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.errorContainer) {
                        Text(
                            stringResource(R.string.home_limit_reached),
                            Modifier.padding(16.dp).fillMaxWidth(),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }
                item {
                    SectionCard(stringResource(R.string.home_counts_title), trailing = stringResource(R.string.home_total, d.counts.total)) {
                        CountsBar(d.counts)
                    }
                }
                item {
                    SectionCard(stringResource(R.string.home_week_title)) {
                        val w = d.activity.week
                        Text(
                            stringResource(R.string.home_week_summary, pluralStringResource(R.plurals.plural_lessons, w.lessons, w.lessons), w.points, pluralStringResource(R.plurals.plural_study_days, w.days, w.days)),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Spacer(Modifier.height(12.dp))
                        WeekGrid(w.weeks.flatten().filter { !it.future }.takeLast(14))
                    }
                }
                if (d.challenges.isNotEmpty()) {
                    item { Text(stringResource(R.string.home_challenges), style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() }) }
                    items(d.challenges, key = { it.id }) { ChallengeCard(it, onActivate = { onActivateChallenge(it.id) }) }
                }
            }
        }
    }
}

@Composable
private fun SectionCard(title: String, trailing: String? = null, content: @Composable () -> Unit) {
    Card(
        Modifier.fillMaxWidth().widthIn(max = 720.dp),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                if (trailing != null) Text(trailing, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun WeekGrid(days: List<DayCell>) {
    val names = stringArrayResource(R.array.weekday_short)
    // Pierwszy dzień może nie być poniedziałkiem – wyrównujemy do kolumn po dniu tygodnia z pola `title` (dd.MM.yyyy).
    val dows = days.map { runCatching { LocalDate.parse(it.title, java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy")).dayOfWeek.value - 1 }.getOrDefault(0) }
    val offset = dows.firstOrNull() ?: 0
    val cells: List<DayCell?> = List(offset) { null } + days
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth()) {
            names.forEach { Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        cells.chunked(7).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (i in 0 until 7) {
                    val c = row.getOrNull(i)
                    Box(Modifier.weight(1f).aspectRatio(1f), contentAlignment = Alignment.Center) { if (c != null) DayDot(c) }
                }
            }
        }
    }
}

@Composable
private fun DayDot(c: DayCell) {
    val active = c.lessons > 0
    val desc = stringResource(R.string.day_description, c.title, pluralStringResource(R.plurals.plural_lessons, c.lessons, c.lessons))
    Box(
        Modifier.fillMaxSize().clip(CircleShape)
            .background(if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest)
            .clearAndSetSemantics { contentDescription = desc },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (active) c.lessons.toString() else c.label,
            style = MaterialTheme.typography.labelMedium,
            color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
        )
    }
}

@Composable
private fun ChallengeCard(c: Challenge, onActivate: () -> Unit) {
    OutlinedCard(Modifier.fillMaxWidth().widthIn(max = 720.dp), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.EmojiEvents, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(32.dp))
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(c.title, style = MaterialTheme.typography.titleMedium)
                    Text(c.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    c.activeTo?.take(10)?.let { Text(stringResource(R.string.challenge_until, it), style = MaterialTheme.typography.labelSmall) }
                }
                Text(stringResource(R.string.challenge_prize, c.prize), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            }
            when (c.status) {
                "available" -> {
                    val label = stringResource(R.string.challenge_start_description, c.title)
                    FilledTonalButton(
                        onClick = onActivate,
                        modifier = Modifier.height(48.dp).semantics { contentDescription = label },
                    ) { Text(stringResource(R.string.challenge_start)) }
                }
                "in_progress" -> {
                    val done = c.progressValue ?: 0
                    val text = stringResource(R.string.challenge_in_progress, done, c.target)
                    Text(text, style = MaterialTheme.typography.labelLarge)
                    if (c.target > 0) androidx.compose.material3.LinearProgressIndicator(
                        progress = { (done.toFloat() / c.target).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clearAndSetSemantics { contentDescription = text },
                    )
                }
            }
        }
    }
}

// ============================== ZESTAWY ==========================================================

@Composable
fun WordsetsScreen(vm: LoadViewModel<WordsetsData>, onBrowse: (Int) -> Unit, onLearn: (Int) -> Unit, onLogin: () -> Unit) {
    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.wordsets_title)) }) },
        containerColor = Color.Transparent,
    ) { inner ->
        LoadScreen(vm, onLogin, Modifier.padding(inner)) { data ->
            if (data.wordsets.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(stringResource(R.string.wordsets_empty)) }
            } else LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(data.wordsets, key = { it.id }) { ws -> WordsetCard(ws, data.lessonLimitReached, { onBrowse(ws.id) }, { onLearn(ws.id) }) }
            }
        }
    }
}

@Composable
private fun WordsetCard(ws: Wordset, limitReached: Boolean, onBrowse: () -> Unit, onLearn: () -> Unit) {
    Card(
        Modifier.fillMaxWidth().widthIn(max = 720.dp),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(ws.name, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
            Text(
                stringResource(R.string.wordset_words, pluralStringResource(R.plurals.plural_words, ws.counts.total, ws.counts.total), ws.language),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            CountsBar(ws.counts)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = onBrowse, Modifier.weight(1f).heightIn48()) {
                    Icon(Icons.Rounded.AutoStories, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.wordset_browse))
                }
                FilledTonalButton(onClick = onLearn, enabled = !limitReached, modifier = Modifier.weight(1f).heightIn48()) {
                    Icon(Icons.Rounded.School, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.wordset_learn))
                }
            }
        }
    }
}

private fun Modifier.heightIn48() = this.then(Modifier.height(48.dp))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WordsetDetailScreen(vm: LoadViewModel<WordsetDetailPage>, onBack: () -> Unit, onLearn: (Int) -> Unit, onLogin: () -> Unit) {
    val scroll = TopAppBarDefaults.pinnedScrollBehavior()
    var query by rememberSaveable { mutableStateOf("") }
    val st by vm.state.collectAsStateWithLifecycle()
    val title = (st as? Load.Ok)?.data?.wordset?.wordset?.name.orEmpty()
    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 1) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) } },
                scrollBehavior = scroll,
            )
        },
    ) { inner ->
        LoadScreen(vm, onLogin, Modifier.padding(inner)) { page ->
            val data = page.wordset
            val filtered = remember(query, data.flashcards) {
                val q = query.trim()
                if (q.isEmpty()) data.flashcards else data.flashcards.filter { it.word.contains(q, true) || it.translation.contains(q, true) }
            }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = query, onValueChange = { query = it },
                            label = { Text(stringResource(R.string.wordset_search)) },
                            leadingIcon = { Icon(Icons.Rounded.Search, null) },
                            singleLine = true, modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp),
                        )
                        Button(onClick = { onLearn(data.wordset.id) }, enabled = !data.lessonLimitReached, modifier = Modifier.height(48.dp)) {
                            Icon(Icons.Rounded.School, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.wordset_learn))
                        }
                        Text(pluralStringResource(R.plurals.plural_flashcards, filtered.size, filtered.size), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (filtered.isEmpty()) item { Text(stringResource(R.string.wordset_no_results), Modifier.padding(top = 24.dp)) }
                items(filtered, key = { it.id }) { FlashcardRow(it) }
            }
        }
    }
}

@Composable
private fun FlashcardRow(card: Flashcard) {
    OutlinedCard(Modifier.fillMaxWidth().widthIn(max = 720.dp), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text(card.word, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(card.translation, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (card.contextHtml.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(htmlToAnnotated(card.contextHtml), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

// ============================== POSTĘPY ==========================================================

private const val WEEKS = 12

@Composable
fun ProgressScreen(vm: LoadViewModel<List<ProgressDay>>, today: LocalDate = LocalDate.now(), onLogin: () -> Unit) {
    Scaffold(topBar = { TopAppBar(title = { Text(stringResource(R.string.progress_title)) }) }, containerColor = Color.Transparent) { inner ->
        LoadScreen(vm, onLogin, Modifier.padding(inner)) { days ->
            val byDate = remember(days) { days.associateBy { runCatching { LocalDate.parse(it.date) }.getOrNull() } }
            val end = remember(days) { days.mapNotNull { runCatching { LocalDate.parse(it.date) }.getOrNull() }.maxOrNull() ?: today }
            val start = end.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks((WEEKS - 1).toLong())
            val shown = (0 until WEEKS * 7).map { start.plusDays(it.toLong()) }
            val totalLessons = shown.sumOf { byDate[it]?.lessons ?: 0 }
            val totalPoints = shown.sumOf { byDate[it]?.points ?: 0 }
            val streak = streakEnding(end, byDate)
            val names = stringArrayResource(R.array.weekday_short)
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                item {
                    Column(Modifier.widthIn(max = 720.dp)) {
                        Text(stringResource(R.string.progress_streak, pluralStringResource(R.plurals.plural_days, streak, streak)), style = MaterialTheme.typography.headlineMedium)
                        Text(stringResource(R.string.progress_totals, pluralStringResource(R.plurals.plural_lessons, totalLessons, totalLessons), totalPoints), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                item {
                    SectionCard(stringResource(R.string.progress_grid_title)) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(Modifier.fillMaxWidth()) {
                                names.forEach { Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall) }
                            }
                            shown.chunked(7).forEach { week ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    week.forEach { date -> Box(Modifier.weight(1f).aspectRatio(1f)) { if (!date.isAfter(end)) HeatCell(date, byDate[date]) } }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Seria: kolejne dni z lekcją do [end] włącznie; jeśli dziś jeszcze nic – liczymy od wczoraj. */
internal fun streakEnding(end: LocalDate, byDate: Map<LocalDate?, ProgressDay>): Int {
    var d = if ((byDate[end]?.lessons ?: 0) > 0) end else end.minusDays(1)
    var n = 0
    while ((byDate[d]?.lessons ?: 0) > 0) { n++; d = d.minusDays(1) }
    return n
}

@Composable
private fun HeatCell(date: LocalDate, day: ProgressDay?) {
    val lessons = day?.lessons ?: 0
    val cs = MaterialTheme.colorScheme
    val (bg, fg) = when {
        lessons >= 4 -> cs.primary to cs.onPrimary
        lessons >= 2 -> cs.primaryContainer to cs.onPrimaryContainer
        lessons == 1 -> cs.secondaryContainer to cs.onSecondaryContainer
        else -> cs.surfaceContainerHighest to cs.onSurfaceVariant
    }
    val desc = stringResource(R.string.progress_day_description, date.toString(), pluralStringResource(R.plurals.plural_lessons, lessons, lessons), day?.points ?: 0)
    Box(
        Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp)).background(bg).clearAndSetSemantics { contentDescription = desc },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            // Pierwszy dzień miesiąca podpisujemy skrótem miesiąca („1 lis”) w jednej linii, żeby komórka się mieściła.
            val dayLabel = if (date.dayOfMonth == 1)
                "1 " + date.month.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.forLanguageTag("pl-PL"))
            else date.dayOfMonth.toString()
            Text(dayLabel, style = MaterialTheme.typography.labelSmall, color = fg, maxLines = 1)
            // Liczba lekcji osobno (pogrubiona) – nie myli się z numerem dnia.
            if (lessons > 0) Text("×$lessons", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = fg)
        }
    }
}

// ============================== USTAWIENIA =======================================================

/** Stan przypomnienia o lekcji pokazywany w Ustawieniach. [blocked] = włączone, ale system blokuje powiadomienia. */
data class ReminderUi(val enabled: Boolean, val hour: Int, val minute: Int, val blocked: Boolean)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    account: String,
    group: String?,
    autoPlay: Boolean,
    onAutoPlay: (Boolean) -> Unit,
    reminder: ReminderUi,
    onReminderEnabled: (Boolean) -> Unit,
    onReminderTime: (hour: Int, minute: Int) -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onLogout: () -> Unit,
) {
    var confirm by rememberSaveable { mutableStateOf(false) }
    var pickTime by rememberSaveable { mutableStateOf(false) }
    Scaffold(topBar = { TopAppBar(title = { Text(stringResource(R.string.settings_title)) }) }, containerColor = Color.Transparent) { inner ->
        LazyColumn(Modifier.padding(inner).fillMaxSize(), contentPadding = PaddingValues(vertical = 8.dp)) {
            item {
                ListItem(
                    headlineContent = { Text(account) },
                    overlineContent = { Text(stringResource(R.string.settings_account)) },
                    supportingContent = group?.let { { Text(stringResource(R.string.home_group, it)) } },
                )
                HorizontalDivider()
            }
            item {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.settings_autoplay)) },
                    supportingContent = { Text(stringResource(R.string.settings_autoplay_desc)) },
                    trailingContent = { Switch(checked = autoPlay, onCheckedChange = null) },
                    modifier = Modifier.toggleableRow(autoPlay, onAutoPlay),
                )
                HorizontalDivider()
            }
            item {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.settings_reminder)) },
                    supportingContent = { Text(stringResource(R.string.settings_reminder_desc)) },
                    trailingContent = { Switch(checked = reminder.enabled, onCheckedChange = null) },
                    modifier = Modifier.toggleableRow(reminder.enabled, onReminderEnabled),
                )
            }
            if (reminder.enabled) item {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.settings_reminder_time)) },
                    trailingContent = { Text("%02d:%02d".format(reminder.hour, reminder.minute), style = MaterialTheme.typography.titleMedium) },
                    modifier = Modifier.clickable(role = Role.Button) { pickTime = true },
                )
            }
            if (reminder.enabled && reminder.blocked) item {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.settings_reminder_blocked), color = MaterialTheme.colorScheme.error) },
                    supportingContent = { TextButton(onClick = onOpenNotificationSettings) { Text(stringResource(R.string.settings_reminder_open_settings)) } },
                )
            }
            item { HorizontalDivider() }
            item {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.settings_about)) },
                    supportingContent = { Text(stringResource(R.string.settings_about_body)) },
                    overlineContent = { Text(stringResource(R.string.settings_version, BuildConfig.VERSION_NAME)) },
                )
            }
            item {
                OutlinedButton(
                    onClick = { confirm = true },
                    modifier = Modifier.padding(16.dp).height(48.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                ) { Text(stringResource(R.string.settings_logout), color = MaterialTheme.colorScheme.error) }
            }
        }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text(stringResource(R.string.logout_confirm_title)) },
        text = { Text(stringResource(R.string.logout_confirm_body)) },
        confirmButton = { TextButton(onClick = { confirm = false; onLogout() }) { Text(stringResource(R.string.settings_logout)) } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.cancel)) } },
    )
    if (pickTime) {
        val state = rememberTimePickerState(reminder.hour, reminder.minute, is24Hour = true)
        AlertDialog(
            onDismissRequest = { pickTime = false },
            title = { Text(stringResource(R.string.time_picker_title)) },
            text = { Column(Modifier.verticalScroll(rememberScrollState())) { TimePicker(state) } },
            confirmButton = { TextButton(onClick = { pickTime = false; onReminderTime(state.hour, state.minute) }) { Text(stringResource(R.string.ok)) } },
            dismissButton = { TextButton(onClick = { pickTime = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

private fun Modifier.toggleableRow(checked: Boolean, onChange: (Boolean) -> Unit): Modifier =
    this.then(Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onChange))
