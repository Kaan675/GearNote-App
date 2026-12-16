package com.Lumos.gearnote

import android.content.DialogInterface
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.widget.ArrayAdapter
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.room.withTransaction
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

// Araç detayında Bakım Geçmişi'ne elle kayıt ekleme ve var olan kaydı düzenleme / silme penceresi.
// Örn. "Geçen ay aküyü değiştirdim" -> Bakım Ekle. Yanlış girilen kayda dokununca -> Düzenle / Sil.
// "Tamamlandı" penceresinin görünümünü (pencere_bakim_tamamla) kullanır; ek olarak en üstte İşlem kutusu görünür.
object GecmisBakimPenceresi {

    private val tarihBicimi = DateTimeFormatter.ofPattern("dd.MM.yyyy")

    // İşlem kutusunda öneri olarak çıkanlar; listede olmayan bir işlem de yazılabilir
    private val ONERILER = GenelBakimlar.LISTE.map { it.kalem } + listOf("Lastik", "Rot balans", "Silecek")

    // kayit == null -> yeni kayıt (Bakım Ekle), dolu -> düzenleme (Kaydet + Sil)
    // yaklasanlar: aracın yaklaşan bakımları; adları öneri listesinin başına konur, böylece seçilen işlem
    // kartın adıyla birebir eşleşir ve yeni kayıt o kartı günceller.
    // belgeEkleyici: "Fiş Ekle" için ekranın kamera / galeri yardımcısı (BelgeEkleyici ekran oluşurken kurulmalı)
    fun goster(fragment: Fragment, belgeEkleyici: BelgeEkleyici, aracId: Long, aracAdi: String, aracKm: Int,
               yaklasanlar: List<Bakim>, kayit: GecmisBakim?, bitince: () -> Unit) {
        val context = fragment.requireContext()
        val gorunum = LayoutInflater.from(context).inflate(R.layout.pencere_bakim_tamamla, null)

        // Fişler: düzenlemede kayıtlı olanlar listelenir; yeni eklenenler Kaydet'le birlikte kaydedilir,
        // pencere kaydedilmeden kapanırsa dosyaları silinir
        gorunum.findViewById<TextView>(R.id.tvPencereArac).text = aracAdi
        val fisler = BelgeListesi(gorunum.findViewById(R.id.llFisler))
        if (kayit != null) {
            fragment.viewLifecycleOwner.lifecycleScope.launch {
                try {
                    fisler.kayitlilariGoster(Veritabani.getir(context).kitapciklar().gecmisinBelgeleri(kayit.id))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e("GearNote", "Fişler yüklenemedi", e) // Pencere fişsiz de kullanılabilir
                }
            }
        }
        gorunum.findViewById<View>(R.id.btnFisEkle).setOnClickListener {
            belgeEkleyici.sor("Fiş Ekle") { secilen ->
                fragment.viewLifecycleOwner.lifecycleScope.launch { fisler.ekle(secilen, BelgeTuru.BAKIM_FISI) }
            }
        }

        val tilIslem = gorunum.findViewById<TextInputLayout>(R.id.tilIslem)
        val actIslem = gorunum.findViewById<MaterialAutoCompleteTextView>(R.id.actIslem)
        val tgSonuc = gorunum.findViewById<MaterialButtonToggleGroup>(R.id.tgTamamSonuc)
        val etTarih = gorunum.findViewById<TextInputEditText>(R.id.etTamamTarih)
        val etKm = gorunum.findViewById<TextInputEditText>(R.id.etTamamKm)
        val etTutar = gorunum.findViewById<TextInputEditText>(R.id.etTamamTutar)
        val etServis = gorunum.findViewById<TextInputEditText>(R.id.etTamamServis)
        val etNot = gorunum.findViewById<TextInputEditText>(R.id.etTamamNot)
        val tilTarih = gorunum.findViewById<TextInputLayout>(R.id.tilTamamTarih)
        val tilKm = gorunum.findViewById<TextInputLayout>(R.id.tilTamamKm)

        tilIslem.visibility = View.VISIBLE
        tgSonuc.visibility = View.VISIBLE
        val oneriler = (yaklasanlar.map { islemiAyir(it.islem).first } + ONERILER).distinct()
        actIslem.setAdapter(ArrayAdapter(context, R.layout.satir_acilir_liste, oneriler))
        etKm.addTextChangedListener(BinlikNoktaIzleyici(etKm))
        etTutar.addTextChangedListener(BinlikNoktaIzleyici(etTutar))

        if (kayit == null) {
            // Yeni kayıt: bugünün tarihi, aracın km'si, varsayılan "Değiştirildi"
            tgSonuc.check(R.id.btnDegistirildi)
            etTarih.setText(LocalDate.now().format(tarihBicimi))
            etKm.setText(aracKm.toString())
        } else {
            // Düzenleme: kaydın bilgileriyle doldur. "Akü kontrolü" -> İşlem "Akü" + "Kontrol edildi"
            val (kalem, kontrol) = islemiAyir(kayit.islem)
            actIslem.setText(kalem, false)
            tgSonuc.check(if (kontrol) R.id.btnKontrolEdildi else R.id.btnDegistirildi)
            etTarih.setText(kayit.tarih.format(tarihBicimi))
            etKm.setText(kayit.km.toString())
            etTutar.setText(kayit.tutar?.toString().orEmpty())
            etServis.setText(kayit.servisYeri)
            etNot.setText(kayit.not)
        }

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
            takvim.show(fragment.childFragmentManager, "gecmisTakvim")
        }

