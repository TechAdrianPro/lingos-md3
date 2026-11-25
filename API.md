# Lingos – API dla natywnego klienta (stan: 2026-11-24)

Odtworzone z bundli `student-vzVM7J-4.js` i `learning-DuFFLV7V.js` (schematy Zod)
oraz z żywych odpowiedzi serwera. Backend: Symfony (PHP) za Cloudflare. Brak publicznego API —
dane stron siedzą w atrybucie `data-props` elementu `<div id="app">` (HTML-escaped JSON),
akcje to `fetch` z JSON. Hashe bundli zmieniają się przy każdym deployu.

Wspólne: wszystko na `https://lingos.pl`, autoryzacja ciasteczkami, nagłówek `User-Agent` przeglądarki.

## 1. Logowanie (form POST, bez reCAPTCHA)

1. `GET /h/login` → z HTML wyciągnij `input[name=_csrf_token]@value`. Zapisz cookie `PHPSESSID`.
2. `POST /h/login` (`application/x-www-form-urlencoded`), `Referer: https://lingos.pl/h/login`
   - `_username` (email/login), `_password`, `_csrf_token`
   - Sukces: `302 → /app/start` (→ `/student/dashboard`), ustawia `PHPSESSID` + `REMEMBERME` (długotrwałe).
   - Błąd: `302 → /h/login`.
3. Wylogowanie: `GET /h/logout`.

Sesja wygasła ⇔ GET strony ucznia przekierowuje na `/h/login` → zaloguj ponownie (trzymaj dane w EncryptedSharedPreferences/Keystore) albo polegaj na `REMEMBERME`.

## 2. Dane stron (GET → HTML → `data-props`)

Parsowanie: `<div id="app" data-props="…">` → HTML-unescape → JSON.

| Strona | `page` | Najważniejsze pola |
|---|---|---|
| `GET /student/dashboard` | `dashboard` | `user{name,avatar,premium}`, `dashboard.currentGroup{id,name}`, `groups[]`, `counts{new,problematic,learning,known,mastered,reminded,toRemind,total}`, `activity.week{lessons,points,days,weeks[][]{label,title,lessons,future}}`, `challenges[]{id,kind,title,description,prize,target,activeTo,status,progress,finishedAt}`, `tests[]` |
| `GET /student/wordsets` | `wordsets` | `wordsets.currentGroup`, `wordsets.wordsets[]{id,name,language,counts{…}}`, `lessonLimitReached` |
| `GET /student/wordsets/{id}`, `/student/progress`, `/student/premium`, `/student/premium/units/{id}`, `/student/notifications`, `/student/settings`, `/student/help` | – | niezbadane szczegółowo (ten sam mechanizm `data-props`) |

## 3. Sesja nauki (rdzeń)

### Start
`GET /learning/start/0?groupId={groupId}` – lekcja z całej grupy
`GET /learning/start/0?unitId={wordsetId}&groupId={groupId}` – lekcja z konkretnego zestawu

Zwraca HTML; `data-props` ma typ `LessonStart` (unia po `status`):

```ts
type LessonStart =
  | { status: "ok"; lessonId: number; leaveUrl: string; step: Step;
      premium?: { answerUrl: string; nextUrl: string } }        // tryb premium – patrz niżej
  | { status: "browse"; leaveUrl: string; cards: { word: string; translation: string }[] }
  | { status: "error"; ctaUrl: string;
      reason: "no-premium-access" | "incorrect-group-selected" | "no-group-available"
            | "no-wordset-access" | "not-enough-words" | "limit-exceeded" };
```

Przykład (żywy): `{"status":"ok","lessonId":17837639,"leaveUrl":"/learning/leave/dashboard","step":{"state":"exercise","progress":{"current":0,"total":20},"exercise":{"type":"flashcard","identifier":340104505,"main":"naleśnik","additional":"","specialCharacterList":["ä","ö","ü","ß"]}}}`

### Odpowiedź
`POST /learning/answer/{lessonId}`, `Content-Type: application/json`

