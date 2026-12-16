package com.Lumos.gearnote

import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.util.TypedValue
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.withStarted
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.util.Locale

// Araç detayı: Garajım'da bir araç kartına dokununca açılır.
class AracDetayEkrani : Fragment(R.layout.ekran_arac_detay) {

    companion object {
        private const val ARG_ARAC_ID = "aracId"
        private val JANT_CAPI = Regex("(\\d{2})x[\\d.]+")      // 16x7J -> 16
        private val LASTIK_CAPI = Regex("R\\s?(\\d{2})")       // 205/55 R16 -> 16

        fun yeni(aracId: Long) = AracDetayEkrani().apply {
            arguments = bundleOf(ARG_ARAC_ID to aracId)
        }
    }

    private val aracId: Long get() = requireArguments().getLong(ARG_ARAC_ID)
    private val db by lazy { Veritabani.getir(requireContext()) }

    // Bakım Ekle / Tamamlandı pencerelerindeki "Fiş Ekle" için kamera / galeri (pencere açıkken hedef verilir)
    private val belgeEkleyici = BelgeEkleyici(this)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        for (id in listOf(R.id.rvAracParcalari, R.id.rvAracBakimlari, R.id.rvAracParcaBakimlari, R.id.rvBakimGecmisi)) {
            view.findViewById<RecyclerView>(id).layoutManager = LinearLayoutManager(requireContext())
        }
        view.findViewById<MaterialButton>(R.id.btnGuncelle).setOnClickListener {
            (requireActivity() as AnaAktivite).ekranAc(AracEkleEkrani.guncelle(aracId))
        }
        view.findViewById<MaterialButton>(R.id.btnTumParcalar).setOnClickListener {
            (requireActivity() as AnaAktivite).ekranAc(ParcalarEkrani.yeni(aracId))
        }
        view.findViewById<MaterialButton>(R.id.btnAracSil).setOnClickListener { silmeyiSor() }
        view.findViewById<View>(R.id.cardMasraflar).setOnClickListener {
            (requireActivity() as AnaAktivite).ekranAc(MasraflarEkrani.yeni(aracId))
        }
    }

    // ---------------- Aracı Sil ----------------

    // Onay sorulur; "Sil" denirse araç silinir. Bakımları, bakım geçmişi ve parçaları veritabanındaki
    // CASCADE kuralıyla kendiliğinden silinir; kitapçıklar (SET_NULL) "Araç seçilmedi" olarak kalır.
    private fun silmeyiSor() {
        viewLifecycleOwner.lifecycleScope.launch {
            val arac = db.araclar().kayit(aracId) ?: return@launch
            val ad = db.araclar().bilgileriyle(aracId)?.gorunenAd ?: "Araç"
            val context = requireContext()
            MaterialAlertDialogBuilder(context, R.style.GearNote_Pencere)
                .setBackground(ContextCompat.getDrawable(context, R.drawable.pencere))
                .setTitle("$ad silinsin mi?")
                .setMessage("Aracın yaklaşan bakımları, bakım geçmişi ve parçaları da silinir. Bu işlem geri alınamaz.\n\n" +
                    "Eklediğiniz kitapçıklar silinmez, \"Araç seçilmedi\" olarak kalır.")
                .setNegativeButton("Vazgeç", null)
                .setPositiveButton("Sil") { _, _ -> sil(arac) }
                .show()
        }
    }

    private fun sil(arac: AracKaydi) {
        val aktivite = requireActivity() as AnaAktivite
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                db.araclar().sil(arac)
                Toast.makeText(aktivite, "Araç silindi", Toast.LENGTH_SHORT).show()
                // Garajım'a dön; geri tuşu silinmiş aracın detayına götürmesin diye geçmiş temizlenir
                // Silme sürerken uygulama arka plana alındıysa ekran geçişi geri dönünce yapılır (bkz. AnaAktivite)
                viewLifecycleOwner.withStarted { aktivite.anaEkraniDegistir(GarajEkrani()) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("GearNote", "Araç silinemedi", e)
                Toast.makeText(aktivite, "Araç silinemedi, tekrar deneyin.", Toast.LENGTH_LONG).show()
            }
        }
    }

    // onResume'da dolduruyoruz: güncelleme / parça / bakım ekranlarından dönünce yeni bilgiler görünsün diye.
    override fun onResume() {
        super.onResume()
        doldur()
    }

    private fun doldur() {
        viewLifecycleOwner.lifecycleScope.launch { guvenliOku("Araç bilgileri yüklenemedi") {
            val arac = db.araclar().bilgileriyle(aracId) ?: run {
                viewLifecycleOwner.withStarted { parentFragmentManager.popBackStack() } // Araç bulunamazsa geri dön
                return@launch
            }
            val kasa = arac.kasaId?.let { db.katalog().kasa(it) }
            val motor = arac.motorId?.let { db.katalog().motor(it) }
            // Motor / paket bilinmiyorsa kasanın bütün seçenekleri gösterilir
            val kasaMotorlari = kasa?.let { db.katalog().motorlar(it.id) }.orEmpty()
            val kasaPaketleri = kasa?.let { db.katalog().paketler(it.id) }.orEmpty()
            // Aracın şanzıman tipi + yılı (+ motoru) ile eşleşen şanzımanlar
            val sanzimanlar = if (kasa != null && arac.sanzimanTipi != null)
                db.katalog().eslesenSanzimanlar(kasa.id, arac.sanzimanTipi, arac.yil, arac.motorId) else emptyList()
            val parcalar = db.parcalar().aracinParcalari(arac.id)
            val bakimlar = db.bakimlar().aracinYaklasanlari(arac.id)
            val gecmis = db.bakimlar().aracinGecmisi(arac.id)
            // Parça ve bakım kartlarındaki 📎 için aracın belgeleri: parçaya / bakım kaydına göre
            val belgeler = db.kitapciklar().aracinBelgeleri(arac.id)
            val parcaBelgeleri = belgeler.filter { it.parcaId != null }.groupBy { it.parcaId!! }
            val gecmisBelgeleri = belgeler.filter { it.gecmisId != null }.groupBy { it.gecmisId!! }
            val belgeAc: (List<Kitapcik>) -> Unit = { BelgeEkleyici.belgeleriAc(requireContext(), it) }
            val view = view ?: return@launch

            // 1. Başlık ve araç bilgileri
            view.findViewById<ImageView>(R.id.imgAracDetay).setImageResource(
                if (arac.tip == AracTipleri.MOTOSIKLET) R.drawable.motosiklet else R.drawable.otomobil
            )
            view.findViewById<TextView>(R.id.tvAracBaslik).text = arac.gorunenAd

            val bilgiler = view.findViewById<LinearLayout>(R.id.llAracBilgileri)
            bilgiler.removeAllViews()
            satirEkle(bilgiler, "Üretim Yılı", arac.yil.toString())
            // Km satırına dokununca km güncellenir (haftalık km hatırlatmasıyla aynı pencere)
            satirEkle(bilgiler, "Km", "${arac.km.binlikNokta()}  ✎").apply {
                setBackgroundResource(TypedValue().also {
                    requireContext().theme.resolveAttribute(android.R.attr.selectableItemBackground, it, true)
                }.resourceId)
                setOnClickListener {
                    KmGuncellePenceresi.goster(requireContext(), viewLifecycleOwner.lifecycleScope, listOf(arac),
                        ertelenebilir = false) { doldur() }
                }
            }
            satirEkle(bilgiler, "Motor", motor?.let { AracEkleEkrani.motorEtiketi(it) } ?: arac.motorAdi.ifEmpty { "Bilinmiyor" })
            if (kasaPaketleri.isNotEmpty()) {
                satirEkle(bilgiler, "Paket", kasaPaketleri.find { it.id == arac.paketId }?.ad ?: "Bilinmiyor")
            }
            satirEkle(bilgiler, "Şanzıman", SanzimanTipleri.etiket(arac.sanzimanTipi))
            satirEkle(bilgiler, "Çekiş", arac.cekis)

            // 2. Teknik bilgiler: aracın kasası ve motoru katalogda varsa oradan gelir
            teknikBilgileriDoldur(view, arac, kasa, motor, kasaMotorlari, kasaPaketleri, sanzimanlar)

            // Takılı parçalar: en fazla 3 tanesi özet olarak, gerisi "Tüm Parçalar" ekranında
            val takiliParcalar = parcalar.filter { it.takili }
                .sortedWith(compareBy({ PARCA_KATEGORILERI.indexOf(it.kategori) }, { it.ad }))
            view.findViewById<RecyclerView>(R.id.rvAracParcalari).apply {
                adapter = ParcaKartlari(takiliParcalar.take(3), kategoriBasliklari = false, parcaBelgeleri, belgeAc) { parca ->
                    (requireActivity() as AnaAktivite).ekranAc(ParcaEkleEkrani.guncelle(parca.id))
                }
                visibility = if (takiliParcalar.isEmpty()) View.GONE else View.VISIBLE
            }
            view.findViewById<TextView>(R.id.tvParcaOzetYok).visibility =
                if (takiliParcalar.isEmpty()) View.VISIBLE else View.GONE
            view.findViewById<MaterialButton>(R.id.btnTumParcalar).text =
                if (takiliParcalar.size > 3) "Tüm Parçalar (${takiliParcalar.size})" else "Tüm Parçalar"

            // 3. Bu araca ait yaklaşan bakımlar: önce aracın kendi bakımları, sonra eklenen parçaların değişimleri
            val (parcaBakimlari, aracBakimlari) = bakimlar.partition { it.parcaId != null }
            val parcaHaritasi = parcalar.associateBy { it.id }
            val tamamla: (Bakim) -> Unit = { bakim ->
                // Tamamlanınca ekranı yeniden doldur: bakım geçmişe geçer, km değişmiş olabilir
                BakimTamamlaPenceresi.goster(this@AracDetayEkrani, belgeEkleyici, bakim, arac.gorunenAd, arac.km) { doldur() }
            }
            view.findViewById<RecyclerView>(R.id.rvAracBakimlari).apply {
                adapter = BakimKartlari(aracBakimlari, mapOf(arac.id to arac), parcaHaritasi, tamamla)
                visibility = if (aracBakimlari.isEmpty()) View.GONE else View.VISIBLE
            }
            view.findViewById<RecyclerView>(R.id.rvAracParcaBakimlari).apply {
                adapter = BakimKartlari(parcaBakimlari, mapOf(arac.id to arac), parcaHaritasi, tamamla)
                visibility = if (parcaBakimlari.isEmpty()) View.GONE else View.VISIBLE
            }
            view.findViewById<TextView>(R.id.tvAracParcaBakimBaslik).visibility =
                if (parcaBakimlari.isEmpty()) View.GONE else View.VISIBLE
            view.findViewById<TextView>(R.id.tvAracBakimYok).visibility =
                if (bakimlar.isEmpty()) View.VISIBLE else View.GONE

            // 4. Bakım geçmişi (en yeni en üstte). Karta dokununca düzenle / sil; altta "Bakım Ekle"
            view.findViewById<MaterialButton>(R.id.btnBakimEkle).setOnClickListener {
                GecmisBakimPenceresi.goster(this@AracDetayEkrani, belgeEkleyici, arac.id, arac.gorunenAd, arac.km,
                    bakimlar, null) { doldur() }
            }
            view.findViewById<RecyclerView>(R.id.rvBakimGecmisi).apply {
                adapter = GecmisBakimKartlari(gecmis, gecmisBelgeleri, belgeAc) { kayit ->
                    GecmisBakimPenceresi.goster(this@AracDetayEkrani, belgeEkleyici, arac.id, arac.gorunenAd, arac.km,
                        bakimlar, kayit) { doldur() }
                }
                visibility = if (gecmis.isEmpty()) View.GONE else View.VISIBLE
            }
            view.findViewById<TextView>(R.id.tvGecmisYok).visibility =
                if (gecmis.isEmpty()) View.VISIBLE else View.GONE

            // 5. Masraflar özeti (ayrıntısı Masraflar ekranında)
            val masraf = Masraflar.hesapla(gecmis, parcalar)
            val masrafKutusu = view.findViewById<LinearLayout>(R.id.llMasraflar)
            masrafKutusu.removeAllViews()
            if (masraf.kalemler.isEmpty()) {
                satirEkle(masrafKutusu, "Henüz tutar girilmedi", "")
            } else {
                satirEkle(masrafKutusu, "Toplam", masraf.toplam.tl())
                satirEkle(masrafKutusu, "Bakım", masraf.bakimToplami.tl())
                satirEkle(masrafKutusu, "Parça", masraf.parcaToplami.tl())
            }
            satirEkle(masrafKutusu, "Ayrıntılar", "→").findViewById<TextView>(R.id.tvDeger)
                .setTextColor(ContextCompat.getColor(requireContext(), R.color.gn_menu_secili_yazi))
        } }
    }

    // Motor yağı, sıvılar, lastik.
    //  - Motor biliniyorsa sadece onun değerleri; bilinmiyorsa kasadaki bütün motorların yağ bilgisi
    //  - Paket biliniyorsa sadece onun lastiği; bilinmiyorsa bütün paketlerin lastikleri
    //  - Hiçbir bilgi yoksa "kitapçık bilgisi bulunamadı" yazısı görünür
    private fun teknikBilgileriDoldur(
        view: View, arac: AracBilgisi, kasa: Kasa?, motor: Motor?, kasaMotorlari: List<Motor>, kasaPaketleri: List<Paket>,
        sanzimanlar: List<Sanziman>
    ) {
        val kutu = view.findViewById<LinearLayout>(R.id.llTeknikBilgiler)
        val yokYazisi = view.findViewById<TextView>(R.id.tvTeknikYok)
        val kisayol = view.findViewById<TextView>(R.id.tvTeknikKisayol)
        // Önceki satırları temizle (sabit yazılar hariç)
        for (i in kutu.childCount - 1 downTo 0) {
            val cocuk = kutu.getChildAt(i)
            if (cocuk != yokYazisi && cocuk != kisayol) kutu.removeViewAt(i)
        }
        var satirSayisi = 0
        fun satir(etiket: String, deger: String): View {
            satirSayisi++
            return satirEkle(kutu, etiket, deger, kutu.indexOfChild(yokYazisi))
        }
        fun baslik(metin: String) { altBaslikEkle(kutu, metin, kutu.indexOfChild(yokYazisi)) }
        fun ipucu(metin: String) { altBaslikEkle(kutu, metin, kutu.indexOfChild(yokYazisi), boyut = 12f, ustBosluk = 2) }

        // ---- Motora bağlı bilgiler ----
        if (motor != null) {
            yagYazisi(motor)?.let { satir("Motor yağı", it) }
            motor.antifrizLt?.let { satir("Antifriz", "${lt(it)} lt") }
            motor.bataryaKwh?.let { satir("Batarya", "${lt(it)} kWh") }
        } else if (kasaMotorlari.isNotEmpty()) {
            baslik("Motorunuzu seçmediniz. Bu kasadaki motorların yağ bilgisi:")
            kasaMotorlari.forEach { m -> satir(m.ad, yagYazisi(m) ?: m.bataryaKwh?.let { "Batarya ${lt(it)} kWh" } ?: "-") }
        }

        // ---- Şanzıman (tip + yıl + motor ile eşleşen) ----
        // Birden fazla eşleşme varsa (motor bilinmiyorsa) hepsi listelenir
        if (sanzimanlar.size > 1) baslik("Motorunuza göre şanzımanınız bunlardan biridir:")
        sanzimanlar.forEach { s ->
            val yag = listOfNotNull(s.yagLt?.let { "${lt(it)} lt" }, s.yagTipi).joinToString(" – ")
            satir(if (sanzimanlar.size > 1) s.ad else "Şanzıman", if (sanzimanlar.size > 1) yag.ifEmpty { "-" } else listOf(s.ad, yag).filter { it.isNotEmpty() }.joinToString("\n"))
        }

        // ---- Pakete bağlı bilgiler (lastik) ----
        val paket = kasaPaketleri.find { it.id == arac.paketId }
        if (paket != null) {
            paket.lastikOlcusu?.let { satir("Lastik ölçüsü", it) }
            paket.lastikBasinci?.let { satir("Lastik basıncı", it) }
        } else if (kasaPaketleri.isNotEmpty()) {
            baslik("Paketinizi seçmediniz. Lastiğinizin yanağındaki ölçüyle karşılaştırın:")
            kasaPaketleri.forEach { p ->
                satir(p.ad, listOfNotNull(p.lastikOlcusu, p.lastikBasinci).joinToString("\n"))
            }
        }

        // ---- Kasaya bağlı bilgiler ----
        kasa?.frenHidroligi?.let { satir("Fren hidroliği", it) }
        // Jant bilgisi (ANKUSI). Bijon düzeni ve merkez delik kasanın bütün sürümlerinde aynıdır.
        kasa?.bijonDuzeni?.let { satir("Bijon düzeni", it) }
        kasa?.merkezDelikMm?.let { satir("Jant merkez deliği", "${lt(it)} mm") }
        // Fabrika jantı sürüme göre değişir:
        //  - Paketin lastik ölçüsü biliniyorsa (R16) sadece o çaptaki jant gösterilir
        //  - Bilinmiyorsa sadece çaplar (16″ · 17″); ayrıntılar (16x7J ET48) satıra dokununca açılır
        kasa?.fabrikaJanti?.let { yazi ->
            val jantlar = yazi.split(", ").filter { it.isNotBlank() }
            val paketCaplari = paket?.lastikOlcusu?.let { lastik ->
                LASTIK_CAPI.findAll(lastik).map { it.groupValues[1].toInt() }.toSet()
            }.orEmpty()
            val uyanlar = jantlar.filter { j -> jantCaplari(j).any { it in paketCaplari } }
            if (uyanlar.isNotEmpty()) {
                satir("Fabrika jantı", uyanlar.joinToString("\n") { j ->
                    "${jantCaplari(j).joinToString("/") { "$it″" }} ($j)"
                })
            } else {
                val caplar = jantlar.flatMap { jantCaplari(it) }.distinct().sorted()
                if (caplar.isNotEmpty()) {
                    val kisa = caplar.joinToString(" · ") { "$it″" }
                    val kapali = "$kisa\n(ayrıntı için dokunun)"
                    var acik = false
                    val jantSatiri = satir(if (caplar.size > 1) "Jant çapı seçenekleri" else "Jant çapı", kapali)
                    jantSatiri.setOnClickListener {
                        acik = !acik
                        jantSatiri.findViewById<TextView>(R.id.tvDeger).text =
                            if (acik) "$kisa\n${jantlar.joinToString("\n")}" else kapali
                    }
                    if (caplar.size > 1) {
                        ipucu("Lastiğinizin yanağındaki R'den sonraki sayı jant çapınızdır (205/55 R16 → 16″).")
                    }
                }
            }
        }

        yokYazisi.visibility = if (satirSayisi == 0) View.VISIBLE else View.GONE
        view.findViewById<TextView>(R.id.tvTeknikUyari).visibility = if (satirSayisi == 0) View.GONE else View.VISIBLE

        // Motor ya da paket bilinmiyorsa güncelleme formuna kısayol
        val eksikVar = (motor == null && kasaMotorlari.isNotEmpty()) || (paket == null && kasaPaketleri.isNotEmpty()) ||
            (kasa != null && arac.sanzimanTipi == null)
        kisayol.visibility = if (eksikVar) View.VISIBLE else View.GONE
        kisayol.setOnClickListener {
            (requireActivity() as AnaAktivite).ekranAc(AracEkleEkrani.guncelle(aracId))
        }
    }

    // "5,25 lt – 0W-20"
    private fun yagYazisi(motor: Motor): String? =
        listOfNotNull(motor.motorYagiLt?.let { "${lt(it)} lt" }, motor.motorYagiTipi).joinToString(" – ").ifEmpty { null }

    private fun altBaslikEkle(kutu: LinearLayout, metin: String, sira: Int, boyut: Float = 14f, ustBosluk: Int = 8) {
        val yazi = TextView(requireContext()).apply {
            text = metin
            setTextColor(requireContext().getColor(R.color.gn_ipucu))
            textSize = boyut
            setPadding(0, (ustBosluk * resources.displayMetrics.density).toInt(), 0, 0)
        }
        kutu.addView(yazi, sira)
    }

    // "16x7J ET48" -> [16]   "ön 18x8J · arka 19x9J" -> [18, 19]
    private fun jantCaplari(jant: String): List<Int> =
        JANT_CAPI.findAll(jant).map { it.groupValues[1].toInt() }.distinct().toList()

    // 7.5 -> "7,5"   6.0 -> "6"
    private fun lt(sayi: Double): String =
        if (sayi % 1.0 == 0.0) sayi.toInt().toString() else String.format(Locale.forLanguageTag("tr"), "%.1f", sayi)

    // sira: satırın kutudaki yeri (-1 = en sona)
    private fun satirEkle(kutu: LinearLayout, etiket: String, deger: String, sira: Int = -1): View {
        val satir = LayoutInflater.from(requireContext()).inflate(R.layout.satir_bilgi, kutu, false)
        satir.findViewById<TextView>(R.id.tvEtiket).text = etiket
        satir.findViewById<TextView>(R.id.tvDeger).text = deger
        kutu.addView(satir, sira)
        return satir
    }
}
