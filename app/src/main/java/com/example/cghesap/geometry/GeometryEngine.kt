package com.example.cghesap.geometry

import com.example.cghesap.engine.core.*
import kotlin.math.*

data class GeoPoint(val x: Double, val y: Double, val label: String = "") {
    fun distTo(o: GeoPoint): Double = hypot(x - o.x, y - o.y)
    fun midpoint(o: GeoPoint): GeoPoint = GeoPoint((x + o.x) / 2.0, (y + o.y) / 2.0)
    fun translate(dx: Double, dy: Double) = GeoPoint(x + dx, y + dy, label)
    fun rotate(deg: Double, origin: GeoPoint = GeoPoint(0.0, 0.0)): GeoPoint {
        val rad = Math.toRadians(deg)
        val px = x - origin.x; val py = y - origin.y
        return GeoPoint(origin.x + px * cos(rad) - py * sin(rad), origin.y + px * sin(rad) + py * cos(rad), label)
    }
    fun scale(k: Double, origin: GeoPoint = GeoPoint(0.0, 0.0)) =
        GeoPoint(origin.x + (x - origin.x) * k, origin.y + (y - origin.y) * k, label)
    fun reflectX() = GeoPoint(x, -y, label)
    fun reflectY() = GeoPoint(-x, y, label)
}

data class GeoShapeResult(
    val name: String,
    val subType: String,
    val vertices: List<GeoPoint>, // 2D drawing polygon (empty for circle/ellipse)
    val radiusX: Double = 0.0,    // >0 for circle/ellipse
    val radiusY: Double = 0.0,
    val area: Double,
    val perimeter: Double,
    val volume: Double? = null,
    val surfaceArea: Double? = null,
    val anglesDeg: List<Double> = emptyList(),
    val sides: List<Double> = emptyList(),
    val properties: List<Pair<String, String>> = emptyList(),
    val is3D: Boolean = false
)

object GeometryEngine {

    // --- 2D Triangles ---
    fun triangleSSS(a: Double, b: Double, c: Double): GeoShapeResult {
        if (a <= 0 || b <= 0 || c <= 0 || a + b <= c || a + c <= b || b + c <= a) {
            throw CalcException(CalcErrorType.DOMAIN, "Üçgen eşitsizliği sağlanmıyor")
        }
        val s = (a + b + c) / 2.0
        val area = sqrt(max(0.0, s * (s - a) * (s - b) * (s - c)))
        val angA = Math.toDegrees(acos(((b * b + c * c - a * a) / (2 * b * c)).coerceIn(-1.0, 1.0)))
        val angB = Math.toDegrees(acos(((a * a + c * c - b * b) / (2 * a * c)).coerceIn(-1.0, 1.0)))
        val angC = 180.0 - angA - angB
        val sub = buildTriangleType(a, b, c, listOf(angA, angB, angC))
        val inradius = area / s
        val circumradius = (a * b * c) / (4.0 * area)
        val ha = 2.0 * area / a
        // Place vertices: B(0,0), C(a,0), A(c*cos(B), c*sin(B))
        val radB = Math.toRadians(angB)
        val verts = listOf(GeoPoint(0.0, 0.0, "B"), GeoPoint(a, 0.0, "C"), GeoPoint(c * cos(radB), c * sin(radB), "A"))
        return GeoShapeResult(
            name = "Üçgen",
            subType = sub,
            vertices = verts,
            area = area,
            perimeter = a + b + c,
            anglesDeg = listOf(angA, angB, angC),
            sides = listOf(a, b, c),
            properties = listOf(
                "Alan (Heron)" to fmt(area),
                "Çevre" to fmt(a + b + c),
                "Açılar" to "${fmt(angA)}°, ${fmt(angB)}°, ${fmt(angC)}°",
                "hₐ (Yükseklik)" to fmt(ha),
                "İçteğet r" to fmt(inradius),
                "Çevrel R" to fmt(circumradius)
            )
        )
    }

    fun triangleSAS(a: Double, angleCDeg: Double, b: Double): GeoShapeResult {
        val c = sqrt(a * a + b * b - 2 * a * b * cos(Math.toRadians(angleCDeg)))
        return triangleSSS(a, b, c)
    }

