# Lingos MD3 (nieoficjalny klient)

Natywna aplikacja Android (Kotlin, Jetpack Compose, Material 3) do robienia lekcji w Lingos (lingos.pl).
Nie jest powiązana z Lingos – korzysta z tych samych endpointów co strona WWW (patrz `API.md`) i może przestać działać po zmianach serwisu.

## Funkcje
Logowanie (hasło szyfrowane AES-GCM kluczem z Android Keystore, ciche ponowne logowanie po wygaśnięciu sesji) · ekran startowy (statystyki słówek, aktywność, wyzwania)
· zestawy i przeglądanie fiszek z wyszukiwarką · pełna lekcja (fiszki, slajdy „Nowe słowo”, znaki ä ö ü ß, wymowa, wynik z ikoną i tekstem) · postępy (siatka 12 tygodni, seria dni)
· kolory dynamiczne, ciemny motyw, adaptacyjna nawigacja (pasek/szyna), obsługa klawiatury (Enter) i TalkBack.

## Budowanie
Wymagane: JDK 17+ i Android SDK 36 (`local.properties` → `sdk.dir`).
```
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```
Test na żywo: `LINGOS_LIVE=1 LINGOS_USER=… LINGOS_PASS=… ./gradlew :app:testDebugUnitTest` (nie wysyła odpowiedzi).

## Ograniczenia
Tryb premium, zmiana zestawu w trakcie lekcji i wybór poziomu otwierają się w przeglądarce. Aktywacja wyzwań i ustawienia konta nie są zaimplementowane.
Biblioteki przypięte do wydań zgodnych z compileSdk 36 / AGP 8.13 (najnowsze AndroidX wymaga SDK 37 i AGP 9.1+).
