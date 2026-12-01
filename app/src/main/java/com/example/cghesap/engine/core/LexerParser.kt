package com.example.cghesap.engine.core

import java.math.BigDecimal

enum class TokenType {
    NUMBER, IDENT, STRING,
    PLUS, MINUS, MUL, DIV, POW, MOD, INT_DIV_REM,
    BANG, DOUBLE_BANG, PERCENT, DEGREE, RAD_MARK, GRA_MARK,
    LPAREN, RPAREN, LBRACKET, RBRACKET, LBRACE, RBRACE,
    COMMA, COLON, ASSIGN_STO, ASSIGN_DEF,
    EQ, NEQ, LT, LTE, GT, GTE,
    AND, OR, XOR, NOT,
    SQRT, CBRT, NTHROOT, ANGLE_OP, FRAC_BAR,
    EOF
}

data class Token(val type: TokenType, val text: String, val pos: Int)

sealed class Expr {
    data class NumberLit(val raw: String, val pos: Int) : Expr()
    data class StringLit(val value: String, val pos: Int) : Expr()
    data class VarRef(val name: String, val pos: Int) : Expr()
    data class UnaryOp(val op: String, val operand: Expr, val pos: Int) : Expr()
    data class PostfixOp(val op: String, val operand: Expr, val pos: Int) : Expr()
    data class BinaryOp(val op: String, val left: Expr, val right: Expr, val pos: Int) : Expr()
    data class Call(val name: String, val args: List<Expr>, val pos: Int) : Expr()
    data class ListLit(val elements: List<Expr>, val pos: Int) : Expr()
    data class MatrixLit(val rows: List<List<Expr>>, val pos: Int) : Expr()
    data class Store(val value: Expr, val target: String, val pos: Int) : Expr()
    data class FuncDef(val name: String, val params: List<String>, val body: Expr, val pos: Int) : Expr()
    data class MultiStmt(val statements: List<Expr>) : Expr()
}

class Lexer(private val input: String) {
    private var i = 0
    private val n = input.length

