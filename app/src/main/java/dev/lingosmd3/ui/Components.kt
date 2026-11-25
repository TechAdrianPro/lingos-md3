package dev.lingosmd3.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.border
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.fromHtml
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.lingosmd3.R
import dev.lingosmd3.data.Counts
import dev.lingosmd3.data.LingosException
import dev.lingosmd3.data.NetworkException
import dev.lingosmd3.data.NotAuthenticatedException
import dev.lingosmd3.data.ParseException

@Composable
fun LoadingState(modifier: Modifier = Modifier) {
    val label = stringResource(R.string.loading)
    Box(modifier.fillMaxSize().semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
    }
}

@Composable
fun ErrorState(error: LingosException, onRetry: () -> Unit, onLogin: () -> Unit, modifier: Modifier = Modifier) {
    val auth = error is NotAuthenticatedException
    val message = when (error) {
        is NotAuthenticatedException -> R.string.error_auth
        is NetworkException -> R.string.error_network
        is ParseException -> R.string.error_parse
        else -> R.string.error_server
    }
    Column(
        modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            if (error is NetworkException) Icons.Rounded.CloudOff else Icons.Rounded.ErrorOutline,
            contentDescription = null,
            modifier = Modifier.size(48.dp),
            tint = MaterialTheme.colorScheme.error,
        )
        Spacer(Modifier.height(16.dp))
        Text(stringResource(message), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        if (auth) Button(onClick = onLogin) { Text(stringResource(R.string.login_again)) }
        else Button(onClick = onRetry) { Text(stringResource(R.string.retry)) }
    }
}

private val borderBottomSpan = Regex("""<span[^>]*border-bottom[^>]*>(.*?)</span>""", RegexOption.DOT_MATCHES_ALL)

/** HTML z serwera (np. przykładowe zdania) → tekst z formatowaniem. Podkreślenia `border-bottom` zamieniamy na `<u>`. */
@Composable
fun htmlToAnnotated(html: String): AnnotatedString = remember(html) {
    AnnotatedString.fromHtml(html.replace(borderBottomSpan, "<u>$1</u>"))
}

/** Kolorowy pasek proporcji słówek + legenda (informacja nie jest przekazywana samym kolorem). */
@Composable
fun CountsBar(counts: Counts, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val segments = listOf(
        Triple(R.string.count_mastered, counts.mastered, cs.primary),
        Triple(R.string.count_known, counts.known, cs.secondary),
        Triple(R.string.count_learning, counts.learning, cs.tertiary),
        Triple(R.string.count_problematic, counts.problematic, cs.error),
        Triple(R.string.count_new, counts.new, cs.outlineVariant),
    )
    val labels = segments.map { stringResource(it.first) }
    val description = stringResource(
        R.string.counts_description,
        segments.indices.joinToString(", ") { "${labels[it]} ${segments[it].second}" },
    )
    Column(modifier) {
        val total = segments.sumOf { it.second }.coerceAtLeast(1)
        Row(
            Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(7.dp))
                .background(cs.surfaceVariant)
                .clearAndSetSemantics { contentDescription = description },
        ) {
            segments.forEach { (_, n, color) ->
                if (n > 0) Box(Modifier.weight(n.toFloat() / total).fillMaxSize().background(color))
            }
        }
        Spacer(Modifier.height(12.dp))
        segments.forEachIndexed { i, (_, n, color) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(12.dp).clip(CircleShape).background(color).border(1.dp, cs.outline, CircleShape))
                Spacer(Modifier.width(12.dp))
                Text(labels[i], Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text(n.toString(), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
