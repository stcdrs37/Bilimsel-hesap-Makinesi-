package com.example.cghesap.engine.program

import com.example.cghesap.engine.core.*
import java.math.BigDecimal

sealed class DrawCommand {
    data class PlotPoint(val x: Double, val y: Double) : DrawCommand()
    data class DrawLine(val x1: Double, val y1: Double, val x2: Double, val y2: Double) : DrawCommand()
    data class DrawCircle(val cx: Double, val cy: Double, val r: Double) : DrawCommand()
    data class DrawText(val x: Double, val y: Double, val text: String) : DrawCommand()
}

data class BasicRunResult(
    val outputLines: List<String>,
    val drawCommands: List<DrawCommand>,
    val variables: Map<String, String>,
    val errorLine: Int? = null,
    val errorMessage: String? = null
)

/**
 * CG-BASIC interpreter supporting If/Then/Else/IfEnd, For/To/Step/Next,
 * While/WhileEnd, Do/LpWhile, Locate, ClrText, ?->Var, "text", PlotOn, Line, Circle, Break, Stop.
 */
class BasicInterpreter(
    private val baseCtx: EvalContext = EvalContext(),
    private val inputs: List<Double> = emptyList(),
    private val maxSteps: Int = 20_000
) {
    private var inputIdx = 0

    fun run(code: String): BasicRunResult {
        val ctx = baseCtx.cloneWithLocals(emptyMap())
        val evaluator = Evaluator(ctx)
        val lines = code.lines().map { it.trim() }
        val output = mutableListOf<String>()
        val draws = mutableListOf<DrawCommand>()

        data class ForFrame(val varName: String, val endVal: Double, val step: Double, val bodyStart: Int)
        val forStack = ArrayDeque<ForFrame>()
        val whileStack = ArrayDeque<Int>()
        val doStack = ArrayDeque<Int>()

        var pc = 0
        var steps = 0

        try {
            while (pc < lines.size) {
                if (++steps > maxSteps) throw CalcException(CalcErrorType.MEMORY, "Program adım sınırı ($maxSteps) aşıldı")
                val line = lines[pc]
                if (line.isEmpty() || line.startsWith("'") || line.startsWith("//")) { pc++; continue }

                val upper = line.uppercase()
                when {
                    upper == "CLRTEXT" -> { output.clear(); pc++ }
                    upper == "STOP" || upper == "RETURN" -> break
                    upper == "BREAK" -> {
                        if (forStack.isNotEmpty()) {
                            forStack.removeLast()
                            pc = findMatching(lines, pc + 1, "FOR ", "NEXT") + 1
                        } else if (whileStack.isNotEmpty()) {
                            whileStack.removeLast()
                            pc = findMatching(lines, pc + 1, "WHILE ", "WHILEEND") + 1
                        } else break
                    }
                    line.startsWith("\"") && line.endsWith("\"") -> {
                        output.add(line.substring(1, line.length - 1))
                        pc++
                    }
                    upper.startsWith("LOCATE ") -> {
                        val parts = line.substring(7).split(",")
                        val txt = parts.getOrNull(2)?.trim()?.let { arg ->
                            if (arg.startsWith("\"") && arg.endsWith("\"")) arg.substring(1, arg.length - 1)
                            else evaluator.evaluate(arg, false).formattedPrimary
                        } ?: ""
                        output.add(txt)
                        pc++
                    }
                    upper.startsWith("PLOTON ") -> {
                        val p = line.substring(7).split(",").map { evaluator.evaluate(it, false).value.asDouble() }
                        if (p.size >= 2) draws.add(DrawCommand.PlotPoint(p[0], p[1]))
                        pc++
                    }
                    upper.startsWith("LINE ") -> {
                        val p = line.substring(5).split(",").map { evaluator.evaluate(it, false).value.asDouble() }
                        if (p.size >= 4) draws.add(DrawCommand.DrawLine(p[0], p[1], p[2], p[3]))
                        pc++
                    }
                    upper.startsWith("CIRCLE ") -> {
                        val p = line.substring(7).split(",").map { evaluator.evaluate(it, false).value.asDouble() }
                        if (p.size >= 3) draws.add(DrawCommand.DrawCircle(p[0], p[1], p[2]))
                        pc++
                    }
                    line.startsWith("?→") || line.startsWith("?->") -> {
                        val target = line.substringAfter("→").substringAfter("->").trim()
                        val v = inputs.getOrElse(inputIdx++) { 0.0 }
                        ctx.setVariable(target, CalcValue.RealVal(BigDecimal.valueOf(v)))
                        pc++
                    }
                    upper.startsWith("FOR ") -> {
                        // For 1→I To N [Step S]
                        val body = line.substring(4)
                        val toSplit = body.split(Regex("(?i)\\s+To\\s+"))
                        val initPart = toSplit[0]
                        val assignParts = initPart.split(Regex("→|->"))
                        val startVal = evaluator.evaluate(assignParts[0], false).value.asDouble()
                        val varName = assignParts[1].trim()
                        val stepSplit = toSplit[1].split(Regex("(?i)\\s+Step\\s+"))
                        val endVal = evaluator.evaluate(stepSplit[0], false).value.asDouble()
                        val stepVal = if (stepSplit.size > 1) evaluator.evaluate(stepSplit[1], false).value.asDouble() else 1.0
                        ctx.setVariable(varName, CalcValue.RealVal(BigDecimal.valueOf(startVal)))
                        val condOk = if (stepVal >= 0) startVal <= endVal + 1e-12 else startVal >= endVal - 1e-12
                        if (condOk) {
                            forStack.addLast(ForFrame(varName, endVal, stepVal, pc + 1))
                            pc++
                        } else {
                            pc = findMatching(lines, pc + 1, "FOR ", "NEXT") + 1
                        }
                    }
                    upper == "NEXT" -> {
                        val frame = forStack.lastOrNull() ?: throw CalcException(CalcErrorType.SYNTAX, "NEXT için FOR yok")
                        val cur = (ctx.getVariable(frame.varName)?.asDouble() ?: 0.0) + frame.step
                        ctx.setVariable(frame.varName, CalcValue.RealVal(BigDecimal.valueOf(cur)))
                        val condOk = if (frame.step >= 0) cur <= frame.endVal + 1e-12 else cur >= frame.endVal - 1e-12
                        if (condOk) pc = frame.bodyStart else { forStack.removeLast(); pc++ }
                    }
                    upper.startsWith("WHILE ") -> {
                        val cond = evaluator.evaluate(line.substring(6), false).value.asDouble() != 0.0
                        if (cond) {
                            whileStack.addLast(pc)
                            pc++
                        } else {
                            pc = findMatching(lines, pc + 1, "WHILE ", "WHILEEND") + 1
                        }
                    }
                    upper == "WHILEEND" -> {
                        val startPc = whileStack.removeLastOrNull() ?: throw CalcException(CalcErrorType.SYNTAX)
                        pc = startPc
                    }
                    upper == "DO" -> {
                        doStack.addLast(pc + 1)
                        pc++
                    }
                    upper.startsWith("LPWHILE ") -> {
                        val startPc = doStack.lastOrNull() ?: throw CalcException(CalcErrorType.SYNTAX)
                        val cond = evaluator.evaluate(line.substring(8), false).value.asDouble() != 0.0
                        if (cond) pc = startPc else { doStack.removeLast(); pc++ }
                    }
                    upper.startsWith("IF ") -> {
                        val condStr = line.substring(3).replace(Regex("(?i)\\s+THEN$"), "")
                        val cond = evaluator.evaluate(condStr, false).value.asDouble() != 0.0
                        if (cond) {
                            pc++
                            if (pc < lines.size && lines[pc].equals("THEN", true)) pc++
                        } else {
                            pc = findElseOrIfEnd(lines, pc + 1)
                        }
                    }
                    upper == "THEN" -> pc++
                    upper == "ELSE" -> {
                        pc = findMatching(lines, pc + 1, "IF ", "IFEND") + 1
                    }
                    upper == "IFEND" -> pc++
                    else -> {
                        val norm = line.replace("->", "→")
                        val out = evaluator.evaluate(norm, true)
                        if (!norm.contains("→") && !norm.contains(":=")) {
                            output.add(out.formattedPrimary)
                        }
                        pc++
                    }
                }
            }
        } catch (e: Exception) {
            return BasicRunResult(output, draws, snapshotVars(ctx), errorLine = pc + 1, errorMessage = e.message ?: "Hata")
        }
        return BasicRunResult(output, draws, snapshotVars(ctx))
    }

    private fun findMatching(lines: List<String>, start: Int, openPrefix: String, closeKeyword: String): Int {
        var depth = 0
        for (i in start until lines.size) {
            val u = lines[i].uppercase()
            if (u.startsWith(openPrefix)) depth++
            else if (u == closeKeyword) {
                if (depth == 0) return i
                depth--
            }
        }
        return lines.size - 1
    }

    private fun findElseOrIfEnd(lines: List<String>, start: Int): Int {
        var depth = 0
        for (i in start until lines.size) {
            val u = lines[i].uppercase()
            if (u.startsWith("IF ")) depth++
            else if (u == "ELSE" && depth == 0) return i + 1
            else if (u == "IFEND") {
                if (depth == 0) return i + 1
                depth--
            }
        }
        return lines.size
    }

    private fun snapshotVars(ctx: EvalContext): Map<String, String> =
        ctx.variables.entries.associate { (k, v) -> k to NumberFormatter.formatValue(v, ctx.settings).formattedPrimary }

    companion object {
        val SAMPLE_PRIME_CHECK = """
            ' Asal Sayı Kontrol Programı
            ?→N
            1→P
            If N<2
            Then
            0→P
            IfEnd
            For 2→I To floor(sqrt(N))
            If (N mod I)=0
            Then
            0→P
            Break
            IfEnd
            Next
            If P=1
            Then
            "ASAL"
            Else
            "ASAL DEGIL"
            IfEnd
        """.trimIndent()
    }
}