        val yapici = MaterialAlertDialogBuilder(context, R.style.GearNote_Pencere)
            .setBackground(ContextCompat.getDrawable(context, R.drawable.pencere))
            .setTitle(if (kayit == null) "Bakım Ekle" else "Bakımı Düzenle")
            .setView(gorunum)
            .setNegativeButton("Vazgeç", null)
            .setPositiveButton("Kaydet", null) // Tıklamayı aşağıda ayarlıyoruz: hata varsa pencere kapanmasın
        if (kayit != null) yapici.setNeutralButton("Sil") { _, _ -> silmeyiSor(fragment, kayit, bitince) }
        val pencere = yapici.show()
        var kaydediliyor = false
        pencere.setOnDismissListener { if (!kaydediliyor) fisler.vazgec(context.applicationContext) }

        pencere.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
            // "Akü değişimi" yazılmışsa da kalem "Akü" olarak alınır; ek, seçilen duruma göre konur
            val kalem = islemiAyir(actIslem.text.toString().trim()).first
            val tarih = tarihiCoz(etTarih.text.toString())
            val km = etKm.text.toString().noktasizSayi()
            tilIslem.error = if (kalem.isEmpty()) "Ne yapıldığını yazın" else null
            tilTarih.error = when {
                tarih == null -> "Tarih seçin"
                tarih.isAfter(LocalDate.now()) -> "İleri bir tarih olamaz"
                else -> null
            }
            tilKm.error = if (km == null) "Km'yi yazın" else null
            if (kalem.isEmpty() || tarih == null || tarih.isAfter(LocalDate.now()) || km == null) return@setOnClickListener

