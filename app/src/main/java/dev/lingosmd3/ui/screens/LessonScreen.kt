package dev.lingosmd3.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.lingosmd3.R
import dev.lingosmd3.data.ExerciseStep
import dev.lingosmd3.data.Feedback
import dev.lingosmd3.data.FlashcardExercise
import dev.lingosmd3.data.NewWordExercise
import dev.lingosmd3.data.NetworkException
import dev.lingosmd3.data.NotAuthenticatedException
import dev.lingosmd3.data.ServerException
import dev.lingosmd3.ui.ErrorState
import dev.lingosmd3.ui.LessonState
import dev.lingosmd3.ui.LessonViewModel
import dev.lingosmd3.ui.LoadingState
import dev.lingosmd3.ui.Notice
import dev.lingosmd3.ui.htmlToAnnotated

@Composable
fun LessonScreen(
    vm: LessonViewModel,
    onExit: () -> Unit,
    onLogin: () -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    val state by vm.state.collectAsStateWithLifecycle()
    var confirmLeave by rememberSaveable { mutableStateOf(false) }
    val active = state as? LessonState.Active
    BackHandler(enabled = active != null) { confirmLeave = true }

    Scaffold(
        topBar = {
            val progress = active?.step?.progress
            LessonTopBar(progress?.current ?: 0, progress?.total ?: 0, showProgress = active != null) {
                if (active != null) confirmLeave = true else onExit()
            }
        },
    ) { inner ->
        Box(Modifier.padding(inner).fillMaxSize()) {
            when (val s = state) {
                LessonState.Loading -> LoadingState()
                is LessonState.Active -> ActiveContent(s, vm)
                is LessonState.Finished -> FinishedContent(s, onNext = vm::start, onHome = onExit)
                is LessonState.Denied -> MessageContent(
                    title = stringResource(deniedMessage(s.reason)),
                    body = null,
                    primary = stringResource(R.string.lesson_back_home) to onExit,
                )
                LessonState.Stale -> MessageContent(
                    stringResource(R.string.lesson_stale_title), stringResource(R.string.lesson_stale_body),
                    primary = stringResource(R.string.lesson_restart) to vm::start,
                    secondary = stringResource(R.string.lesson_back_home) to onExit,
                )
                is LessonState.Unsupported -> MessageContent(
                    stringResource(R.string.lesson_unsupported_title), stringResource(R.string.lesson_unsupported_body),
                    primary = (stringResource(R.string.open_in_browser) to { s.openUrl?.let(onOpenUrl) ?: onExit() }),
                    secondary = stringResource(R.string.lesson_back_home) to onExit,
                )
                LessonState.NeedLogin -> ErrorState(NotAuthenticatedException(), onRetry = vm::start, onLogin = onLogin)
                is LessonState.Failed -> ErrorState(
                    if (s.notice == Notice.NETWORK) NetworkException(java.io.IOException()) else ServerException(500),
                    onRetry = vm::start, onLogin = onLogin,
                )
            }
        }
    }

    if (confirmLeave) AlertDialog(
        onDismissRequest = { confirmLeave = false },
        title = { Text(stringResource(R.string.lesson_leave_title)) },
        text = { Text(stringResource(R.string.lesson_leave_body)) },
        confirmButton = { TextButton(onClick = { confirmLeave = false; onExit() }) { Text(stringResource(R.string.lesson_leave_confirm)) } },
        dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text(stringResource(R.string.lesson_stay)) } },
    )
}

private fun deniedMessage(reason: String): Int = when (reason) {
    "no-premium-access" -> R.string.denied_no_premium_access
    "incorrect-group-selected" -> R.string.denied_incorrect_group_selected
    "no-group-available" -> R.string.denied_no_group_available
    "no-wordset-access" -> R.string.denied_no_wordset_access
    "not-enough-words" -> R.string.denied_not_enough_words
    "limit-exceeded" -> R.string.denied_limit_exceeded
    else -> R.string.denied_generic
}

