package com.Lumos.gearnote

import android.content.Context
import android.os.Bundle
import android.util.Log
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.withStarted
import androidx.room.withTransaction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import com.google.android.material.button.MaterialButton
import com.google.android.material.checkbox.MaterialCheckBox
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

// Parça ekleme / güncelleme formu
class ParcaEkleEkrani : Fragment(R.layout.ekran_parca_ekle) {

    companion object {
        private const val ARG_ARAC_ID = "aracId"
        private const val ARG_PARCA_ID = "parcaId"
        private const val BEKLEYEN_ANAHTARI = "bekleyenBelgeler"
        private const val ARACLA_GELDI_UYARISI =
            "Araçla gelen parçada değişim hatırlatması oluşmaz. Hatırlatma için işareti kaldırıp takıldığı km ve tarihi yazın."

        // Bu araca yeni parça ekler
        fun yeni(aracId: Long) = ParcaEkleEkrani().apply {
            arguments = bundleOf(ARG_ARAC_ID to aracId)
        }

        // Var olan parçayı dolu açar; Kaydet günceller, "Söküldü" butonu görünür
        fun guncelle(parcaId: Long) = ParcaEkleEkrani().apply {
            arguments = bundleOf(ARG_PARCA_ID to parcaId)
        }
    }

    private val tarihBicimi = DateTimeFormatter.ofPattern("dd.MM.yyyy")

    private val db by lazy { Veritabani.getir(requireContext()) }

    // Güncelleme modundaysa parçanın id'si, yeni parça ekleniyorsa null
    private val parcaId: Long?
        get() = arguments?.takeIf { it.containsKey(ARG_PARCA_ID) }?.getLong(ARG_PARCA_ID)

    // Güncelleme modunda veritabanından yüklenen parça ve aracının km'si
    private var guncellenen: Parca? = null
    private var aracKm: Int? = null
    private var kaydediliyor = false // Kaydet'e basıldı, kayıt sürüyor (çift kaydı önler)

    // Fatura / fotoğraf: kamera, galeri ya da dosya. Eklenenler Kaydet'e basılınca parçayla birlikte kaydedilir.
    private val belgeEkleyici = BelgeEkleyici(this)
    private var belgeListesi: BelgeListesi? = null

    // Eklenen ama henüz kaydedilmemiş belgeler. Görünümde değil burada tutulur; ekran dönünce kaybolmaz.
    private val bekleyenBelgeler = mutableListOf<BelgeListesi.Bekleyen>()

    private lateinit var kok: View
    private fun <T : View> bul(id: Int): T = kok.findViewById(id)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        savedInstanceState?.getStringArrayList(BEKLEYEN_ANAHTARI)?.let { bekleyenBelgeler += BelgeListesi.yazidan(it) }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putStringArrayList(BEKLEYEN_ANAHTARI, BelgeListesi.yaziya(bekleyenBelgeler))
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        kok = view

        val belgeler = BelgeListesi(bul(R.id.llParcaBelgeleri), bekleyenBelgeler)
        belgeListesi = belgeler
        fun belgeEkle(baslik: String, tur: BelgeTuru) = belgeEkleyici.sor(baslik) { secilen ->
            viewLifecycleOwner.lifecycleScope.launch { belgeler.ekle(secilen, tur) }
        }
        bul<MaterialButton>(R.id.btnParcaFatura).setOnClickListener { belgeEkle("Fatura Ekle", BelgeTuru.FATURA) }
        bul<MaterialButton>(R.id.btnParcaFoto).setOnClickListener { belgeEkle("Fotoğraf Ekle", BelgeTuru.PARCA_FOTO) }

        // Parça numarası kutusundaki kamera: etiketin fotoğrafından numarayı okur
        bul<TextInputLayout>(R.id.tilParcaNo).setEndIconOnClickListener {
            belgeEkleyici.sor("Parça Numarasını Oku", sadeceResim = true) { secilen ->
                viewLifecycleOwner.lifecycleScope.launch { numarayiOku(secilen, belgeler) }
            }
        }

