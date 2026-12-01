package com.example.cghesap.engine.base

import com.example.cghesap.engine.core.*

enum class WordSize(val bits: Int, val mask: Long) {
    BIT_8(8, 0xFFL),
    BIT_16(16, 0xFFFFL),
    BIT_32(32, 0xFFFFFFFFL),
    BIT_64(64, -1L)
}

data class BaseSnapshot(
    val decSigned: String,
    val decUnsigned: String,
    val hex: String,
    val bin: String,
    val oct: String,
    val grayCode: String,
    val bcd: String,
    val zeroFlag: Boolean,
    val negativeFlag: Boolean
)

data class Ieee754Breakdown(
    val signBit: Int,
    val exponentBits: String,
    val exponentUnbiased: Int,
    val mantissaBits: String,
    val hex: String
)

object BaseAndLogicEngine {

    fun maskValue(v: Long, size: WordSize): Long = v and size.mask

    fun toSigned(v: Long, size: WordSize): Long {
        val masked = maskValue(v, size)
        return when (size) {
            WordSize.BIT_8 -> masked.toByte().toLong()
            WordSize.BIT_16 -> masked.toShort().toLong()
            WordSize.BIT_32 -> masked.toInt().toLong()
            WordSize.BIT_64 -> masked
        }
    }

    fun snapshot(v: Long, size: WordSize = WordSize.BIT_32): BaseSnapshot {
        val m = maskValue(v, size)
        val signed = toSigned(v, size)
        val unsignedStr = java.lang.Long.toUnsignedString(m)
        val hexDigits = size.bits / 4
        val hex = java.lang.Long.toUnsignedString(m, 16).uppercase().padStart(hexDigits, '0')
        val bin = java.lang.Long.toUnsignedString(m, 2).padStart(minOf(size.bits, 32), '0')
        val oct = java.lang.Long.toUnsignedString(m, 8)
        val gray = m xor (m ushr 1)
        val grayStr = java.lang.Long.toUnsignedString(gray, 2)
        val bcd = toBcd(kotlin.math.abs(signed))
        return BaseSnapshot(
            decSigned = signed.toString(),
            decUnsigned = unsignedStr,
            hex = hex,
            bin = bin,
            oct = oct,
            grayCode = grayStr,
            bcd = bcd,
            zeroFlag = m == 0L,
            negativeFlag = signed < 0L
        )
    }

    fun convertBase(input: String, fromBase: Int, toBase: Int): String {
        if (fromBase !in 2..36 || toBase !in 2..36) throw CalcException(CalcErrorType.ARGUMENT, "Taban 2..36 olmalı")
        val bi = try { java.math.BigInteger(input.trim(), fromBase) } catch (_: NumberFormatException) {
            throw CalcException(CalcErrorType.SYNTAX, "Geçersiz taban-$fromBase sayısı")
        }
        return bi.toString(toBase).uppercase()
    }

    fun bitOp(op: String, a: Long, b: Long = 0L, size: WordSize = WordSize.BIT_32): Long {
        val ma = maskValue(a, size); val mb = maskValue(b, size)
        val res = when (op.lowercase()) {
            "and" -> ma and mb
            "or" -> ma or mb
            "xor" -> ma xor mb
            "xnor" -> (ma xor mb).inv()
            "nand" -> (ma and mb).inv()
            "nor" -> (ma or mb).inv()
            "not" -> ma.inv()
            "neg" -> -toSigned(ma, size)
            "shl", "<<" -> ma shl (b.toInt() and 63)
            "shr", ">>" -> toSigned(ma, size) shr (b.toInt() and 63)
            "ushr", ">>>" -> ma ushr (b.toInt() and 63)
            "rol" -> {
                val shift = ((b.toInt() % size.bits) + size.bits) % size.bits
                (ma shl shift) or (ma ushr (size.bits - shift))
            }
            "ror" -> {
                val shift = ((b.toInt() % size.bits) + size.bits) % size.bits
                (ma ushr shift) or (ma shl (size.bits - shift))
            }
            else -> throw CalcException(CalcErrorType.SYNTAX)
        }
        return maskValue(res, size)
    }

    fun toBcd(n: Long): String = n.toString().map { ch ->
        (ch - '0').toString(2).padStart(4, '0')
    }.joinToString(" ")

    fun swapEndian32(v: Int): Int = Integer.reverseBytes(v)

    fun ieee754Float(value: Float): Ieee754Breakdown {
        val bits = java.lang.Float.floatToRawIntBits(value)
        val sign = (bits ushr 31) and 1
        val exp = (bits ushr 23) and 0xFF
        val mant = bits and 0x7FFFFF
        return Ieee754Breakdown(
            signBit = sign,
            exponentBits = exp.toString(2).padStart(8, '0'),
            exponentUnbiased = exp - 127,
            mantissaBits = mant.toString(2).padStart(23, '0'),
            hex = Integer.toHexString(bits).uppercase().padStart(8, '0')
        )
    }

    /** Generates Boolean truth table for variables A, B, [C, D] */
    fun truthTable(expr: String, vars: List<String>): List<Pair<List<Int>, Int>> {
        val n = vars.size.coerceIn(1, 4)
        val rows = 1 shl n
        val out = mutableListOf<Pair<List<Int>, Int>>()
        val tokens = Lexer(expr).tokenize()
        val ast = Parser(tokens, false).parse()
        for (mask in 0 until rows) {
            val vals = (0 until n).map { bit -> (mask shr (n - 1 - bit)) and 1 }
            val ctx = EvalContext()
            vars.take(n).forEachIndexed { i, v ->
                ctx.setVariable(v, CalcValue.RealVal(java.math.BigDecimal.valueOf(vals[i].toLong())))
            }
            val res = Evaluator(ctx).eval(ast, 0).asDouble()
            out.add(vals to if (res != 0.0) 1 else 0)
        }
        return out
    }

    /** Sum-of-Products simplified string from truth table minterms (K-Map reduction) */
    fun simplifyBooleanSop(vars: List<String>, table: List<Pair<List<Int>, Int>>): String {
        val minterms = table.filter { it.second == 1 }.map { it.first }
        if (minterms.isEmpty()) return "0"
        if (minterms.size == table.size) return "1"
        // Quine-McCluskey one-pass adjacent combining
        var groups = minterms.map { row -> row.map { it.toString() } }.toSet()
        val primes = mutableSetOf<List<String>>()
        while (groups.isNotEmpty()) {
            val next = mutableSetOf<List<String>>()
            val used = mutableSetOf<List<String>>()
            val list = groups.toList()
            for (i in list.indices) {
                for (j in i + 1 until list.size) {
                    var diffs = 0; var diffIdx = -1
                    for (k in list[i].indices) {
                        if (list[i][k] != list[j][k]) { diffs++; diffIdx = k }
                    }
                    if (diffs == 1) {
                        used.add(list[i]); used.add(list[j])
                        val merged = list[i].toMutableList().also { it[diffIdx] = "-" }
                        next.add(merged)
                    }
                }
            }
            for (g in list) if (g !in used) primes.add(g)
            groups = next
        }
        return primes.joinToString(" + ") { term ->
            val lits = term.mapIndexedNotNull { idx, c ->
                when (c) { "1" -> vars[idx]; "0" -> "${vars[idx]}'"; else -> null }
            }
            if (lits.isEmpty()) "1" else lits.joinToString("·")
        }
    }
}
