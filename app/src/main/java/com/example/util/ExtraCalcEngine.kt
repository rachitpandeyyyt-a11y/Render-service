package com.example.util

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Calendar
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

object CalcEngine {
    private val usSymbols = DecimalFormatSymbols(Locale.US)

    fun formatNumber(value: Double): String {
        if (!value.isFinite()) return "∞"
        val rounded = if (abs(value) < 1e-12) 0.0 else value
        if (rounded == rounded.toLong().toDouble() && abs(rounded) < 1e12) {
            return rounded.toLong().toString()
        }
        return DecimalFormat("#.######", usSymbols).format(rounded)
    }

    /** Prevents entering a second '.' inside the current numeric token (fixes 3.14.2 crash). */
    fun canAppendDecimal(expression: String): Boolean {
        var i = expression.length - 1
        while (i >= 0) {
            val c = expression[i]
            if (c == '.') return false
            if (!c.isDigit()) break
            i--
        }
        return true
    }

    /**
     * Recursive-descent evaluator supporting +, -, *, /, %, ^, parentheses, π, e,
     * sqrt, sin/cos/tan (deg or rad), ln, log, plus intuitive mobile % semantics:
     *   - "10%" -> 0.1
     *   - "200*10%" -> 20
     *   - "50+10%" -> 55 (adds 10% of 50)
     *   - "50-10%" -> 45 (subtracts 10% of 50)
     */
    fun evaluateExpression(raw: String, useDegrees: Boolean = true): Double? {
        val expr = raw
            .replace("×", "*")
            .replace("÷", "/")
            .replace("−", "-")
            .replace("√", "sqrt")
            .replace("π", PI.toString())
            .replace(" ", "")
        if (expr.isEmpty()) return null
        return try {
            object {
                var pos = -1
                var ch = 0

                fun nextChar() {
                    ch = if (++pos < expr.length) expr[pos].code else -1
                }

                fun eat(charToEat: Int): Boolean {
                    while (ch == ' '.code) nextChar()
                    if (ch == charToEat) {
                        nextChar()
                        return true
                    }
                    return false
                }

                fun parse(): Double {
                    nextChar()
                    val x = parseExpression()
                    if (pos < expr.length) throw IllegalArgumentException("Unexpected: ${ch.toChar()}")
                    return x
                }

                fun parseTermWithPercentInfo(): Pair<Double, Boolean> {
                    var x = parseFactor()
                    var trailingPercentOnly = false
                    while (true) {
                        when {
                            eat('*'.code) -> {
                                val rhs = parseFactorWithPercent()
                                x *= rhs.first
                                trailingPercentOnly = false
                            }
                            eat('/'.code) -> {
                                val rhs = parseFactorWithPercent()
                                x /= rhs.first
                                trailingPercentOnly = false
                            }
                            eat('%'.code) -> {
                                x /= 100.0
                                trailingPercentOnly = true
                            }
                            else -> return x to trailingPercentOnly
                        }
                    }
                }

                fun parseFactorWithPercent(): Pair<Double, Boolean> {
                    var v = parseFactor()
                    var pct = false
                    while (eat('%'.code)) {
                        v /= 100.0
                        pct = true
                    }
                    return v to pct
                }

                fun parseExpression(): Double {
                    var (x, _) = parseTermWithPercentInfo()
                    while (true) {
                        when {
                            eat('+'.code) -> {
                                val (rhs, isPct) = parseTermWithPercentInfo()
                                x += if (isPct) x * rhs else rhs
                            }
                            eat('-'.code) -> {
                                val (rhs, isPct) = parseTermWithPercentInfo()
                                x -= if (isPct) x * rhs else rhs
                            }
                            else -> return x
                        }
                    }
                }

                fun parseFactor(): Double {
                    if (eat('+'.code)) return parseFactor()
                    if (eat('-'.code)) return -parseFactor()
                    var x: Double
                    val startPos = pos
                    if (eat('('.code)) {
                        x = parseExpression()
                        if (!eat(')'.code)) throw IllegalArgumentException("Missing closing )")
                    } else if (ch in '0'.code..'9'.code || ch == '.'.code) {
                        var dotCount = 0
                        while (ch in '0'.code..'9'.code || ch == '.'.code) {
                            if (ch == '.'.code) dotCount++
                            if (dotCount > 1) throw IllegalArgumentException("Multiple decimals")
                            nextChar()
                        }
                        if (ch == 'E'.code || ch == 'e'.code) {
                            val savedPos = pos
                            nextChar()
                            if (ch == '+'.code || ch == '-'.code) nextChar()
                            if (ch in '0'.code..'9'.code) {
                                while (ch in '0'.code..'9'.code) nextChar()
                            } else {
                                pos = savedPos
                                ch = expr[pos].code
                            }
                        }
                        val numStr = expr.substring(startPos, pos)
                        if (numStr == ".") throw IllegalArgumentException("Invalid dot")
                        x = numStr.toDouble()
                    } else if (ch in 'a'.code..'z'.code) {
                        while (ch in 'a'.code..'z'.code) nextChar()
                        val func = expr.substring(startPos, pos)
                        if (func == "e") {
                            x = kotlin.math.E
                        } else {
                            val arg = parseFactor()
                            x = when (func) {
                                "sqrt" -> sqrt(arg)
                                "sin" -> sin(if (useDegrees) Math.toRadians(arg) else arg)
                                "cos" -> cos(if (useDegrees) Math.toRadians(arg) else arg)
                                "tan" -> tan(if (useDegrees) Math.toRadians(arg) else arg)
                                "ln" -> ln(arg)
                                "log" -> log10(arg)
                                else -> throw IllegalArgumentException("Unknown function: $func")
                            }
                        }
                    } else {
                        throw IllegalArgumentException("Unexpected char: ${ch.toChar()}")
                    }
                    if (eat('^'.code)) x = x.pow(parseFactor())
                    return x
                }
            }.parse()
        } catch (_: Exception) {
            null
        }
    }
}