```json
{ "identifier": 340104505, "answer": "der Pfannkuchen", "skip": false }
```
- `flashcard`: `answer` = wpisany tekst, `skip:false` (przycisk „Pomiń” → `answer:"", skip:true`).
- `new_teacher` / `new_premium` (prezentacja nowego słowa): `answer:"", skip:false` („Dalej”); `new_premium` ma też „Pomiń” → `skip:true`.

Odpowiedź `200`:
```ts
{ step: Step; feedback: Feedback | null }
```
Błędy: `404`/`409` = stan lekcji nieaktualny → przeładuj start; inne = błąd serwera.

### Typy

```ts
type Progress = { current: number; total: number };

type Exercise =
  | { type: "flashcard"; identifier: number; main: string; additional: string;
      specialCharacterList: string[]; isPremium?: boolean }
  | { type: "new_teacher" | "new_premium"; identifier: number; word: string;
      translation: string; context: string /* HTML! */ };

type Step =
  | { state: "exercise"; progress: Progress; exercise: Exercise }
  | { state: "finished"; progress: Progress; url: string }
  | { state: "change_wordset"; progress: Progress; continueUrl: string;
      options: { id: number; name: string; url: string }[] }
  | { state: "select_level"; progress: Progress };

type Feedback = {
  result: number;            // > 0 = poprawnie
  correct: string;           // poprawna odpowiedź
  additionalAnswers: string[];
  audioUrl: string;          // wymowa – odtwarzaj po odpowiedzi
  sentence: string;          // przykładowe zdanie
};
```

### Slajd „Nowe słowo” (`new_teacher` / `new_premium`)
Prezentacja, nie pytanie. Web renderuje (komponent `Y` w `learning-*.js`):
1. nagłówek z ikoną ✨ i tekstem **„NOWE SŁOWO”** (kolor marki),
2. `word` – duży, pogrubiony (słówko po niemiecku),
3. `translation` – duży, zwykły (po polsku),
4. `context` – **HTML** (zdanie przykładowe; web podmienia `border-bottom: 1px solid black;` → `currentColor`, żeby podkreślenie działało w dark mode). W apce: `AnnotatedString.fromHtml` / `HtmlCompat`.

Przyciski: `new_teacher` → tylko **„Dalej [Enter]”**; `new_premium` → **„Pomiń [Spacja]”** + „Dalej”.
„Dalej” = `{identifier, answer:"", skip:false}`, „Pomiń” = `{identifier, answer:"", skip:true}`.
Serwer zwraca wtedy `feedback: null` → web **od razu** pokazuje następny `step` (bez ekranu wyniku).

Przepływ UI (jak w webie): `exercise` → POST → pokaż `feedback` (zielony/czerwony, audio) →
„Dalej” → wyświetl zwrócony `step` (już jest w odpowiedzi, bez kolejnego requestu) → … → `finished`.

Wyjście z lekcji: `GET {leaveUrl}` (np. `/learning/leave/dashboard`).

### Tryb premium (gdy `premium` w starcie)
- `POST {premium.answerUrl}` body `{ lessonId, identifier, answer, skip }` → `{ answer: string, feedback: Feedback, progress: Progress }`
- `GET {premium.nextUrl}` (`cache: no-store`) → `{ step: Step }`

## 4. Pozostałe akcje JSON (panel ucznia) – kształty z kodu strony, część potwierdzona na żywo

