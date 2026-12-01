package com.example.cghesap.engine.matrix

import com.example.cghesap.engine.core.*
import kotlin.math.*

data class LinearSystemSolution(
    val status: String, // "UNIQUE", "INFINITE", "NONE"
    val solution: List<Double> = emptyList(),
    val parametricDescription: String = "",
    val steps: List<String> = emptyList()
)

data class LuDecomposition(val l: CalcValue.MatrixVal, val u: CalcValue.MatrixVal, val p: IntArray)
data class QrDecomposition(val q: CalcValue.MatrixVal, val r: CalcValue.MatrixVal)

object MatrixEngine {

    private const val EPS = 1e-10

    fun identity(n: Int): CalcValue.MatrixVal {
        if (n !in 1..50) throw CalcException(CalcErrorType.DIMENSION, "Matris boyutu 1..50 olmalı")
        return CalcValue.MatrixVal(n, n, List(n) { r -> List(n) { c -> if (r == c) 1.0 else 0.0 } })
    }

    fun zeros(rows: Int, cols: Int): CalcValue.MatrixVal =
        CalcValue.MatrixVal(rows, cols, List(rows) { List(cols) { 0.0 } })

    fun add(a: CalcValue.MatrixVal, b: CalcValue.MatrixVal): CalcValue.MatrixVal {
        if (a.rows != b.rows || a.cols != b.cols) throw CalcException(CalcErrorType.DIMENSION)
        return CalcValue.MatrixVal(a.rows, a.cols, List(a.rows) { r -> List(a.cols) { c -> a.data[r][c] + b.data[r][c] } })
    }

    fun subtract(a: CalcValue.MatrixVal, b: CalcValue.MatrixVal): CalcValue.MatrixVal {
        if (a.rows != b.rows || a.cols != b.cols) throw CalcException(CalcErrorType.DIMENSION)
        return CalcValue.MatrixVal(a.rows, a.cols, List(a.rows) { r -> List(a.cols) { c -> a.data[r][c] - b.data[r][c] } })
    }

    fun scale(a: CalcValue.MatrixVal, s: Double): CalcValue.MatrixVal =
        CalcValue.MatrixVal(a.rows, a.cols, a.data.map { row -> row.map { it * s } })

    fun hadamard(a: CalcValue.MatrixVal, b: CalcValue.MatrixVal): CalcValue.MatrixVal {
        if (a.rows != b.rows || a.cols != b.cols) throw CalcException(CalcErrorType.DIMENSION)
        return CalcValue.MatrixVal(a.rows, a.cols, List(a.rows) { r -> List(a.cols) { c -> a.data[r][c] * b.data[r][c] } })
    }

    fun multiply(a: CalcValue.MatrixVal, b: CalcValue.MatrixVal): CalcValue.MatrixVal {
        if (a.cols != b.rows) throw CalcException(CalcErrorType.DIMENSION, "Çarpım için sütun=satır olmalı")
        val res = Array(a.rows) { DoubleArray(b.cols) }
        for (i in 0 until a.rows) {
            for (k in 0 until a.cols) {
                val aik = a.data[i][k]
                if (aik == 0.0) continue
                for (j in 0 until b.cols) res[i][j] += aik * b.data[k][j]
            }
        }
        return CalcValue.MatrixVal(a.rows, b.cols, res.map { it.toList() })
    }

    fun transpose(a: CalcValue.MatrixVal): CalcValue.MatrixVal =
        CalcValue.MatrixVal(a.cols, a.rows, List(a.cols) { c -> List(a.rows) { r -> a.data[r][c] } })

    fun trace(a: CalcValue.MatrixVal): Double {
        if (a.rows != a.cols) throw CalcException(CalcErrorType.DIMENSION, "Kare matris gerekir")
        return (0 until a.rows).sumOf { a.data[it][it] }
    }

    fun power(a: CalcValue.MatrixVal, exp: Int): CalcValue.MatrixVal {
        if (a.rows != a.cols) throw CalcException(CalcErrorType.DIMENSION)
        if (exp == 0) return identity(a.rows)
        if (exp < 0) return power(inverse(a), -exp)
        var res = identity(a.rows)
        var base = a
        var e = exp
        while (e > 0) {
            if ((e and 1) == 1) res = multiply(res, base)
            e = e shr 1
            if (e > 0) base = multiply(base, base)
        }
        return res
    }