    fun tokenize(): List<Token> {
        val tokens = mutableListOf<Token>()
        while (i < n) {
            val ch = input[i]
            when {
                ch.isWhitespace() -> i++
                ch == '"' -> {
                    val start = i++
                    val sb = StringBuilder()
                    while (i < n && input[i] != '"') sb.append(input[i++])
                    if (i < n) i++
                    tokens.add(Token(TokenType.STRING, sb.toString(), start))
                }
                ch.isDigit() || (ch == '.' && i + 1 < n && input[i + 1].isDigit()) -> {
                    val start = i
                    val sb = StringBuilder()
                    var hasDot = false
                    while (i < n && (input[i].isDigit() || (input[i] == '.' && !hasDot))) {
                        if (input[i] == '.') hasDot = true
                        sb.append(input[i++])
                    }
                    // Handle scientific notation 1.5E-3 or 1.5e3 (only when followed by digit or +/- digit)
                    if (i < n && (input[i] == 'E' || input[i] == 'e')) {
                        val next1 = input.getOrNull(i + 1)
                        val next2 = input.getOrNull(i + 2)
                        val isSci = next1?.isDigit() == true ||
                                ((next1 == '+' || next1 == '-' || next1 == '−') && next2?.isDigit() == true)
                        if (isSci) {
                            sb.append('E'); i++
                            if (input[i] == '+' || input[i] == '-' || input[i] == '−') {
                                sb.append(if (input[i] == '−') '-' else input[i])
                                i++
                            }
                            while (i < n && input[i].isDigit()) sb.append(input[i++])
                        }
                    }
                    tokens.add(Token(TokenType.NUMBER, sb.toString(), start))
                }
                ch == '+' -> { tokens.add(Token(TokenType.PLUS, "+", i)); i++ }
                ch == '-' || ch == '−' || ch == '–' -> { tokens.add(Token(TokenType.MINUS, "-", i)); i++ }
                ch == '*' || ch == '×' || ch == '·' -> {
                    if (ch == '*' && i + 1 < n && input[i + 1] == '*') {
                        tokens.add(Token(TokenType.POW, "^", i)); i += 2
                    } else {
                        tokens.add(Token(TokenType.MUL, "*", i)); i++
                    }
                }
                ch == '/' -> { tokens.add(Token(TokenType.DIV, "/", i)); i++ }
                ch == '÷' -> {
                    if (i + 1 < n && input[i + 1] == 'R') {
                        tokens.add(Token(TokenType.INT_DIV_REM, "÷R", i)); i += 2
                    } else {
                        tokens.add(Token(TokenType.DIV, "/", i)); i++
                    }
                }
                ch == '^' -> { tokens.add(Token(TokenType.POW, "^", i)); i++ }
                ch == '²' -> {
                    tokens.add(Token(TokenType.POW, "^", i))
                    tokens.add(Token(TokenType.NUMBER, "2", i)); i++
                }
                ch == '³' -> {
                    tokens.add(Token(TokenType.POW, "^", i))
                    tokens.add(Token(TokenType.NUMBER, "3", i)); i++
                }
                ch == '!' -> {
                    if (i + 1 < n && input[i + 1] == '=') {
                        tokens.add(Token(TokenType.NEQ, "≠", i)); i += 2
                    } else if (i + 1 < n && input[i + 1] == '!') {
                        tokens.add(Token(TokenType.DOUBLE_BANG, "!!", i)); i += 2
                    } else {
                        tokens.add(Token(TokenType.BANG, "!", i)); i++
                    }
                }
                ch == '%' -> { tokens.add(Token(TokenType.PERCENT, "%", i)); i++ }
                ch == '°' -> { tokens.add(Token(TokenType.DEGREE, "°", i)); i++ }
                ch == 'ʳ' -> { tokens.add(Token(TokenType.RAD_MARK, "ʳ", i)); i++ }
                ch == 'ᵍ' -> { tokens.add(Token(TokenType.GRA_MARK, "ᵍ", i)); i++ }
                ch == '√' -> { tokens.add(Token(TokenType.SQRT, "√", i)); i++ }
                ch == '∛' -> { tokens.add(Token(TokenType.CBRT, "∛", i)); i++ }
                ch == 'ˣ' && i + 1 < n && input[i + 1] == '√' -> {
                    tokens.add(Token(TokenType.NTHROOT, "ˣ√", i)); i += 2
                }
                ch == '∠' -> { tokens.add(Token(TokenType.ANGLE_OP, "∠", i)); i++ }
                ch == '⌟' -> { tokens.add(Token(TokenType.FRAC_BAR, "⌟", i)); i++ }
                ch == '(' -> { tokens.add(Token(TokenType.LPAREN, "(", i)); i++ }
                ch == ')' -> { tokens.add(Token(TokenType.RPAREN, ")", i)); i++ }
                ch == '[' -> { tokens.add(Token(TokenType.LBRACKET, "[", i)); i++ }
                ch == ']' -> { tokens.add(Token(TokenType.RBRACKET, "]", i)); i++ }
                ch == '{' -> { tokens.add(Token(TokenType.LBRACE, "{", i)); i++ }
                ch == '}' -> { tokens.add(Token(TokenType.RBRACE, "}", i)); i++ }
                ch == ',' -> { tokens.add(Token(TokenType.COMMA, ",", i)); i++ }
                ch == ':' -> {
                    if (i + 1 < n && input[i + 1] == '=') {
                        tokens.add(Token(TokenType.ASSIGN_DEF, ":=", i)); i += 2
                    } else {
                        tokens.add(Token(TokenType.COLON, ":", i)); i++
                    }
                }
                ch == '→' -> { tokens.add(Token(TokenType.ASSIGN_STO, "→", i)); i++ }
                ch == '=' -> {
                    if (i + 1 < n && input[i + 1] == '=') i++
                    tokens.add(Token(TokenType.EQ, "=", i)); i++
                }
                ch == '≠' -> { tokens.add(Token(TokenType.NEQ, "≠", i)); i++ }
                ch == '≤' -> { tokens.add(Token(TokenType.LTE, "≤", i)); i++ }
                ch == '≥' -> { tokens.add(Token(TokenType.GTE, "≥", i)); i++ }
                ch == '<' -> {
                    if (i + 1 < n && input[i + 1] == '=') { tokens.add(Token(TokenType.LTE, "≤", i)); i += 2 }
                    else if (i + 1 < n && input[i + 1] == '>') { tokens.add(Token(TokenType.NEQ, "≠", i)); i += 2 }
                    else { tokens.add(Token(TokenType.LT, "<", i)); i++ }
                }
                ch == '>' -> {
                    if (i + 1 < n && input[i + 1] == '=') { tokens.add(Token(TokenType.GTE, "≥", i)); i += 2 }
                    else { tokens.add(Token(TokenType.GT, ">", i)); i++ }
                }
                ch == 'π' -> { tokens.add(Token(TokenType.IDENT, "π", i)); i++ }
                ch == 'θ' -> { tokens.add(Token(TokenType.IDENT, "θ", i)); i++ }
                ch == '∞' -> { tokens.add(Token(TokenType.IDENT, "∞", i)); i++ }
                ch == 'φ' -> { tokens.add(Token(TokenType.IDENT, "φ", i)); i++ }
                ch == 'γ' -> { tokens.add(Token(TokenType.IDENT, "γ", i)); i++ }
                ch == '∫' -> { tokens.add(Token(TokenType.IDENT, "∫", i)); i++ }
                ch == 'Σ' -> { tokens.add(Token(TokenType.IDENT, "Σ", i)); i++ }
                ch == 'Π' -> { tokens.add(Token(TokenType.IDENT, "Π", i)); i++ }
                ch == 'Γ' -> { tokens.add(Token(TokenType.IDENT, "Γ", i)); i++ }
                ch.isLetter() || ch == '_' -> {
                    val start = i
                    val sb = StringBuilder()
                    while (i < n && (input[i].isLetterOrDigit() || input[i] == '_' || input[i] == '#')) {
                        sb.append(input[i++])
                    }
                    // Handle sin⁻¹ / cos⁻¹ / tan⁻¹
                    if (i + 1 < n && input[i] == '⁻' && input[i + 1] == '¹') {
                        sb.append("⁻¹"); i += 2
                    }
                    val word = sb.toString()
                    when (word.lowercase()) {
                        "and" -> tokens.add(Token(TokenType.AND, word, start))
                        "or" -> tokens.add(Token(TokenType.OR, word, start))
                        "xor" -> tokens.add(Token(TokenType.XOR, word, start))
                        "not" -> tokens.add(Token(TokenType.NOT, word, start))
                        "mod" -> tokens.add(Token(TokenType.MOD, word, start))
                        "npr" -> tokens.add(Token(TokenType.IDENT, "nPr", start))
                        "ncr" -> tokens.add(Token(TokenType.IDENT, "nCr", start))
                        "nhr" -> tokens.add(Token(TokenType.IDENT, "nHr", start))
                        else -> tokens.add(Token(TokenType.IDENT, word, start))
                    }
                }
                ch == '⁻' && i + 1 < n && input[i + 1] == '¹' -> {
                    tokens.add(Token(TokenType.POW, "^", i))
                    tokens.add(Token(TokenType.MINUS, "-", i))
                    tokens.add(Token(TokenType.NUMBER, "1", i + 1))
                    i += 2
                }
                else -> throw CalcException(CalcErrorType.SYNTAX, "Beklenmeyen karakter: '$ch'", i)
            }
        }
        tokens.add(Token(TokenType.EOF, "", n))
        return tokens
    }
}