        bul<MaterialAutoCompleteTextView>(R.id.actKategori)
            .setAdapter(ArrayAdapter(requireContext(), R.layout.satir_acilir_liste, PARCA_KATEGORILERI))
        bul<MaterialAutoCompleteTextView>(R.id.actTur)
            .setAdapter(ArrayAdapter(requireContext(), R.layout.satir_acilir_liste, ParcaTuru.entries.map { it.etiket }))

        // Binlik nokta: 145000 -> 145.000
        for (id in listOf(R.id.etTakildigiKm, R.id.etFiyat, R.id.etOmurKm)) {
            val et = bul<TextInputEditText>(id)
            et.addTextChangedListener(BinlikNoktaIzleyici(et))
        }

        // "Araçla birlikte geldi" işaretliyse tarih ve km sorulmaz. O zaman takıldığı km/tarih bilinmediği için
        // ömür girilse bile değişim hatırlatması hesaplanamaz; kullanıcı bunu ömür kutusunun altında görür.
        val cbAraclaGeldi = bul<MaterialCheckBox>(R.id.cbAraclaGeldi)
        cbAraclaGeldi.setOnCheckedChangeListener { _, isaretli ->
            bul<LinearLayout>(R.id.llTakilmaBilgisi).visibility = if (isaretli) View.GONE else View.VISIBLE
            bul<TextInputLayout>(R.id.tilOmurKm).helperText = if (isaretli) ARACLA_GELDI_UYARISI else null
        }

        // Tarih alanına dokununca takvim açılır
        bul<TextInputEditText>(R.id.etTakilmaTarihi).setOnClickListener { takvimiAc() }

        bul<MaterialButton>(R.id.btnParcaKaydet).setOnClickListener { kaydet() }