@Composable
private fun LessonTopBar(current: Int, total: Int, showProgress: Boolean, onClose: () -> Unit) {
    val target = if (total <= 0) 0f else (current.toFloat() / total).coerceIn(0f, 1f)
    val fraction by animateFloatAsState(target, label = "progress")
    val desc = stringResource(R.string.lesson_progress, current.coerceAtMost(total.coerceAtLeast(current)), total)
    Row(
        // Aplikacja jest edge-to-edge: własny pasek musi sam odsunąć się od paska stanu (Scaffold robi to tylko dla TopAppBar).
        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onClose, Modifier.size(48.dp)) { Icon(Icons.Rounded.Close, stringResource(R.string.lesson_close)) }
        if (showProgress) {
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier.weight(1f).height(10.dp)
                    .semantics { contentDescription = desc; progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f) },
                strokeCap = androidx.compose.ui.graphics.StrokeCap.Round,
            )
            Text("$current/$total", Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.labelLarge)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActiveContent(a: LessonState.Active, vm: LessonViewModel) {
    val exercise = (a.step as? ExerciseStep)?.exercise
    val feedback = a.feedback
    val checkFocus = remember { FocusRequester() }
    val nextFocus = remember { FocusRequester() }

    // „Runda” zmienia się dopiero po „Dalej” – podczas wyniku pole zachowuje wpisaną odpowiedź (do porównania z poprawną).
    val round = a.stats.attempts - if (feedback != null) 1 else 0
    var field by rememberSaveable(exercise?.identifier, round, stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(""))
    }
    LaunchedEffect(exercise?.identifier, round, feedback == null) {
        if (feedback == null && exercise is FlashcardExercise) runCatching { checkFocus.requestFocus() }
    }
    LaunchedEffect(feedback, exercise?.identifier) {
        if (feedback != null || exercise is NewWordExercise) runCatching { nextFocus.requestFocus() }
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        AnimatedContent(
            targetState = LessonCardKey(exercise, round),
            modifier = Modifier.weight(1f),
            transitionSpec = { (slideInHorizontally { it / 4 } + fadeIn()) togetherWith (slideOutHorizontally { -it / 4 } + fadeOut()) },
            label = "exercise",
        ) { key ->
            val shown = key.exercise
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(Modifier.widthIn(max = 640.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    when (shown) {
                        is FlashcardExercise -> {
                            Text(stringResource(R.string.lesson_translate), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            Text(shown.main, style = MaterialTheme.typography.headlineLarge, modifier = Modifier.semantics { heading() })
                            if (shown.additional.isNotBlank()) Text(shown.additional, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            OutlinedTextField(
                                value = field,
                                onValueChange = { field = it },
                                label = { Text(stringResource(R.string.lesson_answer_label)) },
                                singleLine = true,
                                readOnly = feedback != null || a.submitting,
                                modifier = Modifier.fillMaxWidth().focusRequester(checkFocus),
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { if (field.text.isNotBlank() && feedback == null) vm.submit(field.text.trim()) }),
                            )
                            if (shown.specialCharacters.isNotEmpty() && feedback == null) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    shown.specialCharacters.forEach { ch ->
                                        val label = stringResource(R.string.lesson_insert_char, ch)
                                        AssistChip(
                                            onClick = { field = insertAtCursor(field, ch) },
                                            label = { Text(ch, style = MaterialTheme.typography.titleMedium) },
                                            modifier = Modifier.heightIn48().semantics { contentDescription = label },
                                        )
                                    }
                                }
                            }
                        }
                        is NewWordExercise -> NewWordCard(shown)
                        else -> Unit
                    }
                }
            }
        }

        a.notice?.let { NoticeBar(it, onDismiss = vm::dismissNotice) }

        when {
            feedback != null -> FeedbackPanel(
                feedback = feedback,
                again = (a.nextStep as? ExerciseStep)?.exercise?.identifier == exercise?.identifier,
                onNext = vm::continueAfterFeedback,
                onAudio = vm::replayAudio,
                focus = nextFocus,
            )
            exercise is FlashcardExercise -> Surface(tonalElevation = 2.dp) {
                Row(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = vm::skip, enabled = !a.submitting, modifier = Modifier.height(48.dp)) { Text(stringResource(R.string.lesson_skip)) }
                    Button(
                        onClick = { vm.submit(field.text.trim()) },
                        enabled = field.text.isNotBlank() && !a.submitting,
                        modifier = Modifier.height(48.dp).widthIn(min = 140.dp),
                    ) {
                        if (a.submitting) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        else Text(stringResource(R.string.lesson_check))
                    }
                }
            }
            exercise is NewWordExercise -> Surface(tonalElevation = 2.dp) {
                Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp), contentAlignment = Alignment.Center) {
                    Button(
                        onClick = vm::acknowledgeNewWord, enabled = !a.submitting,
                        modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth().height(52.dp).focusRequester(nextFocus),
                    ) { Text(stringResource(R.string.lesson_next)) }
                }
            }
        }
    }
}

private data class LessonCardKey(val exercise: dev.lingosmd3.data.Exercise?, val attempts: Int)

