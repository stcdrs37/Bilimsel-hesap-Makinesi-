package com.example.cghesap.engine.sheet

import com.example.cghesap.engine.core.*

/**
 * Cell-based Spreadsheet engine supporting A1..Z50 addressing, formulas (=A1+B1),
 * range functions (SUM, MEAN, MIN, MAX, MEDIAN, COUNT), and CSV import/export.
 */
class SpreadsheetEngine(val rows: Int = 20, val cols: Int = 8) {
    private val rawCells = mutableMapOf<String, String>()
    private val evalCache = mutableMapOf<String, Double>()

    fun setCell(ref: String, raw: String) {
        val key = ref.uppercase().trim()
        if (raw.isBlank()) rawCells.remove(key) else rawCells[key] = raw.trim()
        recalculateAll()
    }

    fun getRaw(ref: String): String = rawCells[ref.uppercase()] ?: ""
    fun getDisplay(ref: String): String {
        val key = ref.uppercase()
        val raw = rawCells[key] ?: return ""
        return if (raw.startsWith("=")) {
            evalCache[key]?.let { NumberFormatter.formatDoubleShort(it) } ?: "ERR"
        } else raw
    }

    fun getValue(ref: String): Double = evalCache[ref.uppercase()] ?: 0.0

    fun cellRef(row: Int, col: Int): String = "${('A' + col)}${row + 1}"

    fun recalculateAll() {
        evalCache.clear()
        for (key in rawCells.keys) {
            runCatching { evalCell(key, mutableSetOf()) }.onSuccess { evalCache[key] = it }
        }
    }

    private fun evalCell(ref: String, visiting: MutableSet<String>): Double {
        val key = ref.uppercase()
        evalCache[key]?.let { return it }
        if (key in visiting) throw CalcException(CalcErrorType.MATH, "Döngüsel referans: $key")
        val raw = rawCells[key] ?: return 0.0
        if (!raw.startsWith("=")) return raw.toDoubleOrNull() ?: 0.0
        visiting.add(key)
        var expr = raw.substring(1).trim()
        // Expand range functions SUM(A1:A5), MEAN(A1:B3), MIN, MAX, MEDIAN, COUNT
        val rangeFn = Regex("""(?i)(SUM|MEAN|AVG|MIN|MAX|MEDIAN|COUNT)\(([A-Z]+\d+):([A-Z]+\d+)\)""")
        expr = rangeFn.replace(expr) { m ->
            val fn = m.groupValues[1].uppercase()
            val vals = expandRange(m.groupValues[2], m.groupValues[3], visiting)
            val v = when (fn) {
                "SUM" -> vals.sum()
                "MEAN", "AVG" -> if (vals.isEmpty()) 0.0 else vals.average()
                "MIN" -> vals.minOrNull() ?: 0.0
                "MAX" -> vals.maxOrNull() ?: 0.0
                "COUNT" -> vals.size.toDouble()
                "MEDIAN" -> {
                    val s = vals.sorted()
                    if (s.isEmpty()) 0.0 else if (s.size % 2 == 1) s[s.size / 2] else (s[s.size / 2 - 1] + s[s.size / 2]) / 2.0
                }
                else -> 0.0
            }
            v.toString()
        }
        // Replace single cell references A1, B2, etc.
        val cellRefRx = Regex("""\b([A-Z]+)(\d+)\b""")
        expr = cellRefRx.replace(expr) { m ->
            val cRef = m.value.uppercase()
            evalCell(cRef, visiting).toString()
        }
        val res = Evaluator(EvalContext()).evaluate(expr, updateAns = false).value.asDouble()
        visiting.remove(key)
        evalCache[key] = res
        return res
    }

    private fun expandRange(startRef: String, endRef: String, visiting: MutableSet<String>): List<Double> {
        val (c1, r1) = parseRef(startRef)
        val (c2, r2) = parseRef(endRef)
        val out = mutableListOf<Double>()
        for (r in minOf(r1, r2)..maxOf(r1, r2)) {
            for (c in minOf(c1, c2)..maxOf(c1, c2)) {
                val ref = cellRef(r, c)
                if (rawCells.containsKey(ref)) out.add(evalCell(ref, visiting))
            }
        }
        return out
    }

    private fun parseRef(ref: String): Pair<Int, Int> {
        val col = ref.first().uppercaseChar() - 'A'
        val row = ref.drop(1).toInt() - 1
        return col to row
    }

    fun exportCsv(): String = (0 until rows).joinToString("\n") { r ->
        (0 until cols).joinToString(",") { c -> getDisplay(cellRef(r, c)) }
    }

    fun importCsv(csv: String) {
        rawCells.clear()
        csv.lines().take(rows).forEachIndexed { r, line ->
            line.split(",").take(cols).forEachIndexed { c, cell ->
                if (cell.isNotBlank()) rawCells[cellRef(r, c)] = cell.trim()
            }
        }
        recalculateAll()
    }
}