        // Güncelleme modu: parçayı veritabanından yükle
        val id = parcaId
        if (id != null) {
            bul<TextView>(R.id.tvParcaFormBaslik).text = "Parçayı Güncelle"
            viewLifecycleOwner.lifecycleScope.launch {
                val parca = db.parcalar().parca(id) ?: run { viewLifecycleOwner.withStarted { parentFragmentManager.popBackStack() }; return@launch }
                guncellenen = parca
                aracKm = db.araclar().kayit(parca.aracId)?.km
                if (savedInstanceState == null) formuDoldur(parca)
                sokulduButonunuKur(parca)
                guvenliOku("Belgeler yüklenemedi") { db.kitapciklar().parcaninBelgeleri(id) }
                    ?.let { belgeler.kayitlilariGoster(it) }
            }
        } else {
            // Yeni parça: takılma tarihi bugün olarak hazır gelir (ekran döndürülünce kullanıcının seçtiği korunur)
            if (savedInstanceState == null) {
                bul<TextInputEditText>(R.id.etTakilmaTarihi).setText(LocalDate.now().format(tarihBicimi))
            }
            // Takıldığı km'nin aracın km'sini geçmediğini kontrol etmek için aracın km'si
            viewLifecycleOwner.lifecycleScope.launch {
                aracKm = guvenliOku("Araç bilgisi yüklenemedi") {
                    db.araclar().kayit(requireArguments().getLong(ARG_ARAC_ID))?.km
                }
            }
        }
    }

    private fun formuDoldur(parca: Parca) {
        bul<TextInputEditText>(R.id.etParcaAdi).setText(parca.ad)
        bul<MaterialAutoCompleteTextView>(R.id.actKategori).setText(parca.kategori, false)
        bul<MaterialAutoCompleteTextView>(R.id.actTur).setText(parca.tur.etiket, false)
        bul<TextInputEditText>(R.id.etParcaMarka).setText(parca.markaModel)
        bul<TextInputEditText>(R.id.etParcaNo).setText(parca.parcaNo.orEmpty())
        bul<MaterialCheckBox>(R.id.cbAraclaGeldi).isChecked = parca.araclaGeldi // dinleyici uyarıyı da gösterir
        bul<TextInputEditText>(R.id.etTakilmaTarihi).setText(parca.takilmaTarihi?.format(tarihBicimi).orEmpty())
        bul<TextInputEditText>(R.id.etTakildigiKm).setText(parca.takildigiKm?.toString().orEmpty())
        bul<TextInputEditText>(R.id.etFiyat).setText(parca.fiyat?.toString().orEmpty())
        bul<TextInputEditText>(R.id.etServisYeri).setText(parca.servisYeri)
        bul<TextInputEditText>(R.id.etOmurKm).setText(parca.omurKm?.toString().orEmpty())
        bul<TextInputEditText>(R.id.etOmurAy).setText(parca.omurAy?.toString().orEmpty())
        bul<TextInputEditText>(R.id.etParcaNot).setText(parca.not)
    }

    // ---------------- Kaydet ----------------

    private fun kaydet() {
        if (kaydediliyor) return // Kayıt sürerken ikinci basış görmezden gelinir
        val ad = metin(R.id.etParcaAdi)
        val kategori = bul<MaterialAutoCompleteTextView>(R.id.actKategori).text.toString().trim()
        val tur = ParcaTuru.etiketten(bul<MaterialAutoCompleteTextView>(R.id.actTur).text.toString().trim())
        val araclaGeldi = bul<MaterialCheckBox>(R.id.cbAraclaGeldi).isChecked
        val tarihMetni = metin(R.id.etTakilmaTarihi)
        val tarih = tarihiCoz(tarihMetni)
        val takildigiKm = metin(R.id.etTakildigiKm).noktasizSayi()

        // Zorunlu alanlar
        var gecerli = true
        fun kontrol(tilId: Int, dogru: Boolean, hata: String) {
            bul<TextInputLayout>(tilId).error = if (dogru) null else hata
            if (!dogru) gecerli = false
        }
        kontrol(R.id.tilParcaAdi, ad.isNotEmpty(), "Parça adını yazın")
        kontrol(R.id.tilKategori, kategori.isNotEmpty(), "Kategori seçin")
        kontrol(R.id.tilTur, tur != null, "Tür seçin")
        // Araçla gelmediyse ne zaman ve kaç km'de takıldığı zorunlu; tarih ileride olamaz.
        // Km aracınkinden büyükse hata değil: araç o km'ye gelmiş ama km'si güncellenmemiş olabilir (aşağıda sorulur).
        val tarihHatasi = when {
            araclaGeldi -> null
            tarih == null -> "Takılma tarihini seçin"
            tarih.isAfter(LocalDate.now()) -> "İleri bir tarih olamaz"
            else -> null
        }
        kontrol(R.id.tilTakilmaTarihi, tarihHatasi == null, tarihHatasi.orEmpty())
        val mevcutKm = aracKm // Alan (var) olduğu için yerel kopya: null kontrolünden sonra güvenle kullanılır
        val kmHatasi = when {
            araclaGeldi -> null
            takildigiKm == null -> "Takıldığı km'yi yazın"
            else -> null
        }
        kontrol(R.id.tilTakildigiKm, kmHatasi == null, kmHatasi.orEmpty())
        // Ömür 0 olursa değişim hemen "zamanı geldi" görünür; boş bırakılabilir ama 0 olamaz
        val omurKm = metin(R.id.etOmurKm).noktasizSayi()
        val omurAy = metin(R.id.etOmurAy).toIntOrNull()
        kontrol(R.id.tilOmurKm, omurKm == null || omurKm > 0, "0'dan büyük olmalı")
        kontrol(R.id.tilOmurAy, omurAy == null || omurAy > 0, "0'dan büyük olmalı")
        if (!gecerli || tur == null) return

        val eski = guncellenen
        if (parcaId != null && eski == null) return // Güncellenecek parça henüz yüklenmedi
        val parca = Parca(
            id = eski?.id ?: 0,
            aracId = eski?.aracId ?: requireArguments().getLong(ARG_ARAC_ID),
            ad = ad,
            kategori = kategori,
            tur = tur,
            markaModel = metin(R.id.etParcaMarka),
            parcaNo = metin(R.id.etParcaNo).ifEmpty { null },
            araclaGeldi = araclaGeldi,
            takilmaTarihi = if (araclaGeldi) null else tarih,
            takildigiKm = if (araclaGeldi) null else takildigiKm,
            fiyat = metin(R.id.etFiyat).noktasizSayi(),
            servisYeri = metin(R.id.etServisYeri),
            omurKm = omurKm,
            omurAy = omurAy,
            not = metin(R.id.etParcaNot),
            sokulmeTarihi = eski?.sokulmeTarihi, // Sökülme bilgisi sadece "Söküldü" butonuyla değişir
            sokulduguKm = eski?.sokulduguKm
        )

        klavyeyiKapat()
        // Takıldığı km aracın km'sinden büyükse önce sorulur; onaylanırsa aracın km'si de aynı işlemde artar
        val yeniKm = parca.takildigiKm?.takeIf { mevcutKm != null && it > mevcutKm }
        if (yeniKm != null && mevcutKm != null) {
            kmGuncellensinMi(yeniKm, mevcutKm, "Takıldığı km") { yaz(parca, eski, yeniKm) }
        } else {
            yaz(parca, eski, null)
        }
    }

    // Aracın kayıtlı km'sinden büyük bir km girildi: araç km'si güncellensin mi diye sorar.
    // Yazım hatası (örn. 2.700.000) sessizce aracın km'sini bozmasın diye onay istenir.
    private fun kmGuncellensinMi(yeniKm: Int, mevcutKm: Int, neKm: String, onay: () -> Unit) {
        MaterialAlertDialogBuilder(requireContext(), R.style.GearNote_Pencere)
            .setBackground(ContextCompat.getDrawable(requireContext(), R.drawable.pencere))
            .setTitle("Aracın km'si güncellensin mi?")
            .setMessage("$neKm (${yeniKm.binlikNokta()}), aracın kayıtlı km'sinden (${mevcutKm.binlikNokta()}) büyük. " +
                "Kaydedince aracın km'si ${yeniKm.binlikNokta()} olarak güncellenecek.")
            .setNegativeButton("Vazgeç", null)
            .setPositiveButton("Güncelle ve Kaydet") { _, _ -> onay() }
            .show()
    }

    // Parçayı, yaklaşan değişimini, belgelerini ve (yeniKm verildiyse) aracın km'sini kaydeder
    private fun yaz(parca: Parca, eski: Parca?, yeniKm: Int?) {
        val context = requireContext()
        // Kayıt başladı: buton kapanır, ikinci basışta aynı parça bir daha eklenmez
        val btnKaydet = bul<MaterialButton>(R.id.btnParcaKaydet)
        kaydediliyor = true
        btnKaydet.isEnabled = false
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                // Parça, yaklaşan değişimi, eklenen belgeler ve aracın km'si tek işlem: biri başarısız olursa hiçbiri kaydedilmez
                db.withTransaction {
                    yeniKm?.let { db.araclar().kmArtir(parca.aracId, it) }
                    val kaydedilen = if (eski != null) {
                        db.parcalar().guncelle(parca); parca
                    } else {
                        parca.copy(id = db.parcalar().ekle(parca))
                    }
                    // Ömür girildiyse bir sonraki değişim Yaklaşan Bakımlar'a düşer
                    BakimHesaplayici.parcaninBakiminiKur(db, kaydedilen)
                    belgeListesi?.veritabaninaYaz(db, kaydedilen.aracId, parcaId = kaydedilen.id)
                }
                belgeListesi?.kaydedildi()
                // Km arttıysa yaklaşan bakım bildirimi hemen kontrol edilir (km penceresindeki gibi)
                if (yeniKm != null) runCatching { BakimHatirlatici.kontrolEt(context.applicationContext) } // Bildirim kontrolü kaydı bozmaz
                Toast.makeText(context, if (eski != null) "Parça güncellendi" else "Parça eklendi", Toast.LENGTH_SHORT).show()
                // Kayıt sürerken uygulama arka plana alındıysa ekran geçişi geri dönünce yapılır (bkz. AnaAktivite)
                viewLifecycleOwner.withStarted { parentFragmentManager.popBackStack() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Kayıt başarısız: kullanıcıya söylenir, buton tekrar açılır
                Log.e("GearNote", "Parça kaydedilemedi", e)
                Toast.makeText(context, "Parça kaydedilemedi, tekrar deneyin.", Toast.LENGTH_LONG).show()
                kaydediliyor = false
                btnKaydet.isEnabled = true
            }
        }
    }

    // Parçayı kaydedip bir önceki ekrana döner (Söküldü / Geri Al için).
    // yeniKm verildiyse (söküldüğü km aracınkinden büyük) aracın km'si de aynı işlemde artar.
    private fun parcayiKaydetVeDon(parca: Parca, mesaj: String, yeniKm: Int? = null) {
        val context = requireContext()
        viewLifecycleOwner.lifecycleScope.launch {
            db.withTransaction {
                db.parcalar().guncelle(parca)
                BakimHesaplayici.parcaninBakiminiKur(db, parca) // Sökülünce yaklaşan değişimi kalkar
                yeniKm?.let { db.araclar().kmArtir(parca.aracId, it) }
            }
            if (yeniKm != null) runCatching { BakimHatirlatici.kontrolEt(context.applicationContext) } // Bildirim kontrolü kaydı bozmaz
            Toast.makeText(context, mesaj, Toast.LENGTH_SHORT).show()
            viewLifecycleOwner.withStarted { parentFragmentManager.popBackStack() }
        }
    }

    // ---------------- Söküldü ----------------

    private fun sokulduButonunuKur(parca: Parca) {
        val buton = bul<MaterialButton>(R.id.btnSokuldu)
        buton.visibility = View.VISIBLE

        if (!parca.takili) {
            // Yanlışlıkla işaretlendiyse geri alınabilsin
            buton.text = "Sökülmeyi Geri Al"
            buton.setOnClickListener {
                parcayiKaydetVeDon(parca.copy(sokulmeTarihi = null, sokulduguKm = null), "Parça tekrar takılı")
            }
            return
        }

        buton.setOnClickListener {
            // Kaç km'de söküldüğünü sor; aracın şu anki km'si hazır yazılı gelir
            val kutu = layoutInflater.inflate(R.layout.pencere_sokuldu, null)
            val tilKm = kutu.findViewById<TextInputLayout>(R.id.tilSokulduKm)
            val etKm = kutu.findViewById<TextInputEditText>(R.id.etSokulduKm)
            etKm.addTextChangedListener(BinlikNoktaIzleyici(etKm))
            aracKm?.let { etKm.setText(it.toString()) }

            val pencere = MaterialAlertDialogBuilder(requireContext(), R.style.GearNote_Pencere)
                .setBackground(ContextCompat.getDrawable(requireContext(), R.drawable.pencere))
                .setTitle("${parca.ad} söküldü mü?")
                .setView(kutu)
                .setNegativeButton("Vazgeç", null)
                .setPositiveButton("Söküldü", null) // Tıklama aşağıda: km hatalıysa pencere kapanmasın
                .show()

            pencere.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener {
                // Söküldüğü km, takıldığı km'den küçük olamaz (araçla gelen parçada takıldığı km bilinmez)
                val sokulduguKm = etKm.text.toString().noktasizSayi()
                val takildigiKm = parca.takildigiKm
                if (sokulduguKm != null && takildigiKm != null && sokulduguKm < takildigiKm) {
                    tilKm.error = "Takıldığı km'den (${takildigiKm.binlikNokta()}) küçük olamaz"
                    return@setOnClickListener
                }
                pencere.dismiss()
                val sokulmus = parca.copy(sokulmeTarihi = LocalDate.now(), sokulduguKm = sokulduguKm)
                val mesaj = "Parça söküldü olarak işaretlendi"
                // Söküldüğü km aracınkinden büyükse önce sorulur (takıldığı km'deki gibi)
                val mevcutKm = aracKm
                if (sokulduguKm != null && mevcutKm != null && sokulduguKm > mevcutKm) {
                    kmGuncellensinMi(sokulduguKm, mevcutKm, "Söküldüğü km") { parcayiKaydetVeDon(sokulmus, mesaj, sokulduguKm) }
                } else {
                    parcayiKaydetVeDon(sokulmus, mesaj)
                }
            }
        }
    }

    // Fotoğraftaki numarayı okur. Tek numara bulunursa kutuya yazılır, birden fazlaysa hangisi olduğu sorulur.
    // Numara yazılırsa fotoğraf da parçanın fotoğrafı olarak eklenir (Kaydet'e basılınca); yazılmazsa
    // kameranın çektiği fotoğraf silinir. Okuma başarısız olursa uygulama çökmez, elle yazılması istenir.
    private suspend fun numarayiOku(secilen: BelgeEkleyici.Secilen, belgeler: BelgeListesi) {
        val context = requireContext().applicationContext
        val kutu = bul<TextInputLayout>(R.id.tilParcaNo)
        kutu.helperText = "Numara okunuyor…"
        val adaylar = try {
            ParcaNoOkuyucu.oku(context, BelgeEkleyici.adres(context, secilen))
        } catch (e: CancellationException) {
            BelgeEkleyici.vazgec(context, secilen) // Ekrandan çıkıldı: fotoğraf sahipsiz kalmasın
            throw e
        } catch (e: Exception) {
            Log.e("GearNote", "Parça numarası okunamadı", e)
            null
        } finally {
            kutu.helperText = null
        }

        fun sec(numara: String) {
            val et = bul<TextInputEditText>(R.id.etParcaNo)
            et.setText(numara)
            et.setSelection(numara.length)
            Toast.makeText(requireContext(), "Numara fotoğraftan okundu, doğruluğunu kontrol edin", Toast.LENGTH_LONG).show()
            viewLifecycleOwner.lifecycleScope.launch { belgeler.ekle(secilen, BelgeTuru.PARCA_FOTO) }
        }

        when {
            adaylar == null -> {
                BelgeEkleyici.vazgec(context, secilen)
                Toast.makeText(requireContext(), "Fotoğraf okunamadı. Numarayı elle yazabilirsiniz.", Toast.LENGTH_LONG).show()
            }
            adaylar.isEmpty() -> {
                BelgeEkleyici.vazgec(context, secilen)
                Toast.makeText(requireContext(),
                    "Fotoğrafta parça numarası bulunamadı. Etiketi yakından ve net çekip tekrar deneyin ya da elle yazın.",
                    Toast.LENGTH_LONG).show()
            }
            adaylar.size == 1 -> sec(adaylar[0])
            else -> MaterialAlertDialogBuilder(requireContext(), R.style.GearNote_Pencere)
                .setBackground(ContextCompat.getDrawable(requireContext(), R.drawable.pencere))
                .setTitle("Hangisi parça numarası?")
                .setItems(adaylar.toTypedArray()) { _, i -> sec(adaylar[i]) }
                .setNegativeButton("Vazgeç") { pencere, _ -> pencere.cancel() }
                .setOnCancelListener { BelgeEkleyici.vazgec(context, secilen) }
                .show()
        }
    }

    override fun onDestroyView() {
        belgeListesi = null
        super.onDestroyView()
    }

    // Formdan kaydetmeden gerçekten çıkıldıysa (geri tuşu, uygulamayı kapatma) bekleyen belge dosyaları silinir.
    // Ekran döndürülünce de buraya gelinir; o zaman form hemen yeniden açılacağı için dosyalar korunur.
    override fun onDestroy() {
        val aktivite = requireActivity()
        if (!aktivite.isChangingConfigurations && (isRemoving || aktivite.isFinishing)) {
            BelgeListesi.dosyalariSil(aktivite.applicationContext, bekleyenBelgeler)
        }
        super.onDestroy()
    }

    // ---------------- Yardımcılar ----------------

    private fun takvimiAc() {
        val secili = tarihiCoz(metin(R.id.etTakilmaTarihi)) ?: LocalDate.now()
        val takvim = MaterialDatePicker.Builder.datePicker()
            .setTitleText("Takılma tarihi")
            .setSelection(secili.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
            .setCalendarConstraints(gecmisTarihSiniri()) // Bugünden sonraki günler seçilemez
            .build()
        takvim.addOnPositiveButtonClickListener { milisaniye ->
            val tarih = Instant.ofEpochMilli(milisaniye).atZone(ZoneOffset.UTC).toLocalDate()
            bul<TextInputEditText>(R.id.etTakilmaTarihi).setText(tarih.format(tarihBicimi))
            bul<TextInputLayout>(R.id.tilTakilmaTarihi).error = null
        }
        takvim.show(childFragmentManager, "takvim")
    }

    private fun tarihiCoz(metin: String): LocalDate? =
        try { LocalDate.parse(metin, tarihBicimi) } catch (e: DateTimeParseException) { null }

    private fun metin(id: Int): String = bul<TextView>(id).text?.toString()?.trim().orEmpty()

    private fun klavyeyiKapat() {
        val imm = requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(kok.windowToken, 0)
    }
}
