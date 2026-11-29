package com.Lumos.gearnote

import android.content.Context
import android.os.Bundle
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.ArrayAdapter
import android.widget.TextView
import android.widget.Toast
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import java.util.Calendar

// 2. ekran: Araç Bilgileri formu. Hem yeni araç eklemek hem de var olan aracı güncellemek için kullanılır.
class AracEkleEkrani : Fragment(R.layout.ekran_arac_ekle) {

    companion object {
        private const val ARG_ARAC_ID = "aracId"

        // Formu bu aracın bilgileriyle dolu açar; Kaydet aracı günceller.
        fun guncelle(aracId: Long) = AracEkleEkrani().apply {
            arguments = bundleOf(ARG_ARAC_ID to aracId)
        }
    }

    // Güncelleme modundaysa güncellenen aracın id'si, yeni araç ekleniyorsa null
    private val guncellenenId: Long?
        get() = arguments?.getLong(ARG_ARAC_ID)

    // Menüde "Araç Ekle" sadece yeni araç eklenirken kırmızı görünsün diye
    val guncellemeModu: Boolean get() = guncellenenId != null

    private val cekisSecenekleri = listOf(
        "Önden Çekiş",
        "Arkadan İtiş",
        "4x4",
        "Zincir",
        "Kayış",
        "Şaft"
    )

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val actCekis = view.findViewById<MaterialAutoCompleteTextView>(R.id.actCekis)
        actCekis.setAdapter(ArrayAdapter(requireContext(), R.layout.satir_acilir_liste, cekisSecenekleri))

        // Km yazılırken binlik nokta koy: 350000 -> 350.000
        val etKm = view.findViewById<TextInputEditText>(R.id.etKm)
        etKm.addTextChangedListener(BinlikNoktaIzleyici(etKm))

        // Güncelleme modu: başlığı değiştir, alanları aracın bilgileriyle doldur
        // (ekran döndürülünce kullanıcının yazdıklarının üstüne yazmamak için sadece ilk açılışta)
        val guncellenecek = guncellenenId?.let { AracDeposu.bul(it) }
        if (guncellenecek != null) {
            view.findViewById<TextView>(R.id.tvBaslik).text = "Aracı Güncelle"
            if (savedInstanceState == null) {
                view.findViewById<TextInputEditText>(R.id.etMarka).setText(guncellenecek.marka)
                view.findViewById<TextInputEditText>(R.id.etModel).setText(guncellenecek.model)
                view.findViewById<TextInputEditText>(R.id.etYil).setText(guncellenecek.yil.toString())
                etKm.setText(guncellenecek.km.toString()) // binlik noktayı watcher koyar
                view.findViewById<TextInputEditText>(R.id.etMotorHacmi).setText(guncellenecek.motorHacmi)
                actCekis.setText(guncellenecek.cekis, false) // false: açılır listeyi açma
            }
        }

        view.findViewById<MaterialButton>(R.id.btnKaydet).setOnClickListener {
            kaydet(view)
        }
    }

    private fun kaydet(view: View) {
        val marka = alan(view, R.id.tilMarka, R.id.etMarka)
        val model = alan(view, R.id.tilModel, R.id.etModel)
        val yil = alan(view, R.id.tilYil, R.id.etYil)
        val km = alan(view, R.id.tilKm, R.id.etKm).replace(".", "") // kayıtta noktasız sayı: "350000"
        val motorHacmi = alan(view, R.id.tilMotorHacmi, R.id.etMotorHacmi)

        val tilCekis = view.findViewById<TextInputLayout>(R.id.tilCekis)
        val cekis = view.findViewById<MaterialAutoCompleteTextView>(R.id.actCekis).text.toString().trim()
        tilCekis.error = if (cekis.isEmpty()) "Çekiş seçin" else null

        // Üretim yılı mantıklı bir aralıkta mı?
        val buYil = Calendar.getInstance().get(Calendar.YEAR)
        val yilGecerli = yil.toIntOrNull()?.let { it in 1900..(buYil + 1) } ?: false
        if (yil.isNotEmpty() && !yilGecerli) {
            view.findViewById<TextInputLayout>(R.id.tilYil).error = "1900 ile ${buYil + 1} arası bir yıl girin"
        }

        val hepsiDolu = listOf(marka, model, yil, km, motorHacmi, cekis).all { it.isNotEmpty() }
        if (!hepsiDolu || !yilGecerli) return

        klavyeyiKapat(view)

        // GEÇİCİ: Şimdilik bellekteki listeye kaydediliyor. Room aşamasında veritabanına kaydedilecek.
        val id = guncellenenId
        if (id != null) {
            // Güncelleme: bilgileri değiştir, araç detayına geri dön
            AracDeposu.guncelle(Arac(id, marka, model, yil.toInt(), km.toInt(), motorHacmi, cekis))
            Toast.makeText(requireContext(), "Araç güncellendi", Toast.LENGTH_SHORT).show()
            parentFragmentManager.popBackStack()
        } else {
            // Yeni araç: ekle, Garajım'a geç
            val yeniArac = AracDeposu.ekle(marka, model, yil.toInt(), km.toInt(), motorHacmi, cekis)
            BakimDeposu.ornekBakimlarEkle(yeniArac) // GEÇİCİ: Room aşamasında kitapçıktan gelecek
            Toast.makeText(requireContext(), "Araç kaydedildi", Toast.LENGTH_SHORT).show()
            (requireActivity() as AnaAktivite).anaEkraniDegistir(GarajEkrani())
        }
    }

    // Alanın yazısını döndürür; boşsa kutunun altına hata yazar.
    private fun alan(view: View, tilId: Int, etId: Int): String {
        val til = view.findViewById<TextInputLayout>(tilId)
        val metin = view.findViewById<TextInputEditText>(etId).text?.toString()?.trim().orEmpty()
        til.error = if (metin.isEmpty()) "Bu alan boş bırakılamaz" else null
        return metin
    }

    private fun klavyeyiKapat(view: View) {
        val imm = requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(view.windowToken, 0)
    }
}
