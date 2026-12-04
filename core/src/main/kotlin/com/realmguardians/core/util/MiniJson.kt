package com.realmguardians.core.util

/**
 * Small, dependency-free JSON reader used for all game data.
 *
 * Why not a library: the game core must stay engine-agnostic and testable on a plain JVM,
 * and we never need reflection-based mapping (which also keeps R8/ProGuard rules trivial).
 *
 * Accepts standard JSON plus `//` line comments, so data files can be annotated by designers.
 * Objects become [LinkedHashMap] (key order kept), arrays [ArrayList], numbers [Double].
 */
object MiniJson {
    fun parse(text: String): Any? {
        val p = Parser(text)
        val v = p.readValue()
        p.skipWs()
        if (p.pos < text.length) p.fail("Unexpected trailing content")
        return v
    }

    fun parseObject(text: String, where: String): JObj {
        val v = parse(text)
        @Suppress("UNCHECKED_CAST")
        return JObj(v as? Map<String, Any?> ?: throw JsonError("$where: root must be an object"), where)
    }

    private class Parser(val s: String) {
        var pos = 0

        fun fail(msg: String): Nothing {
            var line = 1
            var col = 1
            for (i in 0 until minOf(pos, s.length)) {
                if (s[i] == '\n') { line++; col = 1 } else col++
            }
            throw JsonError("$msg at line $line, column $col")
        }

        fun skipWs() {
            while (pos < s.length) {
                val c = s[pos]
                when {
                    c == ' ' || c == '\t' || c == '\n' || c == '\r' || c == '﻿' -> pos++
                    c == '/' && pos + 1 < s.length && s[pos + 1] == '/' -> {
                        while (pos < s.length && s[pos] != '\n') pos++
                    }
                    else -> return
                }
            }
        }

        fun readValue(): Any? {
            skipWs()
            if (pos >= s.length) fail("Unexpected end of input")
            return when (val c = s[pos]) {
                '{' -> readObject()
                '[' -> readArray()
                '"' -> readString()
                't' -> literal("true", true)
                'f' -> literal("false", false)
                'n' -> literal("null", null)
                else -> if (c == '-' || c.isDigit()) readNumber() else fail("Unexpected character '$c'")
            }
        }

        private fun literal(word: String, value: Any?): Any? {
            if (!s.startsWith(word, pos)) fail("Invalid literal")
            pos += word.length
            return value
        }

        private fun readObject(): Map<String, Any?> {
            val map = LinkedHashMap<String, Any?>()
            pos++ // {
            skipWs()
            if (pos < s.length && s[pos] == '}') { pos++; return map }
            while (true) {
                skipWs()
                if (pos >= s.length || s[pos] != '"') fail("Expected string key")
                val key = readString()
                skipWs()
                if (pos >= s.length || s[pos] != ':') fail("Expected ':'")
                pos++
                if (map.containsKey(key)) fail("Duplicate key \"$key\"")
                map[key] = readValue()
                skipWs()
                if (pos >= s.length) fail("Unterminated object")
                when (s[pos]) {
                    ',' -> { pos++; skipWs(); if (pos < s.length && s[pos] == '}') { pos++; return map } }
                    '}' -> { pos++; return map }
                    else -> fail("Expected ',' or '}'")
                }
            }
        }

        private fun readArray(): List<Any?> {
            val list = ArrayList<Any?>()
            pos++ // [
            skipWs()
            if (pos < s.length && s[pos] == ']') { pos++; return list }
            while (true) {
                list.add(readValue())
                skipWs()
                if (pos >= s.length) fail("Unterminated array")
                when (s[pos]) {
                    ',' -> { pos++; skipWs(); if (pos < s.length && s[pos] == ']') { pos++; return list } }
                    ']' -> { pos++; return list }
                    else -> fail("Expected ',' or ']'")
                }
            }
        }

