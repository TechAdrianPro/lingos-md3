package dev.lingosmd3.data

import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.Call
import okhttp3.Callback
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.jsoup.Jsoup
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Źródło danych logowania (do cichego ponownego zalogowania po wygaśnięciu sesji). */
fun interface CredentialsProvider {
    fun get(): Pair<String, String>?
}

/**
 * Nieoficjalny klient serwisu lingos.pl. Brak publicznego API: dane stron są w atrybucie
 * `data-props` elementu `#app`, a akcje to POST-y JSON (patrz API.md).
 *
 * Klient OkHttp MUSI mieć wyłączone podążanie za przekierowaniami – serwer sygnalizuje stany
 * przez `302` (`/h/login` = brak sesji, `/h/not-found` = lekcja nieaktualna).
 */
class LingosApi(
    private val client: OkHttpClient,
    private val credentials: CredentialsProvider,
    val baseUrl: HttpUrl = "https://lingos.pl".toHttpUrl(),
) {
    private val loginMutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    // ---- uwierzytelnianie ----------------------------------------------------------------

    /** @return true, gdy logowanie się powiodło. */
    suspend fun login(user: String, password: String): Boolean = loginMutex.withLock { loginLocked(user, password) }

    private suspend fun loginLocked(user: String, password: String): Boolean {
        val form = rawCall(get("/h/login")).use { resp ->
            if (resp.isRedirect) return !(resp.header("Location").orEmpty().contains("/h/login"))
            if (!resp.isSuccessful) throw ServerException(resp.code)
            Jsoup.parse(resp.body.string()).selectFirst("input[name=_csrf_token]")?.attr("value")
                ?: throw ParseException("brak tokenu CSRF")
        }
        val body = FormBody.Builder()
            .add("_username", user).add("_password", password).add("_csrf_token", form).build()
        val req = Request.Builder().url(baseUrl.resolve("/h/login")!!).post(body)
            .header("Referer", baseUrl.resolve("/h/login").toString()).build()
        return rawCall(req).use { resp ->
            resp.isRedirect && !resp.header("Location").orEmpty().contains("/h/login")
        }
    }

    private suspend fun relogin(): Boolean = loginMutex.withLock {
        val (u, p) = credentials.get() ?: return false
        loginLocked(u, p)
    }

    // ---- strony (data-props) ---------------------------------------------------------------

    suspend fun props(path: String): JsonObject = call(get(path)).use { resp ->
        if (!resp.isSuccessful) throw ServerException(resp.code)
        parseProps(resp.body.string())
    }

    suspend fun dashboard() = decode<DashboardPage>(props("/student/dashboard"))
    suspend fun wordsets() = decode<WordsetsPage>(props("/student/wordsets"))
    suspend fun wordset(id: Int) = decode<WordsetDetailPage>(props("/student/wordsets/$id"))
    suspend fun progress() = decode<ProgressPage>(props("/student/progress"))
    suspend fun settings() = decode<SettingsPage>(props("/student/settings"))

    private inline fun <reified T> decode(o: JsonObject): T = try {
        json.decodeFromJsonElement(kotlinx.serialization.serializer<T>(), o)
    } catch (e: kotlinx.serialization.SerializationException) {
        throw ParseException(e.message.orEmpty().take(120))
    }

    // ---- lekcja ------------------------------------------------------------------------------

    /** Rozpoczyna lub **wznawia** lekcję (serwer zwraca niedokończoną, jeśli taka istnieje). */
    suspend fun startLesson(groupId: Int, unitId: Int? = null): LessonStart {
        val url = baseUrl.newBuilder().addPathSegments("learning/start/0")
            .apply { unitId?.let { addQueryParameter("unitId", it.toString()) } }
            .addQueryParameter("groupId", groupId.toString()).build()
        return call(Request.Builder().url(url).build()).use { resp ->
            if (!resp.isSuccessful) throw ServerException(resp.code)
            LessonParser.parseStart(parseProps(resp.body.string()))
        }
    }

    /** Wysyła odpowiedź. `skip=true` = „pomiń” (serwer liczy to jak błąd). */
    suspend fun answer(lessonId: Long, identifier: Long, answer: String, skip: Boolean): AnswerResult {
        val payload = buildJsonObject {
            put("identifier", identifier); put("answer", answer); put("skip", skip)
        }.toString().toRequestBody(JSON)
        val req = Request.Builder().url(baseUrl.resolve("/learning/answer/$lessonId")!!).post(payload).build()
        return call(req).use { resp ->
            // Jak strona WWW: 404/409 = stan lekcji nieaktualny (np. inny identyfikator niż bieżący krok).
            if (resp.code == 404 || resp.code == 409) throw StaleLessonException()
            if (!resp.isSuccessful) throw ServerException(resp.code)
            val text = resp.body.string()
            val obj = runCatching { json.parseToJsonElement(text) as? JsonObject }.getOrNull()
                ?: throw StaleLessonException() // HTML zamiast JSON-a
            LessonParser.parseAnswer(obj)
        }
    }

    /**
     * Rozpoczyna wyzwanie (`POST /student/challenges/{id}`, bez body). Zmienia stan konta: `available` → `in_progress`.
     * Odpowiedź to pełny dashboard (ten sam kształt co `dashboard.dashboard`).
     */
    suspend fun activateChallenge(id: Int): Dashboard {
        val req = Request.Builder().url(baseUrl.resolve("/student/challenges/$id")!!)
            .post(ByteArray(0).toRequestBody()).build()
        return call(req).use { resp ->
            if (!resp.isSuccessful) throw ServerException(resp.code)
            val obj = runCatching { json.parseToJsonElement(resp.body.string()) as? JsonObject }.getOrNull()
                ?: throw ParseException("odpowiedź wyzwania nie jest JSON-em")
            decode<Dashboard>(obj)
        }
    }

    // ---- infrastruktura ------------------------------------------------------------------------

    private fun get(path: String) = Request.Builder().url(baseUrl.resolve(path)!!).build()

    /** Wywołanie z obsługą sesji: `302 → /h/login` = ciche logowanie i ponowienie; `→ /h/not-found` = lekcja nieaktualna. */
    private suspend fun call(req: Request, canRelogin: Boolean = true): Response {
        val resp = rawCall(req)
        if (resp.isRedirect) {
            val loc = resp.header("Location").orEmpty()
            resp.close()
            when {
                loc.contains("/h/login") ->
                    if (canRelogin && relogin()) return call(req, canRelogin = false) else throw NotAuthenticatedException()
                loc.contains("/h/not-found") -> throw StaleLessonException()
                else -> throw ParseException("nieoczekiwane przekierowanie: $loc")
            }
        }
        return resp
    }

    private suspend fun rawCall(req: Request): Response = suspendCancellableCoroutine { cont ->
        val call = client.newCall(req)
        cont.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (!cont.isCancelled) cont.resumeWithException(NetworkException(e))
            }
            override fun onResponse(call: Call, response: Response) = resumeSafely(cont, response)
        })
    }

    private fun resumeSafely(cont: CancellableContinuation<Response>, response: Response) {
        if (cont.isCancelled) response.close() else cont.resume(response)
    }

    companion object {
        private val JSON = "application/json".toMediaType()

        fun newClient(cookieJar: okhttp3.CookieJar): OkHttpClient = OkHttpClient.Builder()
            .cookieJar(cookieJar)
            .followRedirects(false)
            .followSslRedirects(false)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .callTimeout(30, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                chain.proceed(chain.request().newBuilder().header("User-Agent", USER_AGENT).build())
            }
            .build()

        const val USER_AGENT = "LingosMD3/0.1 (nieoficjalny klient; Android)"

        /** Wyciąga JSON z `<div id="app" data-props="…">`. */
        fun parseProps(html: String): JsonObject {
            val raw = Jsoup.parse(html).selectFirst("#app[data-props]")?.attr("data-props")
                ?: throw ParseException("brak data-props")
            return runCatching { Json.parseToJsonElement(raw) as JsonObject }
                .getOrElse { throw ParseException("zły JSON w data-props") }
        }
    }
}
