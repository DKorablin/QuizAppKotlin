package com.dkorablin.quizapp.core.parsing

import com.dkorablin.quizapp.core.model.QuizTest
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

/**
 * Разбирает содержимое файла теста: проверяет размер и кодировку, читает JSON и передаёт дерево [TestValidator].
 */
class TestParser(private val validator: TestValidator = TestValidator()) {
    /**
     * @param bytes содержимое файла.
     * @return валидный тест.
     * @throws TestFormatException если файл нарушает правила формата.
     */
    fun parse(bytes: ByteArray): QuizTest {
        if (bytes.size > MAX_FILE_BYTES) throw TestFormatException(TestFormatError(ErrorKind.FILE_TOO_LARGE))

        val text = decodeUtf8(bytes).removePrefix(BOM)
        return validator.validate(parseJson(text))
    }

    private fun parseJson(text: String): JsonElement = try {
        Json.parseToJsonElement(text)
    } catch (e: SerializationException) {
        throw TestFormatException(TestFormatError(ErrorKind.INVALID_JSON, detail = e.message))
    } catch (e: IllegalArgumentException) {
        throw TestFormatException(TestFormatError(ErrorKind.INVALID_JSON, detail = e.message))
    } catch (e: StackOverflowError) {
        // Библиотека разбирает вложенные массивы рекурсией: испорченный файл не должен ронять приложение.
        throw TestFormatException(TestFormatError(ErrorKind.INVALID_JSON, detail = e.message))
    }

    private fun decodeUtf8(bytes: ByteArray): String = try {
        Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes))
            .toString()
    } catch (e: CharacterCodingException) {
        throw TestFormatException(TestFormatError(ErrorKind.INVALID_ENCODING, detail = e.message))
    }

    companion object {
        /** Максимальный размер файла теста: 5 МБ. */
        const val MAX_FILE_BYTES = 5 * 1024 * 1024

        private const val BOM = "\uFEFF"
    }
}