    fun determinant(a: CalcValue.MatrixVal): Double {
        if (a.rows != a.cols) throw CalcException(CalcErrorType.DIMENSION, "Determinant için kare matris gerekir")
        val n = a.rows
        val m = Array(n) { r -> DoubleArray(n) { c -> a.data[r][c] } }
        var det = 1.0
        for (col in 0 until n) {
            var pivot = col
            for (r in col + 1 until n) if (abs(m[r][col]) > abs(m[pivot][col])) pivot = r
            if (abs(m[pivot][col]) < 1e-14) return 0.0
            if (pivot != col) {
                val tmp = m[col]; m[col] = m[pivot]; m[pivot] = tmp
                det = -det
            }
            det *= m[col][col]
            for (r in col + 1 until n) {
                val factor = m[r][col] / m[col][col]
                for (c in col until n) m[r][c] -= factor * m[col][c]
            }
        }
        return det
    }

    fun inverse(a: CalcValue.MatrixVal): CalcValue.MatrixVal {
        if (a.rows != a.cols) throw CalcException(CalcErrorType.DIMENSION, "Ters için kare matris gerekir")
        val n = a.rows
        val aug = Array(n) { r ->
            DoubleArray(2 * n) { c ->
                if (c < n) a.data[r][c] else if (c - n == r) 1.0 else 0.0
            }
        }
        for (col in 0 until n) {
            var pivot = col
            for (r in col + 1 until n) if (abs(aug[r][col]) > abs(aug[pivot][col])) pivot = r
            if (abs(aug[pivot][col]) < 1e-13) throw CalcException(CalcErrorType.MATH, "Tekil matris (det = 0)")
            if (pivot != col) {
                val tmp = aug[col]; aug[col] = aug[pivot]; aug[pivot] = tmp
            }
            val div = aug[col][col]
            for (c in 0 until 2 * n) aug[col][c] /= div
            for (r in 0 until n) {
                if (r == col) continue
                val f = aug[r][col]
                if (f != 0.0) {
                    for (c in 0 until 2 * n) aug[r][c] -= f * aug[col][c]
                }
            }
        }
        return CalcValue.MatrixVal(n, n, List(n) { r -> List(n) { c -> aug[r][n + c] } })
    }

    fun rrefWithSteps(a: CalcValue.MatrixVal): Pair<CalcValue.MatrixVal, List<String>> {
        val m = Array(a.rows) { r -> DoubleArray(a.cols) { c -> a.data[r][c] } }
        val steps = mutableListOf<String>()
        var lead = 0
        for (r in 0 until a.rows) {
            if (lead >= a.cols) break
            var i = r
            while (abs(m[i][lead]) < EPS) {
                i++
                if (i == a.rows) {
                    i = r
                    lead++
                    if (lead == a.cols) return CalcValue.MatrixVal(a.rows, a.cols, m.map { it.toList() }) to steps
                }
            }
            if (i != r) {
                val tmp = m[i]; m[i] = m[r]; m[r] = tmp
                steps.add("R${r + 1} ↔ R${i + 1}")
            }
            val lv = m[r][lead]
            if (abs(lv - 1.0) > EPS) {
                for (c in 0 until a.cols) m[r][c] /= lv
                steps.add("R${r + 1} ← R${r + 1} / ${NumberFormatter.formatDoubleShort(lv)}")
            }
            for (k in 0 until a.rows) {
                if (k != r && abs(m[k][lead]) > EPS) {
                    val f = m[k][lead]
                    for (c in 0 until a.cols) m[k][c] -= f * m[r][c]
                    steps.add("R${k + 1} ← R${k + 1} − (${NumberFormatter.formatDoubleShort(f)})·R${r + 1}")
                }
            }
            lead++
        }
        return CalcValue.MatrixVal(a.rows, a.cols, m.map { row -> row.map { if (abs(it) < 1e-12) 0.0 else it } }) to steps
    }

    fun rank(a: CalcValue.MatrixVal): Int {
        val (rref, _) = rrefWithSteps(a)
        return rref.data.count { row -> row.any { abs(it) > EPS } }
    }

    fun frobeniusNorm(a: CalcValue.MatrixVal): Double =
        sqrt(a.data.sumOf { row -> row.sumOf { it * it } })