    fun triangleASA(angADeg: Double, sideC: Double, angBDeg: Double): GeoShapeResult {
        val angCDeg = 180.0 - angADeg - angBDeg
        if (angCDeg <= 0) throw CalcException(CalcErrorType.DOMAIN, "Açı toplamı < 180° olmalı")
        val a = sideC * sin(Math.toRadians(angADeg)) / sin(Math.toRadians(angCDeg))
        val b = sideC * sin(Math.toRadians(angBDeg)) / sin(Math.toRadians(angCDeg))
        return triangleSSS(a, b, sideC)
    }

    private fun buildTriangleType(a: Double, b: Double, c: Double, angles: List<Double>): String {
        val sideKind = when {
            abs(a - b) < 1e-6 && abs(b - c) < 1e-6 -> "Eşkenar"
            abs(a - b) < 1e-6 || abs(b - c) < 1e-6 || abs(a - c) < 1e-6 -> "İkizkenar"
            else -> "Çeşitkenar"
        }
        val maxA = angles.max()
        val angKind = when {
            abs(maxA - 90.0) < 0.1 -> "Dik"
            maxA > 90.0 -> "Geniş Açılı"
            else -> "Dar Açılı"
        }
        return "$sideKind $angKind Üçgen"
    }

    // --- Quadrilaterals ---
    fun square(side: Double): GeoShapeResult = rectangle(side, side).copy(name = "Kare", subType = "Kare")

    fun rectangle(w: Double, h: Double): GeoShapeResult {
        if (w <= 0 || h <= 0) throw CalcException(CalcErrorType.DOMAIN)
        val diag = hypot(w, h)
        return GeoShapeResult(
            name = "Dikdörtgen", subType = if (abs(w - h) < 1e-6) "Kare" else "Dikdörtgen",
            vertices = listOf(GeoPoint(0.0, 0.0, "A"), GeoPoint(w, 0.0, "B"), GeoPoint(w, h, "C"), GeoPoint(0.0, h, "D")),
            area = w * h, perimeter = 2 * (w + h),
            anglesDeg = listOf(90.0, 90.0, 90.0, 90.0), sides = listOf(w, h, w, h),
            properties = listOf("Alan" to fmt(w * h), "Çevre" to fmt(2 * (w + h)), "Köşegen" to fmt(diag))
        )
    }

    fun parallelogram(base: Double, side: Double, angleDeg: Double): GeoShapeResult {
        val rad = Math.toRadians(angleDeg)
        val h = side * sin(rad); val dx = side * cos(rad)
        val area = base * h
        return GeoShapeResult(
            name = "Paralelkenar", subType = "Paralelkenar",
            vertices = listOf(GeoPoint(0.0, 0.0, "A"), GeoPoint(base, 0.0, "B"), GeoPoint(base + dx, h, "C"), GeoPoint(dx, h, "D")),
            area = area, perimeter = 2 * (base + side),
            anglesDeg = listOf(angleDeg, 180 - angleDeg, angleDeg, 180 - angleDeg),
            sides = listOf(base, side, base, side),
            properties = listOf("Alan" to fmt(area), "Çevre" to fmt(2 * (base + side)), "Yükseklik" to fmt(h))
        )
    }

    fun rhombus(d1: Double, d2: Double): GeoShapeResult {
        val side = hypot(d1 / 2, d2 / 2)
        val area = d1 * d2 / 2.0
        return GeoShapeResult(
            name = "Eşkenar Dörtgen", subType = "Eşkenar Dörtgen",
            vertices = listOf(GeoPoint(0.0, -d2 / 2, "A"), GeoPoint(d1 / 2, 0.0, "B"), GeoPoint(0.0, d2 / 2, "C"), GeoPoint(-d1 / 2, 0.0, "D")),
            area = area, perimeter = 4 * side,
            sides = listOf(side, side, side, side),
            properties = listOf("Alan" to fmt(area), "Çevre" to fmt(4 * side), "Kenar" to fmt(side))
        )
    }

    fun trapezoid(a: Double, b: Double, h: Double): GeoShapeResult {
        val dx = (a - b) / 2.0
        val leg = hypot(dx, h)
        val area = (a + b) * h / 2.0
        return GeoShapeResult(
            name = "Yamuk", subType = "İkizkenar Yamuk",
            vertices = listOf(GeoPoint(0.0, 0.0, "A"), GeoPoint(a, 0.0, "B"), GeoPoint(a - dx, h, "C"), GeoPoint(dx, h, "D")),
            area = area, perimeter = a + b + 2 * leg,
            sides = listOf(a, leg, b, leg),
            properties = listOf("Alan" to fmt(area), "Çevre" to fmt(a + b + 2 * leg), "Yan kenar" to fmt(leg))
        )
    }