private fun Modifier.heightIn48() = this.then(Modifier.height(48.dp))

private fun insertAtCursor(v: TextFieldValue, ch: String): TextFieldValue {
    val s = v.selection.min.coerceAtLeast(0)
    val e = v.selection.max.coerceAtLeast(0)
    val text = v.text.replaceRange(s, e, ch)
    return TextFieldValue(text, TextRange(s + ch.length))
}

@Composable
private fun NewWordCard(ex: NewWordExercise) {
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
    ) {
        Column(Modifier.padding(24.dp).animateContentSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // Para kolorów kontener/„on” gwarantuje kontrast niezależnie od palety dynamicznej.
                Icon(Icons.Rounded.AutoAwesome, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                Text(stringResource(R.string.lesson_new_word).uppercase(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSecondaryContainer)
            }
            Text(ex.word, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })
            Text(ex.translation, style = MaterialTheme.typography.headlineSmall)
            if (ex.contextHtml.isNotBlank()) Text(htmlToAnnotated(ex.contextHtml), style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun NoticeBar(notice: Notice, onDismiss: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Assertive }) {
        Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(if (notice == Notice.NETWORK) R.string.notice_network else R.string.notice_server),
                Modifier.weight(1f), color = MaterialTheme.colorScheme.onErrorContainer,
            )
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.dismiss), color = MaterialTheme.colorScheme.onErrorContainer) }
        }
    }
}

@Composable
private fun FeedbackPanel(feedback: Feedback, again: Boolean, onNext: () -> Unit, onAudio: () -> Unit, focus: FocusRequester) {
    val ok = feedback.isCorrect
    val container = if (ok) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer
    val onContainer = if (ok) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer
    Surface(color = container, contentColor = onContainer, shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(24.dp).semantics { liveRegion = LiveRegionMode.Polite },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 640.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    // Ikona + tekst: wynik nie jest przekazywany samym kolorem.
                    Icon(if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.Cancel, contentDescription = null, Modifier.size(28.dp))
                    Text(
                        stringResource(if (ok) R.string.lesson_correct else R.string.lesson_wrong),
                        Modifier.weight(1f), style = MaterialTheme.typography.titleLarge,
                    )
                    if (feedback.audioUrl.isNotBlank()) IconButton(onClick = onAudio, Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.VolumeUp, stringResource(R.string.lesson_play_audio))
                    }
                }
                Text(
                    if (ok) feedback.correct else stringResource(R.string.lesson_correct_is, feedback.correct),
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                )
                if (feedback.additionalAnswers.isNotEmpty())
                    Text(stringResource(R.string.lesson_also_accepted, feedback.additionalAnswers.joinToString(", ")), style = MaterialTheme.typography.bodyMedium)
                if (feedback.sentence.isNotBlank()) Text(htmlToAnnotated(feedback.sentence), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = onNext,
                    modifier = Modifier.fillMaxWidth().height(52.dp).focusRequester(focus),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        contentColor = if (ok) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onError,
                    ),
                ) { Text(stringResource(if (again && !ok) R.string.lesson_retry else R.string.lesson_next)) }
            }
        }
    }
}

@Composable
private fun FinishedContent(s: LessonState.Finished, onNext: () -> Unit, onHome: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Rounded.CheckCircle, null, Modifier.size(72.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(16.dp))
        Text(
            stringResource(R.string.lesson_finished_title), style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center, modifier = Modifier.semantics { heading(); liveRegion = LiveRegionMode.Polite },
        )
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.lesson_finished_stats, s.stats.correct, s.stats.wrong), style = MaterialTheme.typography.bodyLarge)
        Text(stringResource(R.string.lesson_finished_accuracy, s.stats.accuracy), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(32.dp))
        Button(onClick = onNext, Modifier.widthIn(min = 240.dp).height(52.dp)) { Text(stringResource(R.string.lesson_next_lesson)) }
        TextButton(onClick = onHome, Modifier.height(48.dp)) { Text(stringResource(R.string.lesson_back_home)) }
    }
}

@Composable
private fun MessageContent(
    title: String, body: String?,
    primary: Pair<String, () -> Unit>,
    secondary: Pair<String, () -> Unit>? = null,
) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
        if (body != null) { Spacer(Modifier.height(8.dp)); Text(body, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        Spacer(Modifier.height(24.dp))
        Button(onClick = primary.second, Modifier.height(48.dp)) { Text(primary.first) }
        secondary?.let { TextButton(onClick = it.second, Modifier.height(48.dp)) { Text(it.first) } }
    }
}