    fun norm1(a: CalcValue.MatrixVal): Double =
        (0 until a.cols).maxOfOrNull { c -> (0 until a.rows).sumOf { r -> abs(a.data[r][c]) } } ?: 0.0

    fun normInf(a: CalcValue.MatrixVal): Double =
        a.data.maxOfOrNull { row -> row.sumOf { abs(it) } } ?: 0.0

    fun luDecompose(a: CalcValue.MatrixVal): LuDecomposition {
        if (a.rows != a.cols) throw CalcException(CalcErrorType.DIMENSION)
        val n = a.rows
        val u = Array(n) { r -> DoubleArray(n) { c -> a.data[r][c] } }
        val l = Array(n) { r -> DoubleArray(n) { c -> if (r == c) 1.0 else 0.0 } }
        val p = IntArray(n) { it }
        for (k in 0 until n) {
            var piv = k
            for (i in k + 1 until n) if (abs(u[i][k]) > abs(u[piv][k])) piv = i
            if (piv != k) {
                val tu = u[k]; u[k] = u[piv]; u[piv] = tu
                val tp = p[k]; p[k] = p[piv]; p[piv] = tp
                for (j in 0 until k) { val tl = l[k][j]; l[k][j] = l[piv][j]; l[piv][j] = tl }
            }
            if (abs(u[k][k]) < EPS) continue
            for (i in k + 1 until n) {
                l[i][k] = u[i][k] / u[k][k]
                for (j in k until n) u[i][j] -= l[i][k] * u[k][j]
            }
        }
        return LuDecomposition(
            CalcValue.MatrixVal(n, n, l.map { it.toList() }),
            CalcValue.MatrixVal(n, n, u.map { it.toList() }),
            p
        )
    }

    fun qrDecompose(a: CalcValue.MatrixVal): QrDecomposition {
        val m = a.rows; val n = a.cols
        val q = Array(m) { DoubleArray(n) }
        val r = Array(n) { DoubleArray(n) }
        val v = Array(n) { c -> DoubleArray(m) { row -> a.data[row][c] } }
        for (j in 0 until n) {
            val u = v[j].clone()
            for (i in 0 until j) {
                var dot = 0.0
                for (k in 0 until m) dot += q[k][i] * u[k]
                r[i][j] = dot
                for (k in 0 until m) u[k] -= dot * q[k][i]
            }
            val nrm = sqrt(u.sumOf { it * it })
            r[j][j] = nrm
            if (nrm > EPS) {
                for (k in 0 until m) q[k][j] = u[k] / nrm
            }
        }
        return QrDecomposition(
            CalcValue.MatrixVal(m, n, q.map { it.toList() }),
            CalcValue.MatrixVal(n, n, r.map { it.toList() })
        )
    }

    fun cholesky(a: CalcValue.MatrixVal): CalcValue.MatrixVal {
        if (a.rows != a.cols) throw CalcException(CalcErrorType.DIMENSION)
        val n = a.rows
        val l = Array(n) { DoubleArray(n) }
        for (i in 0 until n) {
            for (j in 0..i) {
                var sum = 0.0
                for (k in 0 until j) sum += l[i][k] * l[j][k]
                if (i == j) {
                    val d = a.data[i][i] - sum
                    if (d <= 0.0) throw CalcException(CalcErrorType.DOMAIN, "Matris pozitif tanımlı değil")
                    l[i][j] = sqrt(d)
                } else {
                    l[i][j] = (a.data[i][j] - sum) / l[j][j]
                }
            }
        }
        return CalcValue.MatrixVal(n, n, l.map { it.toList() })
    }

    /** Real eigenvalues via QR iteration */
    fun eigenvalues(a: CalcValue.MatrixVal, maxIter: Int = 120): List<Double> {
        if (a.rows != a.cols) throw CalcException(CalcErrorType.DIMENSION)
        var cur = a
        repeat(maxIter) {
            val qr = qrDecompose(cur)
            cur = multiply(qr.r, qr.q)
        }
        return (0 until a.rows).map { cur.data[it][it] }
    }