        private fun readString(): String {
            pos++ // opening quote
            val sb = StringBuilder()
            while (true) {
                if (pos >= s.length) fail("Unterminated string")
                val c = s[pos++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= s.length) fail("Bad escape")
                        when (val e = s[pos++]) {
                            '"' -> sb.append('"'); '\\' -> sb.append('\\'); '/' -> sb.append('/')
                            'b' -> sb.append('\b'); 'f' -> sb.append('\u000C'); 'n' -> sb.append('\n')
                            'r' -> sb.append('\r'); 't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > s.length) fail("Bad unicode escape")
                                val hex = s.substring(pos, pos + 4)
                                sb.append(hex.toIntOrNull(16)?.toChar() ?: fail("Bad unicode escape"))
                                pos += 4
                            }
                            else -> fail("Bad escape '\\$e'")
                        }
                    }
                    else -> sb.append(c)
                }
            }
        }

        private fun readNumber(): Double {
            val start = pos
            if (s[pos] == '-') pos++
            while (pos < s.length && (s[pos].isDigit() || s[pos] == '.' || s[pos] == 'e' || s[pos] == 'E' || s[pos] == '+' || s[pos] == '-')) pos++
            return s.substring(start, pos).toDoubleOrNull() ?: fail("Bad number")
        }
    }
}

class JsonError(message: String) : RuntimeException(message)

/** Typed, error-reporting view of a JSON object. `where` names the file/field for messages. */
class JObj(val map: Map<String, Any?>, val where: String) {
    fun has(key: String) = map.containsKey(key) && map[key] != null

    private fun req(key: String): Any = map[key] ?: throw JsonError("$where: missing \"$key\"")

    fun str(key: String): String = req(key) as? String ?: throw JsonError("$where.$key: expected string")
    fun str(key: String, def: String): String = if (has(key)) str(key) else def

    fun num(key: String): Double = req(key) as? Double ?: throw JsonError("$where.$key: expected number")
    fun int(key: String): Int = num(key).toInt()
    fun int(key: String, def: Int): Int = if (has(key)) int(key) else def
    fun float(key: String): Float = num(key).toFloat()
    fun float(key: String, def: Float): Float = if (has(key)) float(key) else def

    fun bool(key: String, def: Boolean): Boolean =
        if (has(key)) (map[key] as? Boolean ?: throw JsonError("$where.$key: expected boolean")) else def

    @Suppress("UNCHECKED_CAST")
    fun obj(key: String): JObj = JObj(req(key) as? Map<String, Any?> ?: throw JsonError("$where.$key: expected object"), "$where.$key")
    fun objOrNull(key: String): JObj? = if (has(key)) obj(key) else null

    @Suppress("UNCHECKED_CAST")
    fun arr(key: String): JArr = JArr(req(key) as? List<Any?> ?: throw JsonError("$where.$key: expected array"), "$where.$key")
    fun arrOrEmpty(key: String): JArr = if (has(key)) arr(key) else JArr(emptyList(), "$where.$key")
}

class JArr(val list: List<Any?>, val where: String) {
    val size get() = list.size
    private fun at(i: Int): Any = list.getOrNull(i) ?: throw JsonError("$where[$i]: missing")
    fun int(i: Int): Int = (at(i) as? Double ?: throw JsonError("$where[$i]: expected number")).toInt()
    fun float(i: Int): Float = (at(i) as? Double ?: throw JsonError("$where[$i]: expected number")).toFloat()
    fun str(i: Int): String = at(i) as? String ?: throw JsonError("$where[$i]: expected string")

    @Suppress("UNCHECKED_CAST")
    fun obj(i: Int): JObj = JObj(at(i) as? Map<String, Any?> ?: throw JsonError("$where[$i]: expected object"), "$where[$i]")

    @Suppress("UNCHECKED_CAST")
    fun arr(i: Int): JArr = JArr(at(i) as? List<Any?> ?: throw JsonError("$where[$i]: expected array"), "$where[$i]")

    inline fun <T> map(f: (Int) -> T): List<T> = List(size) { f(it) }
}