    // --- Regular Polygon (5..12 sides) ---
    fun regularPolygon(n: Int, side: Double): GeoShapeResult {
        if (n !in 3..12 || side <= 0) throw CalcException(CalcErrorType.DOMAIN)
        val r = side / (2.0 * sin(PI / n))
        val apothem = side / (2.0 * tan(PI / n))
        val perim = n * side
        val area = 0.5 * perim * apothem
        val interior = (n - 2) * 180.0 / n
        val diags = n * (n - 3) / 2
        val verts = (0 until n).map { k ->
            val ang = 2 * PI * k / n - PI / 2
            GeoPoint(r * cos(ang), r * sin(ang), ('A' + k).toString())
        }
        return GeoShapeResult(
            name = "Düzgün $n-gen", subType = "Düzgün $n-gen",
            vertices = verts, area = area, perimeter = perim,
            anglesDeg = List(n) { interior }, sides = List(n) { side },
            properties = listOf(
                "Alan" to fmt(area), "Çevre" to fmt(perim),
                "İç Açı" to "${fmt(interior)}°", "Köşegen Sayısı" to "$diags",
                "Apotem" to fmt(apothem), "Çevrel R" to fmt(r)
            )
        )
    }

    // --- Circle / Sector / Ellipse ---
    fun circle(r: Double, sectorAngleDeg: Double = 360.0): GeoShapeResult {
        if (r <= 0) throw CalcException(CalcErrorType.DOMAIN)
        val area = PI * r * r
        val circ = 2 * PI * r
        val frac = sectorAngleDeg.coerceIn(0.0, 360.0) / 360.0
        val arcLen = circ * frac
        val sectorArea = area * frac
        return GeoShapeResult(
            name = "Çember / Daire", subType = "r = ${fmt(r)}",
            vertices = emptyList(), radiusX = r, radiusY = r,
            area = area, perimeter = circ,
            properties = listOf(
                "Daire Alanı" to "${fmt(area)} (${fmt(r * r)}π)",
                "Çevre" to "${fmt(circ)} (${fmt(2 * r)}π)",
                "Yay (${fmt(sectorAngleDeg)}°)" to fmt(arcLen),
                "Dilim Alanı" to fmt(sectorArea)
            )
        )
    }

    fun ellipse(a: Double, b: Double): GeoShapeResult {
        if (a <= 0 || b <= 0) throw CalcException(CalcErrorType.DOMAIN)
        val area = PI * a * b
        // Ramanujan perimeter approximation
        val h = ((a - b) / (a + b)).pow(2)
        val perim = PI * (a + b) * (1.0 + 3 * h / (10 + sqrt(4 - 3 * h)))
        return GeoShapeResult(
            name = "Elips", subType = "a=${fmt(a)}, b=${fmt(b)}",
            vertices = emptyList(), radiusX = a, radiusY = b,
            area = area, perimeter = perim,
            properties = listOf("Alan" to fmt(area), "Çevre (yaklaşık)" to fmt(perim))
        )
    }