    /** Solve Ax = b with classification (UNIQUE / INFINITE / NONE) */
    fun solveLinearSystem(a: CalcValue.MatrixVal, b: List<Double>): LinearSystemSolution {
        if (a.rows != b.size) throw CalcException(CalcErrorType.DIMENSION)
        val augData = a.data.mapIndexed { r, row -> row + b[r] }
        val aug = CalcValue.MatrixVal(a.rows, a.cols + 1, augData)
        val (rref, steps) = rrefWithSteps(aug)
        val nVars = a.cols
        val pivotCols = mutableListOf<Int>()
        for (r in 0 until rref.rows) {
            val firstNonZero = (0 until nVars).firstOrNull { abs(rref.data[r][it]) > EPS }
            if (firstNonZero == null) {
                if (abs(rref.data[r][nVars]) > EPS) {
                    return LinearSystemSolution("NONE", emptyList(), "Çözüm yok (tutarsız sistem)", steps)
                }
            } else {
                pivotCols.add(firstNonZero)
            }
        }
        if (pivotCols.size < nVars) {
            return LinearSystemSolution(
                "INFINITE",
                emptyList(),
                "Sonsuz çözüm (${nVars - pivotCols.size} serbest değişken)",
                steps
            )
        }
        val sol = DoubleArray(nVars)
        for (r in pivotCols.indices) sol[pivotCols[r]] = rref.data[r][nVars]
        return LinearSystemSolution("UNIQUE", sol.toList(), "", steps)
    }
}

object VectorEngine {
    fun add(a: CalcValue.VectorVal, b: CalcValue.VectorVal): CalcValue.VectorVal {
        if (a.components.size != b.components.size) throw CalcException(CalcErrorType.DIMENSION)
        return CalcValue.VectorVal(a.components.zip(b.components) { x, y -> x + y })
    }

    fun subtract(a: CalcValue.VectorVal, b: CalcValue.VectorVal): CalcValue.VectorVal {
        if (a.components.size != b.components.size) throw CalcException(CalcErrorType.DIMENSION)
        return CalcValue.VectorVal(a.components.zip(b.components) { x, y -> x - y })
    }

    fun scale(a: CalcValue.VectorVal, s: Double): CalcValue.VectorVal =
        CalcValue.VectorVal(a.components.map { it * s })

    fun dot(a: CalcValue.VectorVal, b: CalcValue.VectorVal): Double {
        if (a.components.size != b.components.size) throw CalcException(CalcErrorType.DIMENSION)
        return a.components.zip(b.components) { x, y -> x * y }.sum()
    }

    fun cross(a: CalcValue.VectorVal, b: CalcValue.VectorVal): CalcValue.VectorVal {
        if (a.components.size != 3 || b.components.size != 3) throw CalcException(CalcErrorType.DIMENSION, "Çapraz çarpım 3B vektör ister")
        val (ax, ay, az) = a.components
        val (bx, by, bz) = b.components
        return CalcValue.VectorVal(listOf(ay * bz - az * by, az * bx - ax * bz, ax * by - ay * bx))
    }

    fun norm(a: CalcValue.VectorVal): Double = sqrt(a.components.sumOf { it * it })

    fun unit(a: CalcValue.VectorVal): CalcValue.VectorVal {
        val n = norm(a)
        if (n < 1e-14) throw CalcException(CalcErrorType.MATH, "Sıfır vektörün birim vektörü yok")
        return scale(a, 1.0 / n)
    }

    fun angle(a: CalcValue.VectorVal, b: CalcValue.VectorVal, unit: AngleUnit): Double {
        val denom = norm(a) * norm(b)
        if (denom < 1e-14) throw CalcException(CalcErrorType.MATH)
        val rad = acos((dot(a, b) / denom).coerceIn(-1.0, 1.0))
        return when (unit) {
            AngleUnit.DEG -> rad * 180.0 / PI
            AngleUnit.RAD -> rad
            AngleUnit.GRA -> rad * 200.0 / PI
        }
    }

    fun project(a: CalcValue.VectorVal, onto: CalcValue.VectorVal): CalcValue.VectorVal {
        val d = dot(onto, onto)
        if (d < 1e-14) throw CalcException(CalcErrorType.MATH)
        return scale(onto, dot(a, onto) / d)
    }

    fun tripleProduct(a: CalcValue.VectorVal, b: CalcValue.VectorVal, c: CalcValue.VectorVal): Double =
        dot(a, cross(b, c))
}
