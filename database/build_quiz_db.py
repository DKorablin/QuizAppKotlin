"""Собирает стартовую базу приложения app/src/main/assets/database/quiz.db.

Таблицы создаются по схеме, которую Room сохранил в app/schemas (берётся последняя версия),
данные добавляются из database/seed.sql. Нужен только Python 3, без дополнительных пакетов.

Запуск из корня репозитория:
    python database/build_quiz_db.py                  собрать базу
    python database/build_quiz_db.py --hash ПАРОЛЬ    вывести соль и хеш пароля для seed.sql
"""

import argparse
import base64
import hashlib
import json
import os
import sqlite3
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SCHEMAS = ROOT / "app/schemas/com.dkorablin.quizapp.data.db.AppDatabase"
SEED = ROOT / "database/seed.sql"
TARGET = ROOT / "app/src/main/assets/database/quiz.db"

# Параметры PBKDF2 должны совпадать с классом PasswordHasher приложения.
ITERATIONS = 120_000
SALT_BYTES = 16
KEY_BYTES = 20


def print_hash(password: str) -> None:
    """Выводит случайную соль и хеш пароля в Base64."""
    salt = os.urandom(SALT_BYTES)
    key = hashlib.pbkdf2_hmac("sha1", password.encode("utf-8"), salt, ITERATIONS, KEY_BYTES)
    print("PasswordSalt:", base64.b64encode(salt).decode())
    print("PasswordHash:", base64.b64encode(key).decode())


def build() -> None:
    """Создаёт файл базы заново."""
    schema_file = max(SCHEMAS.glob("*.json"), key=lambda path: int(path.stem))
    schema = json.loads(schema_file.read_text(encoding="utf-8"))["database"]

    TARGET.parent.mkdir(parents=True, exist_ok=True)
    TARGET.unlink(missing_ok=True)
    connection = sqlite3.connect(TARGET)
    try:
        connection.execute("PRAGMA foreign_keys = ON")
        for entity in schema["entities"]:
            table = entity["tableName"]
            connection.execute(entity["createSql"].replace("${TABLE_NAME}", table))
            for index in entity.get("indices", []):
                connection.execute(index["createSql"].replace("${TABLE_NAME}", table))
        # Служебная таблица с отпечатком схемы: по ней Room проверяет, что база подходит приложению.
        for query in schema["setupQueries"]:
            connection.execute(query)
        connection.executescript(SEED.read_text(encoding="utf-8"))
        connection.execute(f"PRAGMA user_version = {schema['version']}")
        connection.commit()
        connection.execute("VACUUM")
    finally:
        connection.close()
    print(f"Создан {TARGET.relative_to(ROOT)}: версия {schema['version']}, {TARGET.stat().st_size} байт")


if __name__ == "__main__":
    # Консоль Windows может не поддерживать кириллицу в своей кодировке по умолчанию.
    sys.stdout.reconfigure(encoding="utf-8")
    parser = argparse.ArgumentParser(description="Сборка стартовой базы QuizApp")
    parser.add_argument("--hash", metavar="ПАРОЛЬ", help="вывести соль и хеш пароля")
    arguments = parser.parse_args()
    if arguments.hash:
        print_hash(arguments.hash)
    else:
        build()
