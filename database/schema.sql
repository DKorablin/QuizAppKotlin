-- Схема базы данных QuizApp, версия 1 (SQLite, 14 таблиц).
--
-- Приложение создаёт базу через Room, этот файл описывает ту же схему для чтения и документации.
-- Ограничения CHECK и значения DEFAULT не используются: Room их не создаёт, значения проверяет приложение.
--
-- Соглашения:
--   * логические значения хранятся как INTEGER: 0 - нет, 1 - да;
--   * моменты времени - INTEGER, миллисекунды от 01.01.1970 UTC;
--   * Position - порядковый номер с 1 внутри родительской записи.

PRAGMA foreign_keys = ON;

-- ---------------------------------------------------------------------------
-- Пользователи и роли
-- ---------------------------------------------------------------------------

-- Роли. Code: student, teacher, admin.
CREATE TABLE Roles (
    Id   INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
    Code TEXT NOT NULL,
    Name TEXT NOT NULL
);
CREATE UNIQUE INDEX index_Roles_Code ON Roles (Code);

-- Учётные записи. Пароль хранится только хешем PBKDF2 с солью (обе строки в Base64).
-- Пользователя с тестами или попытками удалить нельзя, вместо этого он блокируется.
CREATE TABLE Users (
    Id                 INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
    RoleId             INTEGER NOT NULL,
    Login              TEXT NOT NULL COLLATE NOCASE,
    FullName           TEXT NOT NULL,
    PasswordHash       TEXT NOT NULL,
    PasswordSalt       TEXT NOT NULL,
    MustChangePassword INTEGER NOT NULL,
    IsBlocked          INTEGER NOT NULL,
    CreatedAt          INTEGER NOT NULL,
    FOREIGN KEY (RoleId) REFERENCES Roles (Id) ON UPDATE NO ACTION ON DELETE RESTRICT
);
CREATE UNIQUE INDEX index_Users_Login ON Users (Login);
CREATE INDEX index_Users_RoleId ON Users (RoleId);

-- ---------------------------------------------------------------------------
-- Справочники
-- ---------------------------------------------------------------------------

-- Языки программирования и разметки.
CREATE TABLE Languages (
    Id   INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
    Name TEXT NOT NULL
);
CREATE UNIQUE INDEX index_Languages_Name ON Languages (Name);

-- Темы тестов. LanguageId пуст у тем, не связанных с языком (например, "Импортированные").
CREATE TABLE Topics (
    Id         INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
    LanguageId INTEGER,
    Name       TEXT NOT NULL,
    FOREIGN KEY (LanguageId) REFERENCES Languages (Id) ON UPDATE NO ACTION ON DELETE RESTRICT
);
-- SQLite считает значения NULL различными, поэтому повтор темы без языка проверяет приложение.
CREATE UNIQUE INDEX index_Topics_LanguageId_Name ON Topics (LanguageId, Name);

-- Источники тестов: каталоги в репозиториях GitHub. LastSyncAt пуст, если импорта ещё не было.
CREATE TABLE Sources (
    Id         INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
    Name       TEXT NOT NULL,
    Owner      TEXT NOT NULL,
    Repo       TEXT NOT NULL,
    Branch     TEXT NOT NULL,
    Path       TEXT NOT NULL,
    LastSyncAt INTEGER
);
CREATE UNIQUE INDEX index_Sources_Owner_Repo_Branch_Path ON Sources (Owner, Repo, Branch, Path);

-- ---------------------------------------------------------------------------
-- Тесты
-- ---------------------------------------------------------------------------

