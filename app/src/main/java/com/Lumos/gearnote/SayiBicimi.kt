package com.Lumos.gearnote

import android.text.Editable
import android.text.TextWatcher
import android.widget.EditText

// 350000 -> "350.000"
fun Int.binlikNokta(): String =
    toString().reversed().chunked(3).joinToString(".").reversed()

// "350.000" -> 350000 (boşsa null)
fun String.noktasizSayi(): Int? = replace(".", "").trim().toIntOrNull()

// Yazılan sayıya her değişiklikte binlik nokta koyar ve imleci doğru yerde tutar.
// Km, fiyat gibi alanlarda kullanılır: etKm.addTextChangedListener(BinlikNoktaIzleyici(etKm))
class BinlikNoktaIzleyici(private val editText: EditText) : TextWatcher {
    private var duzenleniyor = false

    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}

    override fun afterTextChanged(s: Editable?) {
        if (duzenleniyor || s == null) return

        // İmlecin solunda kaç rakam var? Biçimlendirmeden sonra imleci aynı rakamın yanına koymak için.
        val imlec = editText.selectionStart.coerceIn(0, s.length)
        val imlecOncesiRakam = s.subSequence(0, imlec).count { it.isDigit() }

        val rakamlar = s.filter { it.isDigit() }.toString().trimStart('0').ifEmpty {
            if (s.any { it.isDigit() }) "0" else ""
        }
        val bicimli = rakamlar.reversed().chunked(3).joinToString(".").reversed()
        if (bicimli == s.toString()) return

        duzenleniyor = true
        s.replace(0, s.length, bicimli)
        duzenleniyor = false

        // Yeni metinde aynı sayıda rakamı geçtikten sonraki konum
        var yeniImlec = 0
        var sayilan = 0
        while (yeniImlec < bicimli.length && sayilan < imlecOncesiRakam) {
            if (bicimli[yeniImlec].isDigit()) sayilan++
            yeniImlec++
        }
        editText.setSelection(yeniImlec)
    }
}