enum class ExtraCalcType(val id: String, val title: String, val subtitle: String) {
    PERCENTAGE("calc_percent", "Percentage & Change", "X% of Y, % share & % growth"),
    CGPA("calc_cgpa", "CGPA & GPA", "10-point CGPA, % & 4.0 GPA scale"),
    BITWISE("calc_bitwise", "Programmer Bitwise", "HEX/DEC/OCT/BIN & AND/OR/XOR"),
    FUEL("calc_fuel", "Fuel & Trip Cost", "Mileage, litres needed & split"),
    GOLD("calc_gold", "Gold & Jewellery", "Karat purity, making % & 3% GST"),
    SDT("calc_sdt", "Speed / Dist / Time", "Solve any 1 from the other 2"),
    DATEDIFF("calc_date", "Date Diff & Workdays", "Exact Y/M/D, weekdays & add days"),
    RATIO("calc_ratio", "Ratio & Proportion", "Simplify A:B & solve A:B = C:?"),
    QUADRATIC("calc_quadratic", "Quadratic Solver", "Solve ax² + bx + c = 0 roots"),
    OHMS("calc_ohms", "Ohm's Law & Power", "Solve V, I, R, P from any 2"),
    BREAKEVEN("calc_breakeven", "Break-Even & Margin", "Break-even units & profit margin"),
    NUMTHEORY("calc_numtheory", "GCD, LCM & Primes", "HCF, LCM, factors & factorial")
}

object ExtraCalcEngine {
    data class PercentageResult(val xPercentOfY: Double, val xIsPercentOfY: Double, val changePercent: Double)
    fun calcPercentage(x: Double, y: Double): PercentageResult = PercentageResult(
        xPercentOfY = (x / 100.0) * y,
        xIsPercentOfY = if (y != 0.0) (x / y) * 100.0 else 0.0,
        changePercent = if (x != 0.0) ((y - x) / abs(x)) * 100.0 else 0.0
    )

    data class CgpaResult(val percentage: Double, val gpa4Scale: Double, val classification: String)
    fun calcCgpa(cgpa: Double, maxScale: Double = 10.0): CgpaResult {
        val safeMax = if (maxScale <= 0.0) 10.0 else maxScale
        val c = cgpa.coerceIn(0.0, safeMax)
        val pct = if (safeMax == 10.0) (c * 9.5).coerceAtMost(100.0) else (c / safeMax) * 100.0
        val gpa4 = (c / safeMax) * 4.0
        val cls = when {
            pct >= 85.0 -> "First Class with Distinction+"
            pct >= 75.0 -> "First Class with Distinction"
            pct >= 60.0 -> "First Class"
            pct >= 50.0 -> "Second Class"
            pct >= 40.0 -> "Pass"
            else -> "Below Pass"
        }
        return CgpaResult(pct, gpa4, cls)
    }

