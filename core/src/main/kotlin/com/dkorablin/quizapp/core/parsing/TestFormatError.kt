package com.dkorablin.quizapp.core.parsing

/**
 * Вид ошибки в файле теста.
 *
 * Модуль `:core` не формирует тексты для пользователя: интерфейс сопоставляет вид ошибки со строкой
 * из ресурсов (NFR-7), а параметры берёт из [TestFormatError].
 */
enum class ErrorKind {
    /** Файл не удалось прочитать. */
    READ_ERROR,

    /** Размер файла больше допустимого (5 МБ). */
    FILE_TOO_LARGE,

    /** Файл не в кодировке UTF-8. */
    INVALID_ENCODING,

    /** Синтаксическая ошибка JSON или корень не является объектом. */
    INVALID_JSON,

    /** Не задано обязательное поле. */
    MISSING_FIELD,

    /** Поле имеет неверный тип значения. */
    WRONG_TYPE,

    /** Значение пустое после удаления пробелов. */
    EMPTY_VALUE,

    /** Число или длина вне допустимого диапазона. */
    OUT_OF_RANGE,

    /** Версия формата новее поддерживаемой. */
    UNSUPPORTED_VERSION,

    /** Идентификатор теста уже используется другим файлом. */
    DUPLICATE_ID,

    /** В вопросе одновременно заданы `options` и `acceptedAnswers`. */
    QUESTION_HAS_BOTH_TYPES,

    /** В вопросе нет ни `options`, ни `acceptedAnswers`. */
    QUESTION_HAS_NO_TYPE,

    /** В вопросе меньше двух вариантов ответа. */
    TOO_FEW_OPTIONS,

    /** Среди вариантов нет ни одного с `isCorrect: true`. */
    NO_CORRECT_OPTION,

    /** В `acceptedAnswers` нет ни одной непустой строки. */
    ACCEPTED_ANSWERS_EMPTY
}

/**
 * Описание ошибки в файле теста.
 *
 * @property kind вид ошибки.
 * @property field имя поля JSON, к которому относится ошибка.
 * @property question номер вопроса в файле (с 1), если ошибка относится к вопросу.
 * @property option номер варианта ответа в файле (с 1), если ошибка относится к варианту.
 * @property detail дополнительная информация: допустимый диапазон, текст ошибки разбора, имя другого файла.
 */
data class TestFormatError(
    val kind: ErrorKind,
    val field: String? = null,
    val question: Int? = null,
    val option: Int? = null,
    val detail: String? = null
)

/** Исключение, которое несёт [TestFormatError]. Перехватывается каталогом и не доходит до интерфейса. */
class TestFormatException(val error: TestFormatError) : RuntimeException(error.toString())