-- Тесты. ExternalId - поле id из JSON-файла, по нему импорт находит уже загруженный тест.
-- SourceId и RemoteSha заполнены у тестов из GitHub. Status: draft, published.
-- CoverPath - путь к обложке во внутренней памяти приложения.
CREATE TABLE Tests (
    Id                 INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
    ExternalId         TEXT NOT NULL,
    TopicId            INTEGER NOT NULL,
    AuthorId           INTEGER NOT NULL,
    SourceId           INTEGER,
    RemoteSha          TEXT,
    Title              TEXT NOT NULL,
    Description        TEXT,
    TimeLimitSeconds   INTEGER NOT NULL,
    PassPercent        INTEGER NOT NULL,
    SortOrder          INTEGER,
    ShuffleQuestions   INTEGER NOT NULL,
    ShuffleOptions     INTEGER NOT NULL,
    ShowCorrectAnswers INTEGER NOT NULL,
    Status             TEXT NOT NULL,
    CoverPath          TEXT,
    CreatedAt          INTEGER NOT NULL,
    UpdatedAt          INTEGER NOT NULL,
    FOREIGN KEY (TopicId) REFERENCES Topics (Id) ON UPDATE NO ACTION ON DELETE RESTRICT,
    FOREIGN KEY (AuthorId) REFERENCES Users (Id) ON UPDATE NO ACTION ON DELETE RESTRICT,
    FOREIGN KEY (SourceId) REFERENCES Sources (Id) ON UPDATE NO ACTION ON DELETE SET NULL
);
CREATE UNIQUE INDEX index_Tests_ExternalId ON Tests (ExternalId);
CREATE INDEX index_Tests_TopicId ON Tests (TopicId);
CREATE INDEX index_Tests_AuthorId ON Tests (AuthorId);
CREATE INDEX index_Tests_SourceId ON Tests (SourceId);

-- Типы вопросов. Code: radioBox, checkBox, textBox.
CREATE TABLE QuestionTypes (
    Id   INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
    Code TEXT NOT NULL,
    Name TEXT NOT NULL
);
CREATE UNIQUE INDEX index_QuestionTypes_Code ON QuestionTypes (Code);

-- Вопросы теста. CaseSensitive и Placeholder используются только для textBox.
CREATE TABLE Questions (
    Id            INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
    TestId        INTEGER NOT NULL,
    TypeId        INTEGER NOT NULL,
    Position      INTEGER NOT NULL,
    Text          TEXT NOT NULL,
    Explanation   TEXT,
    CaseSensitive INTEGER NOT NULL,
    Placeholder   TEXT,
    FOREIGN KEY (TestId) REFERENCES Tests (Id) ON UPDATE NO ACTION ON DELETE CASCADE,
    FOREIGN KEY (TypeId) REFERENCES QuestionTypes (Id) ON UPDATE NO ACTION ON DELETE RESTRICT
);
CREATE INDEX index_Questions_TestId ON Questions (TestId);
CREATE INDEX index_Questions_TypeId ON Questions (TypeId);

-- Варианты ответа для radioBox и checkBox.
CREATE TABLE Options (
    Id         INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
    QuestionId INTEGER NOT NULL,
    Position   INTEGER NOT NULL,
    Text       TEXT NOT NULL,
    IsCorrect  INTEGER NOT NULL,
    FOREIGN KEY (QuestionId) REFERENCES Questions (Id) ON UPDATE NO ACTION ON DELETE CASCADE
);
CREATE INDEX index_Options_QuestionId ON Options (QuestionId);

-- Допустимые ответы для textBox.
CREATE TABLE AcceptedAnswers (
    Id         INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
    QuestionId INTEGER NOT NULL,
    Position   INTEGER NOT NULL,
    Text       TEXT NOT NULL,
    FOREIGN KEY (QuestionId) REFERENCES Questions (Id) ON UPDATE NO ACTION ON DELETE CASCADE
);
CREATE INDEX index_AcceptedAnswers_QuestionId ON AcceptedAnswers (QuestionId);

-- ---------------------------------------------------------------------------
-- Попытки
--
-- Попытка хранит снимок теста на момент прохождения. Ссылки на тест, вопрос и вариант
-- обнуляются при их удалении, поэтому правка теста не меняет историю.
-- ---------------------------------------------------------------------------

-- Попытки прохождения. TestTitle, PassPercent и ShowCorrectAnswers скопированы из теста.
CREATE TABLE Attempts (
    Id                 INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
    UserId             INTEGER NOT NULL,
    TestId             INTEGER,
    TestTitle          TEXT NOT NULL,
    PassPercent        INTEGER NOT NULL,
    ShowCorrectAnswers INTEGER NOT NULL,
    TotalCount         INTEGER NOT NULL,
    CorrectCount       INTEGER NOT NULL,
    IncorrectCount     INTEGER NOT NULL,
    UnansweredCount    INTEGER NOT NULL,
    Percent            INTEGER NOT NULL,
    IsPassed           INTEGER NOT NULL,
    IsTimedOut         INTEGER NOT NULL,
    StartedAt          INTEGER NOT NULL,
    ElapsedMillis      INTEGER NOT NULL,
    TeacherComment     TEXT,
    FOREIGN KEY (UserId) REFERENCES Users (Id) ON UPDATE NO ACTION ON DELETE RESTRICT,
    FOREIGN KEY (TestId) REFERENCES Tests (Id) ON UPDATE NO ACTION ON DELETE SET NULL
);
CREATE INDEX index_Attempts_UserId ON Attempts (UserId);
CREATE INDEX index_Attempts_TestId ON Attempts (TestId);

