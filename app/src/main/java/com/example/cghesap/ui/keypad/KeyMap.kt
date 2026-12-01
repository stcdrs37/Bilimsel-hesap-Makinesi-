package com.example.cghesap.ui.keypad

enum class ModifierState { NONE, SHIFT, ALPHA, ALPHA_LOCK }

enum class KeyStyle { SOFT, CONTROL, SHIFT_KEY, ALPHA_KEY, FUNCTION, NUMBER, BLUE_ACTION, EXE_KEY }

enum class KeyId(
    val primary: String,
    val shiftLabel: String,
    val alphaLabel: String,
    val primaryInsert: String,
    val shiftInsert: String,
    val alphaInsert: String,
    val style: KeyStyle,
    val contentDesc: String
) {
    // Row 0: Soft keys F1..F6
    F1("F1", "Trace", "", "", "", "", KeyStyle.SOFT, "F1 yumuşak tuşu"),
    F2("F2", "Zoom", "", "", "", "", KeyStyle.SOFT, "F2 yumuşak tuşu"),
    F3("F3", "V-Win", "", "", "", "", KeyStyle.SOFT, "F3 yumuşak tuşu"),
    F4("F4", "Sketch", "", "", "", "", KeyStyle.SOFT, "F4 yumuşak tuşu"),
    F5("F5", "G-Solv", "", "", "", "", KeyStyle.SOFT, "F5 yumuşak tuşu"),
    F6("F6", "G↔T", "", "", "", "", KeyStyle.SOFT, "F6 yumuşak tuşu"),

    // Row 1 (left of D-Pad)
    SHIFT("SHIFT", "", "", "", "", "", KeyStyle.SHIFT_KEY, "SHIFT değiştirici"),
    OPTN("OPTN", "", "", "", "", "", KeyStyle.CONTROL, "Seçenekler menüsü"),
    VARS("VARS", "PRGM", "", "", "", "", KeyStyle.CONTROL, "Değişkenler menüsü"),
    MENU("MENU", "SET UP", "", "", "", "", KeyStyle.CONTROL, "Ana menü ve ayarlar"),

    // Row 2 (left of D-Pad)
    ALPHA("ALPHA", "A-LOCK", "", "", "", "", KeyStyle.ALPHA_KEY, "ALPHA harf modu"),
    X_SQ("x²", "√", "r", "²", "√(", "r", KeyStyle.FUNCTION, "Kare ve karekök"),
    POW("^", "ˣ√", "θ", "^", "ˣ√", "θ", KeyStyle.FUNCTION, "Üs ve n. kök"),
    EXIT("EXIT", "QUIT", "", "", "", "", KeyStyle.CONTROL, "Geri çık"),

    // D-Pad directions
    UP("▲", "", "", "", "", "", KeyStyle.CONTROL, "Yukarı ok"),
    DOWN("▼", "", "", "", "", "", KeyStyle.CONTROL, "Aşağı ok"),
    LEFT("◀", "", "", "", "", "", KeyStyle.CONTROL, "Sol ok"),
    RIGHT("▶", "", "", "", "", "", KeyStyle.CONTROL, "Sağ ok"),

    // Row 3: 6 scientific keys
    X_THETA_T("X,θ,T", "", "A", "X", "", "A", KeyStyle.FUNCTION, "Değişken X teta T"),
    LOG("log", "10ˣ", "B", "log(", "10^(", "B", KeyStyle.FUNCTION, "On tabanında logaritma"),
    LN("ln", "eˣ", "C", "ln(", "exp(", "C", KeyStyle.FUNCTION, "Doğal logaritma"),
    SIN("sin", "sin⁻¹", "D", "sin(", "sin⁻¹(", "D", KeyStyle.FUNCTION, "Sinüs ve ters sinüs"),
    COS("cos", "cos⁻¹", "E", "cos(", "cos⁻¹(", "E", KeyStyle.FUNCTION, "Kosinüs ve ters kosinüs"),
    TAN("tan", "tan⁻¹", "F", "tan(", "tan⁻¹(", "F", KeyStyle.FUNCTION, "Tanjant ve ters tanjant"),

    // Row 4: 6 scientific keys
    FRAC("a b/c", "d/c", "G", "⌟", "/", "G", KeyStyle.FUNCTION, "Kesir girişi"),
    S_TO_D("S↔D", "F↔D", "H", "", "", "H", KeyStyle.FUNCTION, "Kesir ondalık dönüştürme"),
    LPAREN("(", "∛", "I", "(", "∛(", "I", KeyStyle.FUNCTION, "Sol parantez ve küpkök"),
    RPAREN(")", "x⁻¹", "J", ")", "⁻¹", "J", KeyStyle.FUNCTION, "Sağ parantez ve ters"),
    COMMA(",", "∠", "K", ",", "∠", "K", KeyStyle.FUNCTION, "Virgül ve kutupsal açı"),
    STO("→", ":", "L", "→", ":", "L", KeyStyle.FUNCTION, "Değişkene ata"),

    // Row 5: 7 8 9 DEL AC
    N7("7", "CAPT", "M", "7", "", "M", KeyStyle.NUMBER, "Yedi"),
    N8("8", "CLIP", "N", "8", "", "N", KeyStyle.NUMBER, "Sekiz"),
    N9("9", "PASTE", "O", "9", "", "O", KeyStyle.NUMBER, "Dokuz"),
    DEL("DEL", "INS", "UNDO", "", "", "", KeyStyle.BLUE_ACTION, "Sil ve ekle"),
    AC("AC/ON", "OFF", "", "", "", "", KeyStyle.BLUE_ACTION, "Temizle"),

    // Row 6: 4 5 6 × ÷
    N4("4", "CATLG", "P", "4", "", "P", KeyStyle.NUMBER, "Dört"),
    N5("5", "FMT", "Q", "5", "", "Q", KeyStyle.NUMBER, "Beş"),
    N6("6", "!", "R", "6", "!", "R", KeyStyle.NUMBER, "Altı"),
    MUL("×", "{", "S", "×", "{", "S", KeyStyle.NUMBER, "Çarpma"),
    DIV("÷", "}", "T", "÷", "}", "T", KeyStyle.NUMBER, "Bölme"),

    // Row 7: 1 2 3 + −
    N1("1", "List", "U", "1", "List ", "U", KeyStyle.NUMBER, "Bir"),
    N2("2", "Mat", "V", "2", "Mat ", "V", KeyStyle.NUMBER, "İki"),
    N3("3", "%", "W", "3", "%", "W", KeyStyle.NUMBER, "Üç"),
    ADD("+", "[", "X", "+", "[", "X", KeyStyle.NUMBER, "Toplama"),
    SUB("−", "]", "Y", "−", "]", "Y", KeyStyle.NUMBER, "Çıkarma"),

    // Row 8: 0 . ×10ˣ (−) EXE
    N0("0", "i", "Z", "0", "i", "Z", KeyStyle.NUMBER, "Sıfır"),
    DOT(".", "=", "SPACE", ".", "=", " ", KeyStyle.NUMBER, "Ondalık nokta"),
    EXP10("×10ˣ", "π", "\"", "×10^", "π", "\"", KeyStyle.NUMBER, "On kuvveti ve pi"),
    NEG("(−)", "Ans", "?", "−", "Ans", "?", KeyStyle.NUMBER, "Negatif ve önceki sonuç"),
    EXE("EXE", "↵", "", "", "", "", KeyStyle.EXE_KEY, "Çalıştır ve hesapla");

    val testTag: String get() = "key_${name.lowercase()}"
}

