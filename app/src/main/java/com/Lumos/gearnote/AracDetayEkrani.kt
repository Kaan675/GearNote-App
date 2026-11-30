package com.Lumos.gearnote

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import kotlinx.coroutines.launch
import java.util.Locale

// Araç detayı: Garajım'da bir araç kartına dokununca açılır.
class AracDetayEkrani : Fragment(R.layout.ekran_arac_detay) {

    companion object {
        private const val ARG_ARAC_ID = "aracId"

        fun yeni(aracId: Long) = AracDetayEkrani().apply {
            arguments = bundleOf(ARG_ARAC_ID to aracId)
        }
    }

    private val aracId: Long get() = requireArguments().getLong(ARG_ARAC_ID)
    private val db by lazy { Veritabani.getir(requireContext()) }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        for (id in listOf(R.id.rvAracParcalari, R.id.rvAracBakimlari, R.id.rvBakimGecmisi)) {
            view.findViewById<RecyclerView>(id).layoutManager = LinearLayoutManager(requireContext())
        }
        view.findViewById<MaterialButton>(R.id.btnGuncelle).setOnClickListener {
            (requireActivity() as AnaAktivite).ekranAc(AracEkleEkrani.guncelle(aracId))
        }
        view.findViewById<MaterialButton>(R.id.btnTumParcalar).setOnClickListener {
            (requireActivity() as AnaAktivite).ekranAc(ParcalarEkrani.yeni(aracId))
        }
    }

    // onResume'da dolduruyoruz: güncelleme / parça / bakım ekranlarından dönünce yeni bilgiler görünsün diye.
    override fun onResume() {
        super.onResume()
        doldur()
    }

    private fun doldur() {
        viewLifecycleOwner.lifecycleScope.launch {
            val arac = db.araclar().bilgileriyle(aracId) ?: run {
                parentFragmentManager.popBackStack() // Araç bulunamazsa geri dön
                return@launch
            }
            val kasa = arac.kasaId?.let { db.katalog().kasa(it) }
            val motor = arac.motorId?.let { db.katalog().motor(it) }
            // Motor / paket bilinmiyorsa kasanın bütün seçenekleri gösterilir
            val kasaMotorlari = kasa?.let { db.katalog().motorlar(it.id) }.orEmpty()
            val kasaPaketleri = kasa?.let { db.katalog().paketler(it.id) }.orEmpty()
            val parcalar = db.parcalar().aracinParcalari(arac.id)
            val bakimlar = db.bakimlar().aracinYaklasanlari(arac.id)
            val gecmis = db.bakimlar().aracinGecmisi(arac.id)
            val view = view ?: return@launch

            // 1. Başlık ve araç bilgileri
            view.findViewById<ImageView>(R.id.imgAracDetay).setImageResource(
                if (arac.tip == AracTipleri.MOTOSIKLET) R.drawable.motosiklet else R.drawable.otomobil
            )
            view.findViewById<TextView>(R.id.tvAracBaslik).text = "${arac.markaAdi} ${arac.modelAdi}"

            val bilgiler = view.findViewById<LinearLayout>(R.id.llAracBilgileri)
            bilgiler.removeAllViews()
            satirEkle(bilgiler, "Üretim Yılı", arac.yil.toString())
            satirEkle(bilgiler, "Km", arac.km.binlikNokta())
            satirEkle(bilgiler, "Motor", motor?.let { AracEkleEkrani.motorEtiketi(it) } ?: arac.motorAdi.ifEmpty { "Bilinmiyor" })
            if (kasaPaketleri.isNotEmpty()) {
                satirEkle(bilgiler, "Paket", kasaPaketleri.find { it.id == arac.paketId }?.ad ?: "Bilinmiyor")
            }
            satirEkle(bilgiler, "Çekiş", arac.cekis)

            // 2. Teknik bilgiler: aracın kasası ve motoru katalogda varsa oradan gelir
            teknikBilgileriDoldur(view, arac, kasa, motor, kasaMotorlari, kasaPaketleri)

            // Takılı parçalar: en fazla 3 tanesi özet olarak, gerisi "Tüm Parçalar" ekranında
            val takiliParcalar = parcalar.filter { it.takili }
                .sortedWith(compareBy({ PARCA_KATEGORILERI.indexOf(it.kategori) }, { it.ad }))
            view.findViewById<RecyclerView>(R.id.rvAracParcalari).apply {
                adapter = ParcaKartlari(takiliParcalar.take(3), kategoriBasliklari = false) { parca ->
                    (requireActivity() as AnaAktivite).ekranAc(ParcaEkleEkrani.guncelle(parca.id))
                }
                visibility = if (takiliParcalar.isEmpty()) View.GONE else View.VISIBLE
            }
            view.findViewById<TextView>(R.id.tvParcaOzetYok).visibility =
                if (takiliParcalar.isEmpty()) View.VISIBLE else View.GONE
            view.findViewById<MaterialButton>(R.id.btnTumParcalar).text =
                if (takiliParcalar.size > 3) "Tüm Parçalar (${takiliParcalar.size})" else "Tüm Parçalar"

            // 3. Bu araca ait yaklaşan bakımlar
            view.findViewById<RecyclerView>(R.id.rvAracBakimlari).apply {
                adapter = BakimKartlari(bakimlar, mapOf(arac.id to arac)) { bakim ->
                    // Tamamlanınca ekranı yeniden doldur: bakım geçmişe geçer, km değişmiş olabilir
                    BakimTamamlaPenceresi.goster(this@AracDetayEkrani, bakim, arac.modelAdi, arac.km) { doldur() }
                }
                visibility = if (bakimlar.isEmpty()) View.GONE else View.VISIBLE
            }
            view.findViewById<TextView>(R.id.tvAracBakimYok).visibility =
                if (bakimlar.isEmpty()) View.VISIBLE else View.GONE

            // 4. Bakım geçmişi (en yeni en üstte)
            view.findViewById<RecyclerView>(R.id.rvBakimGecmisi).apply {
                adapter = GecmisBakimKartlari(gecmis)
                visibility = if (gecmis.isEmpty()) View.GONE else View.VISIBLE
            }
            view.findViewById<TextView>(R.id.tvGecmisYok).visibility =
                if (gecmis.isEmpty()) View.VISIBLE else View.GONE
        }
    }

    // Motor yağı, sıvılar, lastik.
    //  - Motor biliniyorsa sadece onun değerleri; bilinmiyorsa kasadaki bütün motorların yağ bilgisi
    //  - Paket biliniyorsa sadece onun lastiği; bilinmiyorsa bütün paketlerin lastikleri
    //  - Hiçbir bilgi yoksa "kitapçık bilgisi bulunamadı" yazısı görünür
    private fun teknikBilgileriDoldur(
        view: View, arac: AracBilgisi, kasa: Kasa?, motor: Motor?, kasaMotorlari: List<Motor>, kasaPaketleri: List<Paket>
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
        fun satir(etiket: String, deger: String) { satirEkle(kutu, etiket, deger, kutu.indexOfChild(yokYazisi)); satirSayisi++ }
        fun baslik(metin: String) { altBaslikEkle(kutu, metin, kutu.indexOfChild(yokYazisi)) }

        // ---- Motora bağlı bilgiler ----
        if (motor != null) {
            yagYazisi(motor)?.let { satir("Motor yağı", it) }
            motor.antifrizLt?.let { satir("Antifriz", "${lt(it)} lt") }
            motor.sanzimanYagi?.let { satir("Şanzıman yağı", it) }
            motor.bataryaKwh?.let { satir("Batarya", "${lt(it)} kWh") }
        } else if (kasaMotorlari.isNotEmpty()) {
            baslik("Motorunuzu seçmediniz. Bu kasadaki motorların yağ bilgisi:")
            kasaMotorlari.forEach { m -> satir(m.ad, yagYazisi(m) ?: m.bataryaKwh?.let { "Batarya ${lt(it)} kWh" } ?: "-") }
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

        yokYazisi.visibility = if (satirSayisi == 0) View.VISIBLE else View.GONE
        view.findViewById<TextView>(R.id.tvTeknikUyari).visibility = if (satirSayisi == 0) View.GONE else View.VISIBLE

        // Motor ya da paket bilinmiyorsa güncelleme formuna kısayol
        val eksikVar = (motor == null && kasaMotorlari.isNotEmpty()) || (paket == null && kasaPaketleri.isNotEmpty())
        kisayol.visibility = if (eksikVar) View.VISIBLE else View.GONE
        kisayol.setOnClickListener {
            (requireActivity() as AnaAktivite).ekranAc(AracEkleEkrani.guncelle(aracId))
        }
    }

    // "5,25 lt – 0W-20"
    private fun yagYazisi(motor: Motor): String? =
        listOfNotNull(motor.motorYagiLt?.let { "${lt(it)} lt" }, motor.motorYagiTipi).joinToString(" – ").ifEmpty { null }

    private fun altBaslikEkle(kutu: LinearLayout, metin: String, sira: Int) {
        val yazi = TextView(requireContext()).apply {
            text = metin
            setTextColor(requireContext().getColor(R.color.gn_ipucu))
            textSize = 14f
            setPadding(0, (8 * resources.displayMetrics.density).toInt(), 0, 0)
        }
        kutu.addView(yazi, sira)
    }

    // 7.5 -> "7,5"   6.0 -> "6"
    private fun lt(sayi: Double): String =
        if (sayi % 1.0 == 0.0) sayi.toInt().toString() else String.format(Locale.forLanguageTag("tr"), "%.1f", sayi)

    // sira: satırın kutudaki yeri (-1 = en sona)
    private fun satirEkle(kutu: LinearLayout, etiket: String, deger: String, sira: Int = -1) {
        val satir = LayoutInflater.from(requireContext()).inflate(R.layout.satir_bilgi, kutu, false)
        satir.findViewById<TextView>(R.id.tvEtiket).text = etiket
        satir.findViewById<TextView>(R.id.tvDeger).text = deger
        kutu.addView(satir, sira)
    }
}
