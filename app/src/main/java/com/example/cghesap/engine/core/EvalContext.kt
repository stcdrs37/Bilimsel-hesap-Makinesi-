package com.example.cghesap.engine.core

import java.math.BigDecimal

data class UserFunction(val name: String, val params: List<String>, val body: Expr, val rawExpr: String = "")

/**
 * Shared runtime state for variables (A..Z, r, θ, Ans, PreAns, M), lists (1..26),
 * matrices (Mat A..Z), vectors (Vct A..Z), and user-defined functions.
 */
class EvalContext(
    var settings: CalcSettings = CalcSettings()
) {
    val variables: MutableMap<String, CalcValue> = mutableMapOf(
        "Ans" to CalcValue.RealVal(BigDecimal.ZERO, SymbolicValue.Rational(BigRational.ZERO)),
        "PreAns" to CalcValue.RealVal(BigDecimal.ZERO, SymbolicValue.Rational(BigRational.ZERO)),
        "M" to CalcValue.RealVal(BigDecimal.ZERO, SymbolicValue.Rational(BigRational.ZERO))
    )
    val lockedVars: MutableSet<String> = mutableSetOf()
    val lists: MutableMap<Int, MutableList<Double>> = mutableMapOf()
    val matrices: MutableMap<String, List<List<Double>>> = mutableMapOf()
    val vectors: MutableMap<String, List<Double>> = mutableMapOf()
    val userFunctions: MutableMap<String, UserFunction> = mutableMapOf()

    fun setVariable(name: String, value: CalcValue) {
        if (name in lockedVars) throw CalcException(CalcErrorType.MEMORY, "'$name' değişkeni kilitli")
        variables[name] = value
    }

    fun getVariable(name: String): CalcValue? = variables[name]

    fun updateAns(newAns: CalcValue) {
        variables["Ans"]?.let { variables["PreAns"] = it }
        variables["Ans"] = newAns
    }

    fun memoryAdd(delta: BigDecimal) {
        val cur = (variables["M"] as? CalcValue.RealVal)?.value ?: BigDecimal.ZERO
        variables["M"] = CalcValue.RealVal(cur.add(delta, BigMath.MC_INTERNAL))
    }

    fun memoryClear() {
        variables["M"] = CalcValue.RealVal(BigDecimal.ZERO, SymbolicValue.Rational(BigRational.ZERO))
    }

    fun getList(index: Int): MutableList<Double> = lists.getOrPut(index) { mutableListOf() }

    fun cloneWithLocals(locals: Map<String, CalcValue>): EvalContext {
        val child = EvalContext(settings)
        child.variables.putAll(this.variables)
        child.variables.putAll(locals)
        child.lists.putAll(this.lists)
        child.matrices.putAll(this.matrices)
        child.vectors.putAll(this.vectors)
        child.userFunctions.putAll(this.userFunctions)
        return child
    }
}