            val kontrol = tgSonuc.checkedButtonId == R.id.btnKontrolEdildi
            val yeni = GecmisBakim(
                id = kayit?.id ?: 0,
                aracId = aracId,
                islem = if (kontrol) "$kalem kontrolü" else "$kalem değişimi",
                tarih = tarih,
                km = km,
                tutar = etTutar.text.toString().noktasizSayi(),
                servisYeri = etServis.text.toString().trim(),
                not = etNot.text.toString().trim()
            )
            kaydediliyor = true
            pencere.dismiss()
            kaydet(fragment, yeni, yeniKayit = kayit == null, fisler, bitince)
        }
    }

    // Yeni kayıt eklenir ya da var olan güncellenir; km aracınkinden büyükse aracın km'si de artar.
    // Yeni kayıt aracın yaklaşan bir kartıyla eşleşirse kart da "Tamamlandı" denmiş gibi yeniden hesaplanır.
    // Hepsi tek işlem: biri başarısız olursa hiçbiri yapılmaz.
    // Eklenen fişler de aynı işlemde kayda bağlanır.
    private fun kaydet(fragment: Fragment, kayit: GecmisBakim, yeniKayit: Boolean, fisler: BelgeListesi,
                       bitince: () -> Unit) {
        val context = fragment.requireContext().applicationContext
        val db = Veritabani.getir(context)
        fragment.viewLifecycleOwner.lifecycleScope.launch {
            try {
                val sonraki = db.withTransaction {
                    val yeniKart = if (yeniKayit) yaklasaniGuncelle(db, kayit) else null
                    val gecmisId = if (yeniKayit) db.bakimlar().gecmiseEkle(kayit)
                                   else { db.bakimlar().gecmisGuncelle(kayit); kayit.id }
                    db.araclar().kmArtir(kayit.aracId, kayit.km)
                    fisler.veritabaninaYaz(db, kayit.aracId, gecmisId = gecmisId)
                    yeniKart
                }
                fisler.kaydedildi()
                val mesaj = when {
                    sonraki != null -> BakimTamamlaPenceresi.tamamlamaMesaji(kayit.islem, sonraki)
                    yeniKayit -> "Bakım geçmişine eklendi"
                    else -> "Bakım kaydı güncellendi"
                }
                Toast.makeText(context, mesaj, if (sonraki != null) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()
                bitince()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("GearNote", "Bakım kaydı kaydedilemedi", e)
                fisler.vazgec(context)
                Toast.makeText(context, "Bakım kaydı kaydedilemedi, tekrar deneyin.", Toast.LENGTH_LONG).show()
            }
        }
    }

    // Elle eklenen kayıt aracın yaklaşan bir kartıyla aynı kalemse (büyük/küçük harf fark etmez) kartı yeniler:
    // eski kart silinir, yerine kaydın km'si ve tarihinden hesaplanan bir sonraki konur. Yeni kartı döner.
    // Kart güncellenmez (null döner) eğer:
    //  - eşleşen kart yoksa,
    //  - aynı kalemin geçmişte bu kayıttan daha yeni bir kaydı varsa (kart zaten ondan hesaplandı; eski bir
    //    kaydı sonradan girmek kartı geri götürmesin),
    //  - kayıt "Kontrol edildi" ama kart genel kontrol değilse (plan ve parça kartları değişimdir),
    //  - bir sonraki hesaplanamıyorsa (plan / parça bulunamadı): kart olduğu gibi kalır.
    // Kayıt veritabanına eklenmeden önce çağrılır.
    private suspend fun yaklasaniGuncelle(db: Veritabani, kayit: GecmisBakim): Bakim? {
        val (kalem, kontrol) = islemiAyir(kayit.islem)
        val ayniKalem = { islem: String -> islemiAyir(islem).first.equals(kalem, ignoreCase = true) }

        val kart = db.bakimlar().aracinYaklasanlari(kayit.aracId).firstOrNull { ayniKalem(it.islem) } ?: return null
        if (kontrol && kart.genelId == null) return null
        val dahaYeniVar = db.bakimlar().aracinGecmisi(kayit.aracId)
            .any { ayniKalem(it.islem) && it.tarih.isAfter(kayit.tarih) }
        if (dahaYeniVar) return null

        val sonraki = BakimHesaplayici.sonraki(db, kart, kayit.km, kayit.tarih, degistirildi = !kontrol) ?: return null
        db.bakimlar().yaklasanSil(kart)
        db.bakimlar().yaklasanEkle(sonraki)
        return sonraki
    }

    private fun silmeyiSor(fragment: Fragment, kayit: GecmisBakim, bitince: () -> Unit) {
        val context = fragment.requireContext()
        MaterialAlertDialogBuilder(context, R.style.GearNote_Pencere)
            .setBackground(ContextCompat.getDrawable(context, R.drawable.pencere))
            .setTitle("Kayıt silinsin mi?")
            .setMessage("\"${kayit.islem}\" (${kayit.tarih.format(tarihBicimi)}) bakım geçmişinden silinecek. Bu işlem geri alınamaz.")
            .setNegativeButton("Vazgeç", null)
            .setPositiveButton("Sil") { _, _ ->
                val uygulama = context.applicationContext
                fragment.viewLifecycleOwner.lifecycleScope.launch {
                    try {
                        Veritabani.getir(uygulama).bakimlar().gecmisSil(kayit)
                        Toast.makeText(uygulama, "Kayıt silindi", Toast.LENGTH_SHORT).show()
                        bitince()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.e("GearNote", "Bakım kaydı silinemedi", e)
                        Toast.makeText(uygulama, "Kayıt silinemedi, tekrar deneyin.", Toast.LENGTH_LONG).show()
                    }
                }
            }
            .show()
    }

    private fun tarihiCoz(metin: String): LocalDate? =
        try { LocalDate.parse(metin.trim(), tarihBicimi) } catch (e: DateTimeParseException) { null }
}