    // --- 3D Solids ---
    fun solid3D(kind: String, p1: Double, p2: Double = p1, p3: Double = p1): GeoShapeResult {
        return when (kind.lowercase()) {
            "küp", "cube" -> {
                val vol = p1.pow(3); val sa = 6 * p1 * p1; val diag = p1 * sqrt(3.0)
                GeoShapeResult("Küp", "a=${fmt(p1)}", emptyList(), area = sa, perimeter = 12 * p1, volume = vol, surfaceArea = sa,
                    properties = listOf("Hacim" to fmt(vol), "Yüzey Alanı" to fmt(sa), "Cisim Köşegeni" to fmt(diag)), is3D = true)
            }
            "prizma", "prism" -> {
                val vol = p1 * p2 * p3; val sa = 2 * (p1 * p2 + p2 * p3 + p1 * p3); val diag = sqrt(p1 * p1 + p2 * p2 + p3 * p3)
                GeoShapeResult("Dikdörtgenler Prizması", "${fmt(p1)}×${fmt(p2)}×${fmt(p3)}", emptyList(), area = sa, perimeter = 4 * (p1 + p2 + p3),
                    volume = vol, surfaceArea = sa,
                    properties = listOf("Hacim" to fmt(vol), "Yüzey Alanı" to fmt(sa), "Köşegen" to fmt(diag)), is3D = true)
            }
            "silindir", "cylinder" -> {
                val vol = PI * p1 * p1 * p2; val sa = 2 * PI * p1 * (p1 + p2)
                GeoShapeResult("Silindir", "r=${fmt(p1)}, h=${fmt(p2)}", emptyList(), area = sa, perimeter = 2 * PI * p1, volume = vol, surfaceArea = sa,
                    properties = listOf("Hacim" to fmt(vol), "Yüzey Alanı" to fmt(sa), "Yanal Alan" to fmt(2 * PI * p1 * p2)), is3D = true)
            }
            "koni", "cone" -> {
                val l = hypot(p1, p2); val vol = PI * p1 * p1 * p2 / 3.0; val sa = PI * p1 * (p1 + l)
                GeoShapeResult("Koni", "r=${fmt(p1)}, h=${fmt(p2)}", emptyList(), area = sa, perimeter = 2 * PI * p1, volume = vol, surfaceArea = sa,
                    properties = listOf("Hacim" to fmt(vol), "Yüzey Alanı" to fmt(sa), "Ana Doğru l" to fmt(l)), is3D = true)
            }
            "küre", "sphere" -> {
                val vol = 4.0 / 3.0 * PI * p1.pow(3); val sa = 4 * PI * p1 * p1
                GeoShapeResult("Küre", "r=${fmt(p1)}", emptyList(), area = sa, perimeter = 2 * PI * p1, volume = vol, surfaceArea = sa,
                    properties = listOf("Hacim" to fmt(vol), "Yüzey Alanı" to fmt(sa)), is3D = true)
            }
            else -> { // Square Pyramid
                val slant = hypot(p1 / 2.0, p2); val vol = p1 * p1 * p2 / 3.0; val sa = p1 * p1 + 2 * p1 * slant
                GeoShapeResult("Kare Piramit", "a=${fmt(p1)}, h=${fmt(p2)}", emptyList(), area = sa, perimeter = 4 * p1, volume = vol, surfaceArea = sa,
                    properties = listOf("Hacim" to fmt(vol), "Yüzey Alanı" to fmt(sa), "Yan Yükseklik" to fmt(slant)), is3D = true)
            }
        }
    }

    // --- Analytic Geometry ---
    fun polygonAreaShoelace(pts: List<GeoPoint>): Double {
        if (pts.size < 3) return 0.0
        var sum = 0.0
        for (i in pts.indices) {
            val j = (i + 1) % pts.size
            sum += pts[i].x * pts[j].y - pts[j].x * pts[i].y
        }
        return abs(sum) / 2.0
    }

    fun pointToLineDistance(px: Double, py: Double, a: Double, b: Double, c: Double): Double =
        abs(a * px + b * py + c) / hypot(a, b)

    /** Creates Run-Matrix inline preview from Shape("üçgen", 3, 4, 5) etc. */
    fun createPreview(name: String, params: List<Double>): CalcValue.ShapePreviewVal {
        val n = name.lowercase().trim()
        val res = when {
            n.contains("üçgen") || n.contains("ucgen") || n.contains("tri") -> {
                val a = params.getOrElse(0) { 3.0 }; val b = params.getOrElse(1) { 4.0 }; val c = params.getOrElse(2) { 5.0 }
                triangleSSS(a, b, c)
            }
            n.contains("kare") || n.contains("square") -> square(params.getOrElse(0) { 4.0 })
            n.contains("dikdörtgen") || n.contains("rect") -> rectangle(params.getOrElse(0) { 4.0 }, params.getOrElse(1) { 3.0 })
            n.contains("çember") || n.contains("daire") || n.contains("circle") -> circle(params.getOrElse(0) { 5.0 })
            n.contains("beşgen") || n.contains("altıgen") || n.contains("poly") -> regularPolygon(params.getOrElse(0) { 6.0 }.toInt(), params.getOrElse(1) { 4.0 })
            n.contains("küre") || n.contains("küp") || n.contains("silindir") || n.contains("koni") ->
                solid3D(n, params.getOrElse(0) { 3.0 }, params.getOrElse(1) { 5.0 }, params.getOrElse(2) { 4.0 })
            else -> triangleSSS(params.getOrElse(0) { 3.0 }, params.getOrElse(1) { 4.0 }, params.getOrElse(2) { 5.0 })
        }
        return CalcValue.ShapePreviewVal(res.subType, params, res.properties.take(3).joinToString(" | ") { "${it.first}:${it.second}" }, res.area, res.perimeter)
    }

    private fun fmt(v: Double): String = NumberFormatter.formatDoubleShort(v)
}