    data class FuelResult(val litresNeeded: Double, val totalCost: Double, val costPerRider: Double, val costPerKm: Double)
    fun calcFuel(distanceKm: Double, mileageKmPerL: Double, fuelPrice: Double, riders: Int): FuelResult? {
        if (distanceKm < 0 || mileageKmPerL <= 0 || fuelPrice < 0) return null
        val litres = distanceKm / mileageKmPerL
        val cost = litres * fuelPrice
        val split = riders.coerceAtLeast(1)
        val perKm = if (distanceKm > 0) cost / distanceKm else 0.0
        return FuelResult(litres, cost, cost / split, perKm)
    }

    data class GoldResult(val purityRatio: Double, val goldValue: Double, val makingCharge: Double, val gst3: Double, val grandTotal: Double)
    fun calcGold(weightGrams: Double, karat: Int, rate24kPer10g: Double, makingPct: Double): GoldResult {
        val purity = (karat.coerceIn(1, 24)) / 24.0
        val perGram24k = rate24kPer10g / 10.0
        val rawGold = weightGrams.coerceAtLeast(0.0) * purity * perGram24k
        val making = rawGold * (makingPct.coerceAtLeast(0.0) / 100.0)
        val sub = rawGold + making
        val gst = sub * 0.03
        return GoldResult(purity, rawGold, making, gst, sub + gst)
    }

    data class SdtResult(val speedKmh: Double, val distanceKm: Double, val timeHours: Double)
    fun solveSdt(speed: Double?, distance: Double?, time: Double?): SdtResult? {
        return when {
            speed != null && time != null && distance == null && speed >= 0 && time >= 0 ->
                SdtResult(speed, speed * time, time)
            distance != null && time != null && speed == null && time > 0 && distance >= 0 ->
                SdtResult(distance / time, distance, time)
            distance != null && speed != null && time == null && speed > 0 && distance >= 0 ->
                SdtResult(speed, distance, distance / speed)
            else -> null
        }
    }

    data class DateDiffResult(
        val totalDays: Long,
        val weeks: Long,
        val remDays: Long,
        val workdays: Long,
        val ymdLabel: String,
        val targetPlusDays: String
    )