| Metoda + ścieżka | Body | Odpowiedź | Status |
|---|---|---|---|
| `POST /student/settings/emails` | `{"emailTutorial":bool,"emailUpdates":bool}` | nowy obiekt ustawień e-mail (te same pola) | ✅ **na żywo** (wartości bez zmian, `200 application/json`) |
| `POST /student/context` | bieżący/wybrany kontekst `{"kind":"group","id":36720}` (poziomy: `contexts.levels`) | pełny dashboard (jak `/student/dashboard` + `streak`, `sessionDoneToday`, `lessonLimitReached`, `finished`) | ✅ **na żywo** (ten sam kontekst) |
| `POST /student/challenges/{id}` | brak (puste body) | pełny dashboard; wyzwanie: `status` `available` → `in_progress`, `progress` `null` → `0` | ✅ **na żywo** (wyzwanie 215 „Wytrwałość I”, za zgodą użytkownika; zmiana trwała) |
| `POST /student/settings/password` | `{"currentPassword":…,"newPassword":…}` (8–250 znaków) | `{"status":"changed"|…}` | ⚠️ tylko z kodu – nie wykonano |
| `POST /student/reports` | `{"email":…(≤250, z „@”),"name":…(1–250),"role":…}` | `{"status":"added","recipient":{id,email,name,role,confirmed}}` | ⚠️ tylko z kodu – nie wykonano |
| `DELETE /student/reports/{id}` | – | – | ⚠️ tylko z kodu – nie wykonano |
| `POST /student/tests/{id}/answers` | `{"answers":…}` (`409` obsługiwany osobno) | – | ⚠️ tylko z kodu (konto bez testów) |
| `POST /student/settings/avatar` (multipart `file`) / `DELETE` | | | ⚠️ tylko z kodu – nie wykonano |

**Uwaga:** `/student/reports` to **odbiorcy raportów postępów** (np. rodzic/nauczyciel, lista `recipients` na `/student/progress`), a nie zgłoszenia błędów w słówkach (wcześniejszy opis był błędny).

## Zweryfikowane na żywo (2026-11-24/25, 3 lekcje, ok. 60 odpowiedzi)

**Odpowiedzi i sprawdzanie**
- `POST /learning/answer/{id}` działa z samym cookie – bez CSRF i dodatkowych nagłówków.
- Błędna odpowiedź: `feedback.result = 0`, `correct` = wzorzec; **to samo ćwiczenie zostaje** (ten sam `identifier`, postęp bez zmian) – trzeba odpowiedzieć ponownie. Odpowiedź poprawna: `result = 1`, następny `step`.
- `skip:true` na fiszce = błąd (`result 0`, pokazuje poprawną odpowiedź, ćwiczenie zostaje).
- Porównanie: **wielkość liter ignorowana** (`die butter` ✔), **końcowa kropka w zdaniu opcjonalna**, **rodzajnik wymagany** (`Butter` ✘), **umlauty wymagane** (`Doener`, `Doner` ✘), **szyk zdania wymagany** (`Lieber esse ich…` ✘ vs `Ich esse lieber…` ✔). `additionalAnswers` zawsze puste w próbie.
- Wzorce serwera bywają nietypowe (`der Apfelmus`, `der Schnitzel`, `die Eierpfannkuchen`) → w apce **zawsze pokazuj `feedback.correct`**, nie własną wiedzę.
- Błędy obniżają statystykę: słówka z błędem trafiają do `counts.problematic`.
- `feedback.audioUrl` – presigned S3 (3 h), pobieranie bez cookie, `audio/mpeg`. `feedback.sentence` zwykle `""`.

**Slajd „Nowe słowo” (`new_teacher`)**
- Pojawia się, gdy skończą się powtórki (`toRemind` ≈ 0). W próbie `context` był **pustym stringiem** → pomiń sekcję, gdy pusty.
- „Dalej” = `{identifier, answer:"", skip:false}` → `200`, `feedback:null`, następny krok to **`flashcard` z tym samym `identifier`** (natychmiastowe utrwalenie). Postęp rośnie dopiero po odpowiedzi na fiszkę, nie po slajdzie.
- `new_premium` nie wystąpił (konto bez premium).

**Cykl życia lekcji**
- `start` **wznawia** niedokończoną lekcję (ten sam `lessonId`, ten sam krok – potwierdzone przy 19/20).
- Po ukończeniu `start` tworzy **nową** lekcję. Lekcja porzucona na noc **wygasa**: `POST` zwraca `302 → /h/not-found`, a `start` otwiera nową (inny `lessonId`, powtórzone słówka wracają).
- Koniec: `step.state:"finished"`, `url:"/student-confirmed/group/finished"` → `/student/dashboard?finished=1`.

