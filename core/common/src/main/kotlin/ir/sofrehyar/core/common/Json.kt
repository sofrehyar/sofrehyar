package ir.sofrehyar.core.common

/**
 * A small strict JSON reader for the bundled content files (RFC 8259, UTF-8 text).
 * Keeping it here means content can be parsed and validated by the same code on the
 * device, in JVM tests and in the CI content check, with no extra dependency.
 */
sealed interface JsonValue {
    data class Obj(val fields: Map<String, JsonValue>) : JsonValue
    data class Arr(val items: List<JsonValue>) : JsonValue
    data class Str(val value: String) : JsonValue
    data class Num(val value: Double) : JsonValue
    data class Bool(val value: Boolean) : JsonValue
    data object Null : JsonValue
}

class JsonException(message: String) : IllegalArgumentException(message)

object Json {
    fun parse(text: String): JsonValue {
        val p = Parser(text)
        p.skipWs()
        val v = p.value()
        p.skipWs()
        if (!p.atEnd()) p.fail("unexpected trailing content")
        return v
    }

    private class Parser(val s: String) {
        var i = 0
        fun atEnd() = i >= s.length
        fun fail(msg: String): Nothing {
            val line = s.substring(0, i.coerceAtMost(s.length)).count { it == '\n' } + 1
            throw JsonException("JSON error at line $line: $msg")
        }

        fun skipWs() {
            while (i < s.length && (s[i] == ' ' || s[i] == '\n' || s[i] == '\r' || s[i] == '\t' || s[i] == '﻿')) i++
        }

        fun value(): JsonValue {
            if (atEnd()) fail("unexpected end")
            return when (val c = s[i]) {
                '{' -> obj()
                '[' -> arr()
                '"' -> JsonValue.Str(str())
                't' -> literal("true", JsonValue.Bool(true))
                'f' -> literal("false", JsonValue.Bool(false))
                'n' -> literal("null", JsonValue.Null)
                else -> if (c == '-' || c.isDigit()) num() else fail("unexpected '$c'")
            }
        }

        fun literal(word: String, v: JsonValue): JsonValue {
            if (!s.startsWith(word, i)) fail("expected $word")
            i += word.length
            return v
        }

        fun obj(): JsonValue {
            i++ // {
            val map = LinkedHashMap<String, JsonValue>()
            skipWs()
            if (i < s.length && s[i] == '}') { i++; return JsonValue.Obj(map) }
            while (true) {
                skipWs()
                if (atEnd() || s[i] != '"') fail("expected field name")
                val key = str()
                if (map.containsKey(key)) fail("duplicate field \"$key\"")
                skipWs()
                if (atEnd() || s[i] != ':') fail("expected ':'")
                i++
                skipWs()
                map[key] = value()
                skipWs()
                if (atEnd()) fail("unterminated object")
                when (s[i]) {
                    ',' -> i++
                    '}' -> { i++; return JsonValue.Obj(map) }
                    else -> fail("expected ',' or '}'")
                }
            }
        }

        fun arr(): JsonValue {
            i++ // [
            val list = ArrayList<JsonValue>()
            skipWs()
            if (i < s.length && s[i] == ']') { i++; return JsonValue.Arr(list) }
            while (true) {
                skipWs()
                list += value()
                skipWs()
                if (atEnd()) fail("unterminated array")
                when (s[i]) {
                    ',' -> i++
                    ']' -> { i++; return JsonValue.Arr(list) }
                    else -> fail("expected ',' or ']'")
                }
            }
        }

        fun str(): String {
            i++ // opening quote
            val sb = StringBuilder()
            while (true) {
                if (atEnd()) fail("unterminated string")
                val c = s[i++]
                when {
                    c == '"' -> return sb.toString()
                    c == '\\' -> {
                        if (atEnd()) fail("bad escape")
                        when (val e = s[i++]) {
                            '"' -> sb.append('"'); '\\' -> sb.append('\\'); '/' -> sb.append('/')
                            'b' -> sb.append('\b'); 'f' -> sb.append('\u000C'); 'n' -> sb.append('\n')
                            'r' -> sb.append('\r'); 't' -> sb.append('\t')
                            'u' -> {
                                if (i + 4 > s.length) fail("bad unicode escape")
                                val hex = s.substring(i, i + 4)
                                sb.append(hex.toIntOrNull(16)?.toChar() ?: fail("bad unicode escape"))
                                i += 4
                            }
                            else -> fail("bad escape \\$e")
                        }
                    }
                    c < ' ' -> fail("control character in string")
                    else -> sb.append(c)
                }
            }
        }

        fun num(): JsonValue {
            val start = i
            if (s[i] == '-') i++
            while (i < s.length && (s[i].isDigit() || s[i] in ".eE+-")) i++
            val text = s.substring(start, i)
            return JsonValue.Num(text.toDoubleOrNull() ?: fail("bad number $text"))
        }
    }
}

/** Typed accessors with readable errors that name the field path. */
class JsonReader(private val v: JsonValue.Obj, private val path: String) {
    private fun bad(field: String, want: String): Nothing = throw JsonException("$path.$field: expected $want")

    fun has(field: String) = v.fields[field].let { it != null && it != JsonValue.Null }
    fun string(field: String): String = (v.fields[field] as? JsonValue.Str)?.value ?: bad(field, "string")
    fun stringOrNull(field: String): String? = when (val x = v.fields[field]) {
        null, JsonValue.Null -> null
        is JsonValue.Str -> x.value
        else -> bad(field, "string or null")
    }
    fun int(field: String): Int = (v.fields[field] as? JsonValue.Num)?.value?.takeIf { it % 1.0 == 0.0 }?.toInt() ?: bad(field, "integer")
    fun doubleOrNull(field: String): Double? = when (val x = v.fields[field]) {
        null, JsonValue.Null -> null
        is JsonValue.Num -> x.value
        else -> bad(field, "number or null")
    }
    fun boolean(field: String, default: Boolean): Boolean = when (val x = v.fields[field]) {
        null, JsonValue.Null -> default
        is JsonValue.Bool -> x.value
        else -> bad(field, "boolean")
    }
    fun objects(field: String): List<JsonReader> {
        val arr = v.fields[field] as? JsonValue.Arr ?: bad(field, "array")
        return arr.items.mapIndexed { idx, item ->
            JsonReader(item as? JsonValue.Obj ?: bad("$field[$idx]", "object"), "$path.$field[$idx]")
        }
    }
    fun strings(field: String): List<String> {
        val x = v.fields[field] ?: return emptyList()
        val arr = x as? JsonValue.Arr ?: bad(field, "array")
        return arr.items.mapIndexed { idx, item -> (item as? JsonValue.Str)?.value ?: bad("$field[$idx]", "string") }
    }
    fun obj(field: String): JsonReader =
        JsonReader(v.fields[field] as? JsonValue.Obj ?: bad(field, "object"), "$path.$field")
    val fieldNames: Set<String> get() = v.fields.keys

    companion object {
        fun root(text: String): JsonReader =
            JsonReader(Json.parse(text) as? JsonValue.Obj ?: throw JsonException("root must be an object"), "$")
    }
}