/**
 * Recursive-descent parser strictly implementing fx-CG50 operator precedence:
 * 1. Parens / Function args (auto-closes missing right parens)
 * 2. Postfix (!, !!, %, °, ʳ, ᵍ)
 * 3. Power ^ & nthRoot (right associative)
 * 4. Unary minus (-2^2 = -4)
 * 5. Implicit multiplication (2π, 3(4+5), 2sin(x)) — higher precedence than * and /
 * 6. Multiplicative (*, /, mod, ÷R, P/C infix)
 * 7. Additive (+, -)
 * 8. Comparison (=, ≠, <, ≤, >, ≥)
 * 9. Logical (AND, OR, XOR)
 * 10. Store (→), Def (:=), Multi-statement (:)
 */
class Parser(
    private val tokens: List<Token>,
    private val implicitMul: Boolean = true
) {
    private var pos = 0

    private fun peek(offset: Int = 0): Token = tokens.getOrElse(pos + offset) { tokens.last() }
    private fun advance(): Token = tokens[pos++]
    private fun match(type: TokenType): Boolean {
        if (peek().type == type) { pos++; return true }
        return false
    }

    fun parse(): Expr {
        val stmts = mutableListOf<Expr>()
        stmts.add(parseStatement())
        while (match(TokenType.COLON)) {
            if (peek().type == TokenType.EOF) break
            stmts.add(parseStatement())
        }
        if (peek().type != TokenType.EOF) {
            throw CalcException(CalcErrorType.SYNTAX, "Beklenmeyen belirteç: ${peek().text}", peek().pos)
        }
        return if (stmts.size == 1) stmts[0] else Expr.MultiStmt(stmts)
    }

    private fun parseStatement(): Expr {
        // Check user function definition: f(x):=expr or g(x,y):=expr
        if (peek().type == TokenType.IDENT && peek(1).type == TokenType.LPAREN) {
            val saved = pos
            val fnName = advance().text
            advance() // (
            val params = mutableListOf<String>()
            var valid = true
            if (peek().type != TokenType.RPAREN) {
                while (true) {
                    if (peek().type == TokenType.IDENT) {
                        params.add(advance().text)
                    } else { valid = false; break }
                    if (!match(TokenType.COMMA)) break
                }
            }
            if (valid && match(TokenType.RPAREN) && match(TokenType.ASSIGN_DEF)) {
                val body = parseOr()
                return Expr.FuncDef(fnName, params, body, tokens[saved].pos)
            }
            pos = saved
        }
        val expr = parseOr()
        if (match(TokenType.ASSIGN_STO)) {
            val target = if (peek().type == TokenType.IDENT) advance().text
            else throw CalcException(CalcErrorType.SYNTAX, "Atama hedefi bekleniyor", peek().pos)
            return Expr.Store(expr, target, peek().pos)
        }
        return expr
    }

    private fun parseOr(): Expr {
        var left = parseXor()
        while (match(TokenType.OR)) {
            val right = parseXor()
            left = Expr.BinaryOp("or", left, right, leftPos(left))
        }
        return left
    }

    private fun parseXor(): Expr {
        var left = parseAnd()
        while (match(TokenType.XOR)) {
            val right = parseAnd()
            left = Expr.BinaryOp("xor", left, right, leftPos(left))
        }
        return left
    }

    private fun parseAnd(): Expr {
        var left = parseComparison()
        while (match(TokenType.AND)) {
            val right = parseComparison()
            left = Expr.BinaryOp("and", left, right, leftPos(left))
        }
        return left
    }

    private fun parseComparison(): Expr {
        var left = parseAddSub()
        while (peek().type in setOf(TokenType.EQ, TokenType.NEQ, TokenType.LT, TokenType.LTE, TokenType.GT, TokenType.GTE)) {
            val op = advance()
            val right = parseAddSub()
            left = Expr.BinaryOp(op.text, left, right, op.pos)
        }
        return left
    }

    private fun parseAddSub(): Expr {
        var left = parseMulDiv()
        while (peek().type == TokenType.PLUS || peek().type == TokenType.MINUS) {
            val op = advance()
            val right = parseMulDiv()
            left = Expr.BinaryOp(op.text, left, right, op.pos)
        }
        return left
    }

    private fun parseMulDiv(): Expr {
        var left = parseImplicitMul()
        while (peek().type in setOf(TokenType.MUL, TokenType.DIV, TokenType.MOD, TokenType.INT_DIV_REM, TokenType.ANGLE_OP)) {
            val op = advance()
            val right = parseImplicitMul()
            left = Expr.BinaryOp(op.text, left, right, op.pos)
        }
        return left
    }

    private fun parseImplicitMul(): Expr {
        var left = parseUnary()
        if (!implicitMul) return left
        while (canStartImplicitMul(peek())) {
            // Do not treat infix nPr / nCr / nHr as implicit mul
            val next = peek()
            if (next.type == TokenType.IDENT && next.text in setOf("nPr", "nCr", "nHr", "P", "C")) {
                if (next.text in setOf("nPr", "nCr", "nHr")) {
                    advance()
                    val right = parseUnary()
                    left = Expr.Call(next.text, listOf(left, right), next.pos)
                    continue
                }
            }
            val right = parsePower()
            left = Expr.BinaryOp("*", left, right, next.pos)
        }
        return left
    }

    private fun canStartImplicitMul(tok: Token): Boolean = when (tok.type) {
        TokenType.LPAREN, TokenType.IDENT, TokenType.SQRT, TokenType.CBRT -> true
        else -> false
    }

    private fun parseUnary(): Expr {
        return when (peek().type) {
            TokenType.MINUS -> {
                val tok = advance()
                Expr.UnaryOp("-", parseUnary(), tok.pos)
            }
            TokenType.PLUS -> {
                advance()
                parseUnary()
            }
            TokenType.NOT -> {
                val tok = advance()
                Expr.UnaryOp("not", parseUnary(), tok.pos)
            }
            TokenType.SQRT -> {
                val tok = advance()
                Expr.Call("sqrt", listOf(parseUnary()), tok.pos)
            }
            TokenType.CBRT -> {
                val tok = advance()
                Expr.Call("cbrt", listOf(parseUnary()), tok.pos)
            }
            else -> parsePower()
        }
    }

    private fun parsePower(): Expr {
        var base = parsePostfix()
        if (peek().type == TokenType.POW) {
            val tok = advance()
            // Right-associative; exponent can be unary (-2^2 -> -(2^2), 2^-3 -> 2^(-3))
            val exp = parseUnary()
            return Expr.BinaryOp("^", base, exp, tok.pos)
        }
        if (peek().type == TokenType.NTHROOT) {
            val tok = advance()
            val radicand = parseUnary()
            return Expr.Call("nthRoot", listOf(base, radicand), tok.pos)
        }
        return base
    }

    private fun parsePostfix(): Expr {
        var expr = parsePrimary()
        while (true) {
            val t = peek()
            when (t.type) {
                TokenType.BANG -> { advance(); expr = Expr.PostfixOp("!", expr, t.pos) }
                TokenType.DOUBLE_BANG -> { advance(); expr = Expr.PostfixOp("!!", expr, t.pos) }
                TokenType.PERCENT -> { advance(); expr = Expr.PostfixOp("%", expr, t.pos) }
                TokenType.DEGREE -> { advance(); expr = Expr.PostfixOp("°", expr, t.pos) }
                TokenType.RAD_MARK -> { advance(); expr = Expr.PostfixOp("ʳ", expr, t.pos) }
                TokenType.GRA_MARK -> { advance(); expr = Expr.PostfixOp("ᵍ", expr, t.pos) }
                TokenType.FRAC_BAR -> {
                    // a ⌟ b or a ⌟ b ⌟ c mixed fraction
                    advance()
                    val second = parsePrimary()
                    if (match(TokenType.FRAC_BAR)) {
                        val third = parsePrimary()
                        expr = Expr.Call("mixedFrac", listOf(expr, second, third), t.pos)
                    } else {
                        expr = Expr.BinaryOp("/", expr, second, t.pos)
                    }
                }
                else -> break
            }
        }
        return expr
    }

    private fun parsePrimary(): Expr {
        val tok = peek()
        return when (tok.type) {
            TokenType.NUMBER -> {
                advance()
                Expr.NumberLit(tok.text, tok.pos)
            }
            TokenType.STRING -> {
                advance()
                Expr.StringLit(tok.text, tok.pos)
            }
            TokenType.LPAREN -> {
                advance()
                val inner = parseOr()
                // Auto-close unclosed parentheses at EOF (fx-CG50 behavior)
                if (peek().type == TokenType.RPAREN) advance()
                inner
            }
            TokenType.LBRACE -> {
                advance()
                val elems = mutableListOf<Expr>()
                if (peek().type != TokenType.RBRACE) {
                    elems.add(parseOr())
                    while (match(TokenType.COMMA)) elems.add(parseOr())
                }
                if (peek().type == TokenType.RBRACE) advance()
                Expr.ListLit(elems, tok.pos)
            }
            TokenType.LBRACKET -> {
                advance()
                // Matrix literal [[1,2],[3,4]] or Vector literal [1,2,3]
                if (peek().type == TokenType.LBRACKET) {
                    val rows = mutableListOf<List<Expr>>()
                    while (match(TokenType.LBRACKET)) {
                        val row = mutableListOf<Expr>()
                        if (peek().type != TokenType.RBRACKET) {
                            row.add(parseOr())
                            while (match(TokenType.COMMA)) row.add(parseOr())
                        }
                        if (peek().type == TokenType.RBRACKET) advance()
                        rows.add(row)
                        if (!match(TokenType.COMMA)) break
                    }
                    if (peek().type == TokenType.RBRACKET) advance()
                    Expr.MatrixLit(rows, tok.pos)
                } else {
                    val comps = mutableListOf<Expr>()
                    if (peek().type != TokenType.RBRACKET) {
                        comps.add(parseOr())
                        while (match(TokenType.COMMA)) comps.add(parseOr())
                    }
                    if (peek().type == TokenType.RBRACKET) advance()
                    Expr.Call("vector", comps, tok.pos)
                }
            }
            TokenType.IDENT -> {
                advance()
                val name = tok.text
                if (peek().type == TokenType.LPAREN) {
                    advance()
                    val args = mutableListOf<Expr>()
                    if (peek().type != TokenType.RPAREN && peek().type != TokenType.EOF) {
                        args.add(parseOr())
                        while (match(TokenType.COMMA)) args.add(parseOr())
                    }
                    if (peek().type == TokenType.RPAREN) advance()
                    Expr.Call(name, args, tok.pos)
                } else if (isPrefixFunction(name) && canStartPrefixArg(peek())) {
                    // Allow sin 30, cos π, log 100 without parens (fx-CG50 style)
                    val arg = parsePower()
                    Expr.Call(name, listOf(arg), tok.pos)
                } else {
                    Expr.VarRef(name, tok.pos)
                }
            }
            else -> throw CalcException(CalcErrorType.SYNTAX, "Beklenmeyen belirteç: '${tok.text}'", tok.pos)
        }
    }

    private fun isPrefixFunction(name: String): Boolean = name.lowercase() in setOf(
        "sin", "cos", "tan", "sec", "csc", "cot",
        "asin", "acos", "atan", "sin⁻¹", "cos⁻¹", "tan⁻¹",
        "sinh", "cosh", "tanh", "asinh", "acosh", "atanh",
        "ln", "log", "lb", "exp", "sqrt", "cbrt", "abs"
    )

    private fun canStartPrefixArg(tok: Token): Boolean = tok.type in setOf(
        TokenType.NUMBER, TokenType.IDENT, TokenType.MINUS, TokenType.SQRT, TokenType.CBRT
    )

    private fun leftPos(e: Expr): Int = when (e) {
        is Expr.NumberLit -> e.pos
        is Expr.StringLit -> e.pos
        is Expr.VarRef -> e.pos
        is Expr.UnaryOp -> e.pos
        is Expr.PostfixOp -> e.pos
        is Expr.BinaryOp -> e.pos
        is Expr.Call -> e.pos
        is Expr.ListLit -> e.pos
        is Expr.MatrixLit -> e.pos
        is Expr.Store -> e.pos
        is Expr.FuncDef -> e.pos
        is Expr.MultiStmt -> 0
    }
}
