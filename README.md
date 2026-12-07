# QuizApp

Офлайн-приложение для Android: тестирование по заранее подготовленным JSON-тестам. Без сети, баз данных, учётных записей и истории.
Тесты лежат внутри APK (`app/src/main/assets/tests/*.json`), результат существует только в памяти и пропадает при выходе к списку.

## Возможности

- Три экрана: список тестов, прохождение, результат.
- Три типа вопросов: один ответ (radioBox), несколько ответов (checkBox), свободный ввод (textBox). Тип определяется по полям вопроса.
- Таймер на монотонных часах (`SystemClock.elapsedRealtime`): не зависит от смены системного времени, срок проверяется и при возврате в приложение.
- Подсчёт результата с порогом сдачи, разбор вопросов с пояснениями (если автор включил `showCorrectAnswers`).
- Повреждённые файлы показываются в списке неактивной карточкой с описанием ошибки; приложение не падает.
- Боковое меню (`DrawerLayout` + `NavigationView`): работает пункт «Тесты», «История» и «Справка» — заготовки на будущее. Меню открывается только на экране списка.
- Альбомная ориентация, тёмная тема, поддержка TalkBack и крупного шрифта.
- В манифесте нет разрешения `INTERNET`; APK около 2 МБ.

## Структура проекта

| Модуль | Содержимое |
| --- | --- |
| `:core` | Чистый Kotlin/JVM без Android: модель, парсер и валидатор JSON, каталог тестов, сессия, подсчёт результата, нормализация текста |
| `:app` | Android: Fragment + XML + RecyclerView + ConstraintLayout (`layout-land` для альбомной), ViewModel + StateFlow, Navigation Component |
| `schema/test.schema.json` | JSON Schema (draft-07) для подсказок в редакторе |

Ключевые решения:

- Сессия и результат живут в `SessionHolder` внутри `AppContainer`, а не в `SavedStateHandle`: после выгрузки процесса приложение возвращается к списку (FR-26).
- Ядро возвращает структурные ошибки (`ErrorKind`), строки берутся из ресурсов приложения.
- Проходной порог сравнивается до округления: `correct * 100 >= passPercent * total`.

## Требования для сборки

- JDK 17 или новее (проверено на 21).
- Android SDK с платформой 36 и build-tools 36; путь в `local.properties` (`sdk.dir=...`) или в `ANDROID_HOME`.
- Gradle ставить не нужно: используется wrapper.

## Команды

```powershell
# Проверки качества и тесты ядра (ktlint, detekt, JUnit 5, порог покрытия Kover 80%)
.\gradlew.bat ktlintCheck detekt :core:test :core:koverVerify

# Отчёт покрытия: core/build/reports/kover/html/index.html
.\gradlew.bat :core:koverHtmlReport

# Проверка JSON-файлов из assets/tests (выполняется автоматически перед каждой сборкой)
.\gradlew.bat validateTests

# Debug APK
.\gradlew.bat :app:assembleDebug

# Unit-тесты приложения и Espresso-тесты (нужен эмулятор или устройство)
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:connectedDebugAndroidTest

# Release APK (R8 + сжатие ресурсов); без ключа получается неподписанный
.\gradlew.bat :app:assembleRelease
```

Версия задаётся свойствами `-PappVersionName=1.2.3 -PappVersionCode=42` (по умолчанию значения из `gradle.properties`).

## Подпись Release

Ключ в репозиторий не добавляется. Gradle берёт данные подписи из переменных окружения:

| Переменная | Назначение |
| --- | --- |
| `KEYSTORE_PATH` | путь к файлу ключа |
| `ANDROID_KEYSTORE_PASSWORD` | пароль хранилища |
| `ANDROID_KEY_ALIAS` | алиас ключа |
| `ANDROID_KEY_PASSWORD` | пароль ключа |

Создание ключа и значение для секрета:

```powershell
keytool -genkeypair -v -keystore quizapp.keystore -alias quizapp -keyalg RSA -keysize 2048 -validity 10000

# Значение секрета ANDROID_KEYSTORE (Base64 без переносов)
[Convert]::ToBase64String([IO.File]::ReadAllBytes("quizapp.keystore")) | Set-Clipboard
```

Сохраните файл ключа и пароли в надёжном месте: без них нельзя выпустить обновление с той же подписью.

## CI/CD: релиз вручную

Workflow `Build, Release` (`.github/workflows/release.yml`) запускается только вручную: **Actions → Build, Release → Run workflow**.

Параметры запуска:

- `newVersion` — необязательно; если пусто, версия увеличивается автоматически (`nickkostov/github-tag-action`).
- `javaVersion` — версия Temurin JDK (по умолчанию `17`).

Что делает workflow:

1. **version** — создаёт тег и вычисляет новую версию.
2. **build** — `ktlintCheck`, `detekt`, `:core:test`, `:core:koverVerify`, `validateTests`; декодирует ключ из секрета, собирает подписанный `assembleRelease` с `-PappVersionName` и `-PappVersionCode=<номер запуска>`, удаляет ключ с диска, проверяет по `aapt2` отсутствие `INTERNET` и размер до 10 МБ, выкладывает артефакт `apk`.
3. **deploy_to_pages** — `GitHubPages.yml` копирует APK в `DKorablin/DKorablin.github.io` (каталог `QuizAppKotlin/<тег>/`), обновляет `_data/QuizAppKotlin.yml` и копирует этот README.
4. **failure_cleanup** — если сборка упала, удаляет созданный тег.

GitHub Release не создаётся, чтобы не расходовать хранилище приватного репозитория. Старые релизы и теги (если появятся) можно убрать вручную workflow `Cleanup Old Releases`.

Секреты репозитория (**Settings → Secrets and variables → Actions**):

| Секрет | Значение |
| --- | --- |
| `ANDROID_KEYSTORE` | файл ключа в Base64 |
| `ANDROID_KEYSTORE_PASSWORD` | пароль хранилища |
| `ANDROID_KEY_ALIAS` | алиас ключа |
| `ANDROID_KEY_PASSWORD` | пароль ключа |
| `DEPLOYMENT_TOKEN` | PAT с правом записи в `DKorablin/DKorablin.github.io` |

## Установка APK

1. Скачайте `QuizAppKotlin-<ветка>.apk` со страницы релизов на GitHub Pages.
2. Разрешите установку из неизвестных источников для приложения, через которое открываете файл.
3. Откройте APK и подтвердите установку. Минимальная версия Android — 7.0 (API 24).

Через `adb`: `adb install -r QuizAppKotlin-main.apk`.

## Памятка автору тестов

Файл теста — UTF-8 JSON (BOM допускается), не больше 5 МБ, кладётся в `app/src/main/assets/tests/`. После изменения запустите `.\gradlew.bat validateTests`: сборка не пройдёт, если файл некорректен.

```json
{
  "$schema": "../../../../../schema/test.schema.json",
  "schemaVersion": 1,
  "id": "git-basics",
  "title": "Git: основы",
  "description": "Вводный тест по системе контроля версий",
  "timeLimitSeconds": 900,
  "passPercent": 70,
  "order": 10,
  "shuffleQuestions": false,
  "shuffleOptions": false,
  "showCorrectAnswers": true,
  "questions": [
    {
      "text": "Какая команда создаёт новую ветку и переключается на неё?",
      "options": [
        { "text": "git checkout -b", "isCorrect": true },
        { "text": "git branch -d" }
      ],
      "explanation": "Флаг -b создаёт ветку при переключении."
    },
    {
      "text": "Какая команда отправляет коммиты в удалённый репозиторий?",
      "placeholder": "Введите команду",
      "acceptedAnswers": ["git push"],
      "caseSensitive": false
    }
  ]
}
```

Поля теста:

