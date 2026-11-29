package com.Lumos.gearnote

import android.content.DialogInterface
import android.view.LayoutInflater
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

// "Tamamlandı" penceresi: tarih, km, tutar, servis yeri ve not sorar,
// bakımı yaklaşanlardan çıkarıp aracın bakım geçmişine ekler.
// Yaklaşan Bakımlar ekranında ve araç detayında kullanılır.
object BakimTamamlaPenceresi {

    private val tarihBicimi = DateTimeFormatter.ofPattern("dd.MM.yyyy")

    fun goster(fragment: Fragment, bakim: Bakim, tamamlaninca: () -> Unit) {
        val context = fragment.requireContext()
        val gorunum = LayoutInflater.from(context).inflate(R.layout.pencere_bakim_tamamla, null)

        val etTarih = gorunum.findViewById<TextInputEditText>(R.id.etTamamTarih)
        val etKm = gorunum.findViewById<TextInputEditText>(R.id.etTamamKm)
        val etTutar = gorunum.findViewById<TextInputEditText>(R.id.etTamamTutar)
        val etServis = gorunum.findViewById<TextInputEditText>(R.id.etTamamServis)
        val etNot = gorunum.findViewById<TextInputEditText>(R.id.etTamamNot)
        val tilTarih = gorunum.findViewById<TextInputLayout>(R.id.tilTamamTarih)
        val tilKm = gorunum.findViewById<TextInputLayout>(R.id.tilTamamKm)

        etKm.addTextChangedListener(BinlikNoktaIzleyici(etKm))
        etTutar.addTextChangedListener(BinlikNoktaIzleyici(etTutar))

        // Hazır değerler: bugünün tarihi ve aracın kayıtlı km'si
        etTarih.setText(LocalDate.now().format(tarihBicimi))
        AracDeposu.bul(bakim.aracId)?.let { etKm.setText(it.km.toString()) }

        etTarih.setOnClickListener {
            val secili = tarihiCoz(etTarih.text.toString()) ?: LocalDate.now()
            val takvim = MaterialDatePicker.Builder.datePicker()
                .setTitleText("Yapıldığı tarih")
                .setSelection(secili.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
                .build()
            takvim.addOnPositiveButtonClickListener { ms ->
                etTarih.setText(Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate().format(tarihBicimi))
                tilTarih.error = null
            }
            takvim.show(fragment.childFragmentManager, "tamamTakvim")
        }

        val aracAdi = AracDeposu.bul(bakim.aracId)?.model.orEmpty()
        val pencere = MaterialAlertDialogBuilder(context, R.style.GearNote_Pencere)
            .setBackground(ContextCompat.getDrawable(context, R.drawable.pencere))
            .setTitle("${bakim.islem} tamamlandı")
            .setMessage(aracAdi)
            .setView(gorunum)
            .setNegativeButton("Vazgeç", null)
            .setPositiveButton("Kaydet", null) // Tıklamayı aşağıda ayarlıyoruz: hata varsa pencere kapanmasın
            .show()

        pencere.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
            val tarih = tarihiCoz(etTarih.text.toString())
            val km = etKm.text.toString().noktasizSayi()
            tilTarih.error = if (tarih == null) "Tarih seçin" else null
            tilKm.error = if (km == null) "Km'yi yazın" else null
            if (tarih == null || km == null) return@setOnClickListener

            BakimDeposu.tamamla(
                bakim = bakim,
                tarih = tarih,
                km = km,
                tutar = etTutar.text.toString().noktasizSayi(),
                servisYeri = etServis.text.toString().trim(),
                not = etNot.text.toString().trim()
            )
            pencere.dismiss()
            Toast.makeText(context, "Bakım geçmişine eklendi", Toast.LENGTH_SHORT).show()
            tamamlaninca()
        }
    }

    private fun tarihiCoz(metin: String): LocalDate? =
        try { LocalDate.parse(metin.trim(), tarihBicimi) } catch (e: DateTimeParseException) { null }
}
