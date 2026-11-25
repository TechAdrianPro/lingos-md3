package dev.lingosmd3

import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.util.concurrent.ConcurrentLinkedQueue

/** Atrapa serwera Lingos: zamiast sieci odpowiada zanonimizowanymi, prawdziwymi odpowiedziami z assets. */
class FakeServer {
    private val ctx: Context get() = InstrumentationRegistry.getInstrumentation().context
    val answers = ConcurrentLinkedQueue<String>()
    val requests = ConcurrentLinkedQueue<String>()

    private fun asset(name: String) = ctx.assets.open(name).bufferedReader().use { it.readText() }

    private fun page(json: String): String {
        val esc = json.replace("&", "&amp;").replace("\"", "&quot;").replace("<", "&lt;").replace(">", "&gt;")
        return """<!doctype html><html><body><div id="app" data-props="$esc"></div></body></html>"""
    }

    private fun reply(req: Request, code: Int, body: String, type: String = "text/html") =
        Response.Builder().request(req).protocol(Protocol.HTTP_1_1).code(code).message("x")
            .body(body.toResponseBody(type.toMediaType())).build()

    fun client(): OkHttpClient = OkHttpClient.Builder().followRedirects(false).addInterceptor(Interceptor { chain ->
        val req = chain.request()
        val path = req.url.encodedPath
        requests += "${req.method} $path"
        when {
            path == "/student/dashboard" -> reply(req, 200, page(asset("dashboard.json")))
            path == "/student/wordsets" -> reply(req, 200, page(asset("wordsets.json")))
            path.startsWith("/student/wordsets/") -> reply(req, 200, page(asset("wordset_detail.json")))
            path == "/student/progress" -> reply(req, 200, page(asset("progress.json")))
            path.startsWith("/learning/start") -> reply(req, 200, page(asset("lesson_start.json")))
            path.startsWith("/learning/answer") -> reply(req, 200, asset(answers.poll() ?: error("brak odpowiedzi w kolejce")), "application/json")
            else -> reply(req, 404, "")
        }
    }).build()

    fun api() = dev.lingosmd3.data.LingosApi(client(), { null })
}
