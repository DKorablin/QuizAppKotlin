package com.dkorablin.quizapp.ui.common

import android.content.Context
import com.dkorablin.quizapp.R
import com.dkorablin.quizapp.core.parsing.ErrorKind
import com.dkorablin.quizapp.core.parsing.TestFormatError
import com.dkorablin.quizapp.core.time.DurationParts

/** Длительность для карточки теста: "ч мин" или "мин". */
fun Context.formatDuration(totalSeconds: Int): String {
    val parts = DurationParts.fromSeconds(totalSeconds)
    return if (parts.hours > 0) {
        getString(R.string.duration_hours_minutes, parts.hours, parts.minutes)
    } else {
        getString(R.string.duration_minutes, parts.minutes)
    }
}

/**
 * Текст ошибки файла теста для пользователя. Ядро отдаёт только вид ошибки и параметры,
 * а строки берутся из ресурсов.
 */
@Suppress("CyclomaticComplexMethod") // плоское соответствие "вид ошибки -> строка", ветвления тривиальны
fun TestFormatError.toMessage(context: Context): String {
    val fieldName = field.orEmpty()
    val detailText = detail.orEmpty()
    val reason = when (kind) {
        ErrorKind.READ_ERROR -> context.getString(R.string.error_read)
        ErrorKind.FILE_TOO_LARGE -> context.getString(R.string.error_file_too_large)
        ErrorKind.INVALID_ENCODING -> context.getString(R.string.error_invalid_encoding)
        ErrorKind.INVALID_JSON -> context.getString(R.string.error_invalid_json)
        ErrorKind.MISSING_FIELD -> context.getString(R.string.error_missing_field, fieldName)
        ErrorKind.WRONG_TYPE -> context.getString(R.string.error_wrong_type, fieldName)
        ErrorKind.EMPTY_VALUE -> context.getString(R.string.error_empty_value, fieldName)
        ErrorKind.OUT_OF_RANGE -> context.getString(R.string.error_out_of_range, fieldName, detailText)
        ErrorKind.UNSUPPORTED_VERSION -> context.getString(R.string.error_unsupported_version, detailText)
        ErrorKind.DUPLICATE_ID -> context.getString(R.string.error_duplicate_id, detailText)
        ErrorKind.QUESTION_HAS_BOTH_TYPES -> context.getString(R.string.error_both_types)
        ErrorKind.QUESTION_HAS_NO_TYPE -> context.getString(R.string.error_no_type)
        ErrorKind.TOO_FEW_OPTIONS -> context.getString(R.string.error_too_few_options)
        ErrorKind.NO_CORRECT_OPTION -> context.getString(R.string.error_no_correct_option)
        ErrorKind.ACCEPTED_ANSWERS_EMPTY -> context.getString(R.string.error_accepted_answers_empty)
    }
    val q = question
    val o = option
    val location = when {
        q != null && o != null -> context.getString(R.string.error_location_question_option, q, o)
        q != null -> context.getString(R.string.error_location_question, q)
        else -> null
    }
    return if (location != null) context.getString(R.string.error_location_format, location, reason) else reason
}

/**
 * Текст ошибки публикации. Преподаватель не видит файла JSON, поэтому ошибка числа вопросов
 * объясняется без имени поля.
 */
fun TestFormatError.toPublishMessage(context: Context): String {
    val isQuestionCount = kind == ErrorKind.OUT_OF_RANGE && field == FIELD_QUESTIONS
    return if (isQuestionCount) context.getString(R.string.test_publish_question_count, detail.orEmpty()) else toMessage(context)
}

private const val FIELD_QUESTIONS = "questions"