object KeyMap {
    val row0Soft = listOf(KeyId.F1, KeyId.F2, KeyId.F3, KeyId.F4, KeyId.F5, KeyId.F6)
    val row1Left = listOf(KeyId.SHIFT, KeyId.OPTN, KeyId.VARS, KeyId.MENU)
    val row2Left = listOf(KeyId.ALPHA, KeyId.X_SQ, KeyId.POW, KeyId.EXIT)
    val row3Sci = listOf(KeyId.X_THETA_T, KeyId.LOG, KeyId.LN, KeyId.SIN, KeyId.COS, KeyId.TAN)
    val row4Sci = listOf(KeyId.FRAC, KeyId.S_TO_D, KeyId.LPAREN, KeyId.RPAREN, KeyId.COMMA, KeyId.STO)
    val row5Num = listOf(KeyId.N7, KeyId.N8, KeyId.N9, KeyId.DEL, KeyId.AC)
    val row6Num = listOf(KeyId.N4, KeyId.N5, KeyId.N6, KeyId.MUL, KeyId.DIV)
    val row7Num = listOf(KeyId.N1, KeyId.N2, KeyId.N3, KeyId.ADD, KeyId.SUB)
    val row8Num = listOf(KeyId.N0, KeyId.DOT, KeyId.EXP10, KeyId.NEG, KeyId.EXE)

    val allPhysicalKeys: List<KeyId> = KeyId.entries
}
