-- Стартовые данные QuizApp. После правки пересоберите базу: python database/build_quiz_db.py
-- Тестов здесь нет: их при первом запуске импортирует приложение из assets/tests.

INSERT INTO Roles (Id, Code, Name) VALUES
    (1, 'student', 'Студент'),
    (2, 'teacher', 'Преподаватель'),
    (3, 'admin', 'Администратор');

-- Начальный пароль совпадает с логином. Хеш: PBKDF2WithHmacSHA1, 120000 итераций, 160 бит.
-- Администратор обязан сменить пароль при первом входе.
INSERT INTO Users (Id, RoleId, Login, FullName, PasswordHash, PasswordSalt, MustChangePassword, IsBlocked, CreatedAt) VALUES
    (1, 3, 'admin', 'Администратор', 'BlB+6Z+D0FYQ/9/1bRdhKP/H9Qk=', 'tncYA97kBqOJozkhPDxh+g==', 1, 0, 1798156800000),
    (2, 2, 'teacher', 'Преподаватель', 'lD6YbNJ3Xc9fm/2UTKUjMlpDc+Y=', 'XVy9tHlRNRPmAs65vSaH/A==', 0, 0, 1798156800000),
    (3, 1, 'student', 'Студент', 'CxEzh2clm3gHyMNmzRYm01EIkrY=', 'tjeo0maG2XoFeo4PQdcs/w==', 0, 0, 1798156800000);

INSERT INTO Languages (Id, Name) VALUES
    (1, 'Kotlin'),
    (2, 'C#'),
    (3, 'JavaScript / TypeScript'),
    (4, 'HTML');

-- Темы без языка: CI/CD и тема для тестов, загруженных из GitHub.
INSERT INTO Topics (Id, LanguageId, Name) VALUES
    (1, 1, 'Основы Kotlin'),
    (2, 2, 'Основы C#'),
    (3, 3, 'Основы JavaScript и TypeScript'),
    (4, 4, 'Основы HTML'),
    (5, NULL, 'CI/CD'),
    (6, NULL, 'Импортированные');

INSERT INTO QuestionTypes (Id, Code, Name) VALUES
    (1, 'radioBox', 'Один ответ'),
    (2, 'checkBox', 'Несколько ответов'),
    (3, 'textBox', 'Свободный ввод');

INSERT INTO Sources (Id, Name, Owner, Repo, Branch, Path, LastSyncAt) VALUES
    (1, 'QuizAppKotlin', 'DKorablin', 'QuizAppKotlin', 'main', 'app/src/main/assets/tests', NULL);