    fun calcDateDiff(
        sy: Int, sm: Int, sd: Int,
        ey: Int, em: Int, ed: Int,
        addDays: Int
    ): DateDiffResult? {
        if (sy !in 1900..2200 || ey !in 1900..2200 || sm !in 1..12 || em !in 1..12) return null
        val c1 = Calendar.getInstance().apply {
            isLenient = false
            set(sy, sm - 1, sd, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val c2 = Calendar.getInstance().apply {
            isLenient = false
            set(ey, em - 1, ed, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return try {
            val t1 = c1.timeInMillis
            val t2 = c2.timeInMillis
            val start = if (t1 <= t2) c1 else c2
            val end = if (t1 <= t2) c2 else c1
            val diffDays = ((end.timeInMillis - start.timeInMillis) / 86_400_000L)

            // Exact Y/M/D using calendar borrow
            var years = end.get(Calendar.YEAR) - start.get(Calendar.YEAR)
            var months = end.get(Calendar.MONTH) - start.get(Calendar.MONTH)
            var days = end.get(Calendar.DAY_OF_MONTH) - start.get(Calendar.DAY_OF_MONTH)
            if (days < 0) {
                months--
                val prevMonth = (end.clone() as Calendar).apply { add(Calendar.MONTH, -1) }
                days += prevMonth.getActualMaximum(Calendar.DAY_OF_MONTH)
            }
            if (months < 0) {
                years--
                months += 12
            }

            // Workdays count (Mon..Fri inclusive of start, exclusive of end or inclusive when same day)
            var workdays = 0L
            val walker = start.clone() as Calendar
            val cappedSteps = diffDays.coerceAtMost(20_000L)
            for (i in 0 until cappedSteps) {
                val dow = walker.get(Calendar.DAY_OF_WEEK)
                if (dow != Calendar.SATURDAY && dow != Calendar.SUNDAY) workdays++
                walker.add(Calendar.DAY_OF_MONTH, 1)
            }

            val added = (c1.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, addDays) }
            val addedStr = String.format(
                Locale.US,
                "%04d-%02d-%02d",
                added.get(Calendar.YEAR),
                added.get(Calendar.MONTH) + 1,
                added.get(Calendar.DAY_OF_MONTH)
            )
            DateDiffResult(
                totalDays = diffDays,
                weeks = diffDays / 7L,
                remDays = diffDays % 7L,
                workdays = workdays,
                ymdLabel = "${years}y ${months}m ${days}d",
                targetPlusDays = addedStr
            )
        } catch (_: Exception) {
            null
        }
    }

    data class RatioResult(val simpA: Long, val simpB: Long, val missingD: Double?)
    fun calcRatio(a: Long, b: Long, c: Double?): RatioResult {
        val g = if (a == 0L && b == 0L) 1L else gcd(abs(a), abs(b)).coerceAtLeast(1L)
        val missing = if (a != 0L && c != null) (b.toDouble() * c) / a.toDouble() else null
        return RatioResult(a / g, b / g, missing)
    }

    data class QuadraticResult(
        val discriminant: Double,
        val summary: String,
        val root1: String,
        val root2: String,
        val vertexX: Double,
        val vertexY: Double
    )

    fun solveQuadratic(a: Double, b: Double, c: Double): QuadraticResult? {
        if (abs(a) < 1e-12) return null
        val d = b * b - 4.0 * a * c
        val vx = -b / (2.0 * a)
        val vy = a * vx * vx + b * vx + c
        return when {
            d > 1e-12 -> {
                val r1 = (-b + sqrt(d)) / (2.0 * a)
                val r2 = (-b - sqrt(d)) / (2.0 * a)
                QuadraticResult(d, "Two real roots", CalcEngine.formatNumber(r1), CalcEngine.formatNumber(r2), vx, vy)
            }
            abs(d) <= 1e-12 -> {
                val r = -b / (2.0 * a)
                QuadraticResult(0.0, "One repeated real root", CalcEngine.formatNumber(r), CalcEngine.formatNumber(r), vx, vy)
            }
            else -> {
                val real = -b / (2.0 * a)
                val imag = sqrt(-d) / (2.0 * a)
                val rStr = CalcEngine.formatNumber(real)
                val iStr = CalcEngine.formatNumber(abs(imag))
                QuadraticResult(d, "Two complex roots", "$rStr + ${iStr}i", "$rStr - ${iStr}i", vx, vy)
            }
        }
    }

    data class OhmsResult(val voltage: Double, val current: Double, val resistance: Double, val power: Double)
    fun solveOhms(v: Double?, i: Double?, r: Double?, p: Double?): OhmsResult? {
        val provided = listOfNotNull(v, i, r, p)
        if (provided.size != 2) return null
        return try {
            when {
                v != null && i != null && i != 0.0 -> OhmsResult(v, i, v / i, v * i)
                v != null && r != null && r > 0.0 -> OhmsResult(v, v / r, r, (v * v) / r)
                v != null && p != null && v != 0.0 -> {
                    val cur = p / v
                    OhmsResult(v, cur, v / cur, p)
                }
                i != null && r != null -> OhmsResult(i * r, i, r, i * i * r)
                i != null && p != null && i != 0.0 -> {
                    val volt = p / i
                    OhmsResult(volt, i, volt / i, p)
                }
                r != null && p != null && r > 0.0 && p >= 0.0 -> {
                    val cur = sqrt(p / r)
                    OhmsResult(cur * r, cur, r, p)
                }
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }

    data class BreakEvenResult(val contributionMargin: Double, val marginPct: Double, val breakEvenUnits: Double, val breakEvenRevenue: Double)
    fun calcBreakEven(fixedCost: Double, varCost: Double, sellPrice: Double): BreakEvenResult? {
        val cm = sellPrice - varCost
        if (cm <= 0.0 || fixedCost < 0.0 || sellPrice <= 0.0) return null
        val units = fixedCost / cm
        return BreakEvenResult(cm, (cm / sellPrice) * 100.0, units, units * sellPrice)
    }

    fun gcd(a: Long, b: Long): Long {
        var x = abs(a)
        var y = abs(b)
        while (y != 0L) {
            val t = x % y
            x = y
            y = t
        }
        return x
    }

    fun lcm(a: Long, b: Long): Long {
        if (a == 0L || b == 0L) return 0L
        return abs(a / gcd(a, b) * b)
    }

    fun primeFactors(n: Long): List<Long> {
        var num = abs(n)
        if (num < 2L) return emptyList()
        val factors = mutableListOf<Long>()
        var d = 2L
        while (d * d <= num) {
            while (num % d == 0L) {
                factors.add(d)
                num /= d
            }
            d += if (d == 2L) 1L else 2L
        }
        if (num > 1L) factors.add(num)
        return factors
    }

    fun factorialSafe(n: Int): String {
        if (n < 0) return "Undefined"
        if (n > 20) return "Overflow (>20!)"
        var res = 1L
        for (i in 2..n) res *= i
        return res.toString()
    }
}