**Kody błędów (ważne dla klienta HTTP!)** – serwer NIE używa 404/409:
| Sytuacja | Odpowiedź |
|---|---|
| zły `identifier` na fiszce, nieistniejąca/wygasła lekcja, zepsuty JSON | `302 → /h/not-found` |
| zły `identifier` na slajdzie „Nowe słowo” (zmierzone na żywo) | `409` |
| brak/nieważna sesja | `302 → /h/login` |
→ klient musi **wyłączyć auto-follow redirectów**, traktować `404/409` (jak strona WWW) i `302 → /h/not-found` jako „lekcja nieaktualna” (→ `start` od nowa) lub „zaloguj ponownie” (po `Location`).
- Sesja (`PHPSESSID`+`REMEMBERME`) przetrwała >8 h i zmianę dnia.

**Dashboard / statystyki**
- Po lekcji: `activity.week.lessons` +1, `counts.reminded` ↑, `toRemind` ↓. Wyzwania mają `status:"available"`, `progress:null` do czasu `POST /student/challenges/{id}` (nie testowano – wpływa na konto).

**Pozostałe strony (`data-props`)**
- `/student/progress` → `progress{contexts,currentGroup,groups,today,days[{date,lessons,points}]}`, `recipients[{id,email,name,role,confirmed}]`
- `/student/wordsets/{id}` → `wordset{group, wordset{id,name,language,counts}, flashcards[{id,word,translation,contextHtml}], lessonLimitReached}` (**przeglądanie fiszek bez lekcji**)
- `/student/settings` → `settings{login,email,groups[{groupName,nickname}],consents,emailTutorial,emailUpdates}`
- `/student/notifications` → `notifications[]` (puste u tego konta)
- `/student/help`, `/student/premium` → tylko `page`
- `/student/reports` → `302 /student/progress#reports`

## Sesja / ciasteczka (zmierzone na żywo 2026-11-25)
- `REMEMBERME`: `Max-Age=31536000` (**365 dni**), `secure; httponly; samesite=lax`. `PHPSESSID`: ciasteczko sesyjne (bez daty), `secure; httponly; samesite=lax`.
- Sesja przetrwała >8 h i zmianę dnia (patrz wyżej); wygaśnięcie sesji = `302 → /h/login`.

## Niezweryfikowane na żywo – i dlaczego
Nie da się wywołać na tym koncie bez zmiany jego stanu albo wymagają stanów, których konto nie ma:
- `select_level`, `change_wordset` – wymagają konta z poziomami / wieloma zestawami (to konto ma 1 zestaw, `levels: []`); apka otwiera te stany w przeglądarce.
- `new_premium` i tryb `premium` (`answerUrl`/`nextUrl`) – wymaga konta premium (`user.premium: false`).
- Błędy startu (`limit-exceeded`, `not-enough-words`, `no-premium-access`…) – wymagają wyczerpania limitu lub innego konta; obsługa jest pokryta testami jednostkowymi na ręcznie złożonych odpowiedziach zgodnych ze schematem, **nie** potwierdzona odpowiedzią serwera.
- Akcje zmieniające konto (tabela w pkt 4 oznaczona ⚠️): zmiana hasła, odbiorcy raportów (wysyłają e-mail do osoby trzeciej), awatar.

## Klient referencyjny
Kod w `app/src/main/java/dev/lingosmd3/data/` (`LingosApi`, `LessonParser`) implementuje całość powyżej; testy na prawdziwych (zanonimizowanych)
odpowiedziach: `app/src/test/`. Test na żywo (`LiveApiCheck`, tylko odczyt + start lekcji): `LINGOS_LIVE=1 LINGOS_USER=… LINGOS_PASS=… ./gradlew :app:testDebugUnitTest`.
