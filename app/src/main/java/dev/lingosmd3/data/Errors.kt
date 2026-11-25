package dev.lingosmd3.data

/** Błędy warstwy danych – UI mapuje je na komunikaty. */
sealed class LingosException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** Brak (lub wygasła) sesja i nie udało się zalogować ponownie. */
class NotAuthenticatedException : LingosException("Brak sesji")

/** Serwer odesłał na /h/not-found: lekcja wygasła albo stan jest nieaktualny. */
class StaleLessonException : LingosException("Lekcja nieaktualna")

class NetworkException(cause: Throwable) : LingosException("Brak połączenia", cause)
class ServerException(val code: Int) : LingosException("Błąd serwera: $code")
class ParseException(detail: String) : LingosException("Nieoczekiwana odpowiedź: $detail")