| Поле | Обязательно | Описание |
| --- | --- | --- |
| `schemaVersion` | да | Версия формата, сейчас `1` |
| `id` | да | Уникальный идентификатор теста. При дубликате корректным остаётся первый файл по имени, остальные считаются повреждёнными |
| `title` | да | Название в списке, до 120 символов |
| `description` | нет | Описание до 1000 символов, в списке сворачивается до трёх строк |
| `timeLimitSeconds` | да | Время на тест, секунд: от 60 до 86400 |
| `passPercent` | да | Проходной порог, от 1 до 100 |
| `order` | нет | Порядок в списке: сначала по `order`, затем по названию; тесты без `order` идут после |
| `shuffleQuestions`, `shuffleOptions` | нет | Перемешивать вопросы и варианты (по умолчанию нет) |
| `showCorrectAnswers` | нет | Показывать правильные ответы и пояснения на экране результата |
| `questions` | да | Список вопросов, от 1 до 1000 |

Тип вопроса определяется по содержимому:

- есть `options` и **один** вариант с `isCorrect: true` — один ответ (radioBox);
- есть `options` и **несколько** правильных — несколько ответов (checkBox). Ответ засчитывается только при точном совпадении набора, частичный ответ даёт 0;
- есть `acceptedAnswers` — свободный ввод (textBox). Текст сравнивается без учёта регистра и лишних пробелов, «ё» равна «е»; при `caseSensitive: true` регистр учитывается;
- одновременно `options` и `acceptedAnswers`, а также ни то ни другое — ошибка.

Для вопросов с вариантами нужно не менее двух вариантов и хотя бы один правильный. Для текстового вопроса `placeholder` показывается в пустом поле, ответ ограничен 500 символами.

Типичные ошибки, из-за которых карточка в списке станет неактивной: некорректный JSON, не UTF-8, пропущено обязательное поле, неверный тип значения, `passPercent` вне диапазона, меньше двух вариантов, нет правильного варианта, дубликат `id`.

## Отчёт по сценариям раздела 6.1

| Сценарий | Чем проверено |
| --- | --- |
| Верный и неверный ответ radioBox | `ScoringServiceTest` |
| Частичный ответ checkBox даёт 0 | `ScoringServiceTest` |
| « GIT PUSH » совпадает с «git push», `ё`/`е`, `caseSensitive` (в юнит-тестах ядра — синтетические данные) | `AnswerNormalizerTest`, `ScoringServiceTest` |
| Результат ровно на пороге — «сдан» | `ScoringServiceTest` |
| Истечение таймера, блокировка ответов, повторное завершение | `TestSessionTest`, `TestRunViewModelTest` |
| Перемешивание не меняет проверку ответов | `TestSessionTest`, `ScoringServiceTest` |
| Корректные и повреждённые файлы, дубликаты `id`, ошибки чтения | `TestParserTest`, `TestCatalogTest`, `TestListViewModelTest` |
| Тест на 1000 вопросов открывается быстрее секунды | `LargeTestParsingTest` |
| Переходы между экранами, поворот, «Назад», автоматическое завершение по времени (на встроенном тесте «HTML: основы разметки») | `QuizFlowTest` (Espresso, нужен эмулятор или устройство) |
| Release APK без `INTERNET`, размер до 10 МБ | `aapt2 dump permissions` и проверка размера в `release.yml` |

Покрытие `:core` по Kover — выше 99% при пороге 80%.

## Известные ограничения

- Холодный старт до 2 секунд обеспечивается лёгким стартом (три экрана, без базы и сети) и Baseline Profile (`app/src/main/baseline-prof.txt`, ставится через `profileinstaller`). Профиль написан вручную; для замера на реальном устройстве нужен Macrobenchmark.
- Пункты «История» и «Справка» в боковом меню отключены и ничего не делают.
- Состояние теста не сохраняется при выгрузке процесса системой: приложение откроется со списка.
