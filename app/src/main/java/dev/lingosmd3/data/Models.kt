package dev.lingosmd3.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

@Serializable
data class Counts(
    val new: Int = 0,
    val problematic: Int = 0,
    val learning: Int = 0,
    val known: Int = 0,
    val mastered: Int = 0,
    val reminded: Int = 0,
    val toRemind: Int = 0,
    val total: Int = 0,
)

@Serializable data class GroupRef(val id: Int, val name: String)

@Serializable
data class DayCell(
    val label: String = "",
    val title: String = "",
    val lessons: Int = 0,
    val future: Boolean = false,
)

@Serializable
data class WeekActivity(
    val lessons: Int = 0,
    val points: Int = 0,
    val days: Int = 0,
    val weeks: List<List<DayCell>> = emptyList(),
)

@Serializable data class Activity(val week: WeekActivity = WeekActivity())

@Serializable
data class Challenge(
    val id: Int,
    val kind: String = "",
    val title: String = "",
    val description: String = "",
    val prize: Int = 0,
    val target: Int = 0,
    val activeTo: String? = null,
    val status: String = "",
    /** `null` dla `available`, liczba (np. 0) dla `in_progress` – trzymamy surowo, żeby nieznany kształt nie psuł całego dashboardu. */
    val progress: JsonElement? = null,
    val finishedAt: String? = null,
) {
    val progressValue: Int? get() = (progress as? JsonPrimitive)?.intOrNull
}

@Serializable
data class Dashboard(
    val currentGroup: GroupRef? = null,
    val groups: List<GroupRef> = emptyList(),
    val counts: Counts = Counts(),
    val activity: Activity = Activity(),
    val challenges: List<Challenge> = emptyList(),
)

@Serializable
data class UserInfo(val name: String = "", val avatar: String? = null, val premium: Boolean = false)

@Serializable
data class DashboardPage(val user: UserInfo = UserInfo(), val dashboard: Dashboard = Dashboard())

@Serializable
data class Wordset(
    val id: Int,
    val name: String,
    val language: String = "",
    val counts: Counts = Counts(),
)

@Serializable
data class WordsetsData(
    val currentGroup: GroupRef? = null,
    val wordsets: List<Wordset> = emptyList(),
    val lessonLimitReached: Boolean = false,
)

@Serializable data class WordsetsPage(val wordsets: WordsetsData = WordsetsData())

@Serializable
data class Flashcard(
    val id: Int,
    val word: String,
    val translation: String,
    val contextHtml: String = "",
)

@Serializable
data class WordsetDetailData(
    val group: GroupRef? = null,
    val wordset: Wordset,
    val flashcards: List<Flashcard> = emptyList(),
    val lessonLimitReached: Boolean = false,
)

@Serializable data class WordsetDetailPage(val wordset: WordsetDetailData)

@Serializable
data class ProgressDay(val date: String, val lessons: Int = 0, val points: Int = 0)

@Serializable
data class ProgressData(
    val currentGroup: GroupRef? = null,
    val today: String = "",
    val days: List<ProgressDay> = emptyList(),
)

@Serializable data class ProgressPage(val progress: ProgressData = ProgressData())

@Serializable
data class SettingsData(
    val login: String = "",
    val email: String = "",
    val emailTutorial: Boolean = false,
    val emailUpdates: Boolean = false,
)

@Serializable data class SettingsPage(val settings: SettingsData = SettingsData())
