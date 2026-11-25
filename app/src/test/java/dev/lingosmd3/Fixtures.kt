package dev.lingosmd3

import okhttp3.mockwebserver.MockResponse

/** Fixtury = zanonimizowane, prawdziwe odpowiedzi serwera Lingos (src/test/resources). */
object Fixtures {
    fun text(name: String): String = javaClass.classLoader!!.getResource(name)!!.readText()

    /** Strona w stylu Lingos: JSON w `data-props` (z escapowaniem HTML). */
    fun page(json: String): String {
        val esc = json.replace("&", "&amp;").replace("\"", "&quot;").replace("<", "&lt;").replace(">", "&gt;")
        return """<!doctype html><html><head><title>x</title></head><body><div id="app" data-props="$esc"></div></body></html>"""
    }

    fun pageResponse(name: String) = MockResponse().setResponseCode(200).setBody(page(text(name)))
    fun jsonResponse(name: String) = MockResponse().setResponseCode(200).addHeader("Content-Type", "application/json").setBody(text(name))
    fun redirect(location: String) = MockResponse().setResponseCode(302).addHeader("Location", location)

    fun loginPage(token: String = "TOKEN123") = MockResponse().setResponseCode(200).addHeader("Set-Cookie", "PHPSESSID=sess1; path=/; HttpOnly")
        .setBody("""<form action="/h/login" method="post"><input type="hidden" name="_csrf_token" value="$token"><input name="_username"><input name="_password"></form>""")

    fun loginOk() = redirect("/app/start").addHeader("Set-Cookie", "REMEMBERME=rm1; path=/; HttpOnly; Max-Age=2592000")
    fun loginBad() = redirect("/h/login")
}
