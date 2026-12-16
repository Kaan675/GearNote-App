package com.Lumos.gearnote

import android.content.DialogInterface
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import com.google.android.material.button.MaterialButtonToggleGroup
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.room.withTransaction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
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

    // belgeEkleyici: "Fiş Ekle" için ekranın kamera / galeri yardımcısı (BelgeEkleyici ekran oluşurken kurulmalı)
    fun goster(fragment: Fragment, belgeEkleyici: BelgeEkleyici, bakim: Bakim, aracAdi: String, aracKm: Int,
               tamamlaninca: () -> Unit) {
        val context = fragment.requireContext()
        val gorunum = LayoutInflater.from(context).inflate(R.layout.pencere_bakim_tamamla, null)

        // Fişler kayıtla birlikte kaydedilir; pencere kaydedilmeden kapanırsa çekilen / kopyalanan dosyalar silinir
        gorunum.findViewById<TextView>(R.id.tvPencereArac).text = aracAdi
        val fisler = BelgeListesi(gorunum.findViewById(R.id.llFisler))
        gorunum.findViewById<View>(R.id.btnFisEkle).setOnClickListener {
            belgeEkleyici.sor("Fiş Ekle") { secilen ->
                fragment.viewLifecycleOwner.lifecycleScope.launch { fisler.ekle(secilen, BelgeTuru.BAKIM_FISI) }
            }
        }

        val etTarih = gorunum.findViewById<TextInputEditText>(R.id.etTamamTarih)
        val etKm = gorunum.findViewById<TextInputEditText>(R.id.etTamamKm)
        val etTutar = gorunum.findViewById<TextInputEditText>(R.id.etTamamTutar)
        val etServis = gorunum.findViewById<TextInputEditText>(R.id.etTamamServis)
        val etNot = gorunum.findViewById<TextInputEditText>(R.id.etTamamNot)
        val tilTarih = gorunum.findViewById<TextInputLayout>(R.id.tilTamamTarih)
        val tilKm = gorunum.findViewById<TextInputLayout>(R.id.tilTamamKm)

        // Genel kontrolde "Kontrol edildi / Değiştirildi" seçimi
        val genel = bakim.genelId?.let { GenelBakimlar.bul(it) }
        val tgSonuc = gorunum.findViewById<MaterialButtonToggleGroup>(R.id.tgTamamSonuc)
        tgSonuc.visibility = if (genel != null) View.VISIBLE else View.GONE

        etKm.addTextChangedListener(BinlikNoktaIzleyici(etKm))
        etTutar.addTextChangedListener(BinlikNoktaIzleyici(etTutar))

        // Hazır değerler: bugünün tarihi ve aracın kayıtlı km'si
        etTarih.setText(LocalDate.now().format(tarihBicimi))
        etKm.setText(aracKm.toString())

        etTarih.setOnClickListener {
            val secili = tarihiCoz(etTarih.text.toString()) ?: LocalDate.now()
            val takvim = MaterialDatePicker.Builder.datePicker()
                .setTitleText("Yapıldığı tarih")
                .setSelection(secili.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
                .setCalendarConstraints(gecmisTarihSiniri()) // Bugünden sonraki günler seçilemez
                .build()
            takvim.addOnPositiveButtonClickListener { ms ->
                etTarih.setText(Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate().format(tarihBicimi))
                tilTarih.error = null
            }
            takvim.show(fragment.childFragmentManager, "tamamTakvim")
        }

        val pencere = MaterialAlertDialogBuilder(context, R.style.GearNote_Pencere)
            .setBackground(ContextCompat.getDrawable(context, R.drawable.pencere))
            .setTitle(genel?.kalem ?: "${islemiAyir(bakim.islem).first} değiştirildi")
            .setView(gorunum)
            .setNegativeButton("Vazgeç", null)
            .setPositiveButton("Kaydet", null) // Tıklamayı aşağıda ayarlıyoruz: hata varsa pencere kapanmasın
            .show()
        var kaydediliyor = false
        pencere.setOnDismissListener { if (!kaydediliyor) fisler.vazgec(context.applicationContext) }

        pencere.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
            val tarih = tarihiCoz(etTarih.text.toString())
            val km = etKm.text.toString().noktasizSayi()
            tilTarih.error = when {
                tarih == null -> "Tarih seçin"
                tarih.isAfter(LocalDate.now()) -> "İleri bir tarih olamaz" // Elle yazılırsa diye
                else -> null
            }
            tilKm.error = if (km == null) "Km'yi yazın" else null
            if (tarih == null || tarih.isAfter(LocalDate.now()) || km == null) return@setOnClickListener

            val degistirildi = genel != null && tgSonuc.checkedButtonId == R.id.btnDegistirildi
            val kayit = GecmisBakim(
                id = 0,
                aracId = bakim.aracId,
                // Genel kontrolde geçmişe ne yapıldığı yazılır: "Fren balatası kontrolü" / "Fren balatası değişimi"
                islem = when {
                    genel == null -> bakim.islem
                    degistirildi -> genel.degisimAdi
                    else -> genel.kontrolAdi
                },
                tarih = tarih,
                km = km,
                tutar = etTutar.text.toString().noktasizSayi(),
                servisYeri = etServis.text.toString().trim(),
                not = etNot.text.toString().trim()
            )
            kaydediliyor = true
            pencere.dismiss()

            // Tek işlem: yaklaşanlardan sil + geçmişe ekle + sonrakini ekle + (yeni km büyükse) aracın km'sini güncelle
            // + eklenen fişleri kayda bağla. Biri başarısız olursa hiçbiri yapılmaz (fiş dosyaları da silinir).
            val db = Veritabani.getir(context)
            fragment.viewLifecycleOwner.lifecycleScope.launch {
                try {
                    // Kitapçık planından ya da parça ömründen geldiyse bir sonrakini hesapla
                    val sonraki = BakimHesaplayici.sonraki(db, bakim, km, tarih, degistirildi)
                    db.withTransaction {
                        val gecmisId = db.bakimlar().tamamla(bakim, kayit, sonraki)
                        db.araclar().kmArtir(bakim.aracId, km)
                        fisler.veritabaninaYaz(db, bakim.aracId, gecmisId = gecmisId)
                    }
                    fisler.kaydedildi()
                    // Eski kart silinip yerine bir sonraki geldiği için kullanıcı yeni tarihi görsün:
                    // "Akü değişimi kaydedildi. Sonraki: 06.12.2027"
                    Toast.makeText(context, tamamlamaMesaji(kayit.islem, sonraki), Toast.LENGTH_LONG).show()
                    tamamlaninca()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e("GearNote", "Bakım kaydedilemedi", e)
                    fisler.vazgec(context.applicationContext)
                    Toast.makeText(context, "Bakım kaydedilemedi, tekrar deneyin.", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    // "Akü değişimi kaydedildi. Sonraki: 06.12.2027" / "... Sonraki: 06.12.2027 ya da 75.000 km"
    // Bir sonraki yoksa (elle girilmiş tek seferlik bakım) sadece kaydedildiği söylenir.
    // GecmisBakimPenceresi de kullanır (elle eklenen kayıt bir kartı güncellediyse).
    fun tamamlamaMesaji(islem: String, sonraki: Bakim?): String {
        val ne = listOfNotNull(
            sonraki?.sonTarih?.format(tarihBicimi),
            sonraki?.sonKm?.let { "${it.binlikNokta()} km" }
        ).joinToString(" ya da ")
        return if (ne.isEmpty()) "$islem bakım geçmişine eklendi." else "$islem kaydedildi. Sonraki: $ne"
    }

    private fun tarihiCoz(metin: String): LocalDate? =
        try { LocalDate.parse(metin.trim(), tarihBicimi) } catch (e: DateTimeParseException) { null }
}