-- Ответы попытки. Position - порядок показа, QuestionNumber - исходный номер вопроса в тесте.
-- AnswerText - введённый текст, CorrectText - допустимые ответы через перевод строки (только textBox).
-- Status: correct, incorrect, unanswered.
CREATE TABLE AttemptAnswers (
    Id             INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
    AttemptId      INTEGER NOT NULL,
    QuestionId     INTEGER,
    TypeId         INTEGER NOT NULL,
    Position       INTEGER NOT NULL,
    QuestionNumber INTEGER NOT NULL,
    QuestionText   TEXT NOT NULL,
    Explanation    TEXT,
    AnswerText     TEXT,
    CorrectText    TEXT,
    Status         TEXT NOT NULL,
    FOREIGN KEY (AttemptId) REFERENCES Attempts (Id) ON UPDATE NO ACTION ON DELETE CASCADE,
    FOREIGN KEY (QuestionId) REFERENCES Questions (Id) ON UPDATE NO ACTION ON DELETE SET NULL,
    FOREIGN KEY (TypeId) REFERENCES QuestionTypes (Id) ON UPDATE NO ACTION ON DELETE RESTRICT
);
CREATE INDEX index_AttemptAnswers_AttemptId ON AttemptAnswers (AttemptId);
CREATE INDEX index_AttemptAnswers_QuestionId ON AttemptAnswers (QuestionId);
CREATE INDEX index_AttemptAnswers_TypeId ON AttemptAnswers (TypeId);

-- Все варианты вопроса на момент попытки: какие выбраны и какие были правильными.
-- Position - исходный номер варианта в тесте.
CREATE TABLE AttemptAnswerOptions (
    Id              INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
    AttemptAnswerId INTEGER NOT NULL,
    OptionId        INTEGER,
    Position        INTEGER NOT NULL,
    Text            TEXT NOT NULL,
    IsSelected      INTEGER NOT NULL,
    IsCorrect       INTEGER NOT NULL,
    FOREIGN KEY (AttemptAnswerId) REFERENCES AttemptAnswers (Id) ON UPDATE NO ACTION ON DELETE CASCADE,
    FOREIGN KEY (OptionId) REFERENCES Options (Id) ON UPDATE NO ACTION ON DELETE SET NULL
);
CREATE INDEX index_AttemptAnswerOptions_AttemptAnswerId ON AttemptAnswerOptions (AttemptAnswerId);
CREATE INDEX index_AttemptAnswerOptions_OptionId ON AttemptAnswerOptions (OptionId);

-- ---------------------------------------------------------------------------
-- Обмен с GitHub
-- ---------------------------------------------------------------------------

-- Журнал импорта: одна запись на запуск. FinishedAt пуст, если импорт не завершён.
-- Message - описание ошибки или список пропущенных файлов.
CREATE TABLE SyncLog (
    Id         INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
    SourceId   INTEGER NOT NULL,
    UserId     INTEGER NOT NULL,
    StartedAt  INTEGER NOT NULL,
    FinishedAt INTEGER,
    Added      INTEGER NOT NULL,
    Updated    INTEGER NOT NULL,
    Skipped    INTEGER NOT NULL,
    Failed     INTEGER NOT NULL,
    Message    TEXT,
    FOREIGN KEY (SourceId) REFERENCES Sources (Id) ON UPDATE NO ACTION ON DELETE CASCADE,
    FOREIGN KEY (UserId) REFERENCES Users (Id) ON UPDATE NO ACTION ON DELETE RESTRICT
);
CREATE INDEX index_SyncLog_SourceId ON SyncLog (SourceId);
CREATE INDEX index_SyncLog_UserId ON SyncLog (UserId);
