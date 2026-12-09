package com.Lumos.gearnote

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.DialogInterface
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.webkit.MimeTypeMap
import android.widget.ArrayAdapter
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.UUID

// Menü > Belgeler (eski adı Kitapçıklar). Servis kitapçıkları telifli olduğu için uygulamada yok; kullanıcı kendi
// kitapçığını (PDF ya da fotoğraf) telefonundan seçer. Dosya uygulamanın klasörüne kopyalanır
// (asıl dosya silinse de kaybolmaz) ve dokununca telefondaki PDF / resim uygulamasında açılır.
// Dosya seçici sistemin kendi ekranıdır; depolama izni ya da internet gerekmez.
class KitapciklarEkrani : Fragment(R.layout.ekran_kitapciklar) {

    companion object {
        private const val KLASOR = "kitapciklar"
        private const val ARAC_YOK = "Araç seçilmedi"
        private const val PARCA_YOK = "Parça seçilmedi"
        private const val BAKIM_YOK = "Bakım kaydı seçilmedi"
        private val tarihBicimi = DateTimeFormatter.ofPattern("dd.MM.yyyy")

        fun klasor(context: Context) = File(context.filesDir, KLASOR)

        // Listede ve kartta parçanın adı: "Turbo (Garrett GT2860)", markası yoksa sadece "Turbo"
        fun parcaAdi(parca: Parca) =
            if (parca.markaModel.isBlank()) parca.ad else "${parca.ad} (${parca.markaModel})"
    }

    // Kamerayla çek / galeriden / dosyadan seç (izin reddedilirse galeri önerilir). Seçilince Ekle penceresi açılır.
    private val belgeEkleyici = BelgeEkleyici(this) { secilen -> eklePenceresi(secilen) }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        view.findViewById<RecyclerView>(R.id.rvKitapciklar).layoutManager = LinearLayoutManager(requireContext())
        view.findViewById<MaterialButton>(R.id.btnKitapcikEkle).setOnClickListener { belgeEkleyici.sor() }
    }

    override fun onResume() {
        super.onResume()
        listeyiYenile()
    }

    private fun listeyiYenile() {
        viewLifecycleOwner.lifecycleScope.launch {
            val db = Veritabani.getir(requireContext())
            val (kitapciklar, araclar, parcalar) = guvenliOku("Belgeler yüklenemedi") {
                Triple(
                    db.kitapciklar().hepsi(),
                    db.araclar().hepsiBilgileriyle().associateBy { it.id },
                    db.parcalar().hepsi().associateBy { it.id }
                )
            } ?: return@launch
            val view = view ?: return@launch

            val liste = view.findViewById<RecyclerView>(R.id.rvKitapciklar)
            liste.adapter = KitapcikKartlari(kitapciklar, araclar, parcalar,
                { BelgeEkleyici.ac(requireContext(), it.dosyaAdi, it.tur) }, ::silPenceresi)
            liste.visibility = if (kitapciklar.isEmpty()) View.GONE else View.VISIBLE
            view.findViewById<TextView>(R.id.tvKitapcikYok).visibility =
                if (kitapciklar.isEmpty()) View.VISIBLE else View.GONE
        }
    }

    // ---------------- Ekle ----------------

    // Dosya seçildikten / fotoğraf çekildikten sonra ad, tür, (isteğe bağlı) araç sorulur. Araç seçilince türüne göre:
    //  - Bakım fişi: o aracın bakım geçmişinden bir kayıt seçilebilir (fiş o kaydın kartında 📎 olarak görünür)
    //  - Diğerleri: o aracın takılı parçalarından biri seçilebilir (parça kartında 📎)
    // Telefondan seçilen dosya "Kaydet"e basılınca kopyalanır; vazgeçilirse çekilen fotoğraf silinir.
    private fun eklePenceresi(secilen: BelgeEkleyici.Secilen) {
        val context = requireContext()

        viewLifecycleOwner.lifecycleScope.launch {
            val db = Veritabani.getir(context)
            val bilgiler = guvenliOku("Araçlar yüklenemedi") {
                val araclar = db.araclar().hepsiBilgileriyle()
                Triple(
                    araclar,
                    // Parça listesinde sadece takılı parçalar çıkar (sökülen parçaya belge bağlanmaz)
                    db.parcalar().hepsi().filter { it.takili }.groupBy { it.aracId },
                    araclar.associate { it.id to db.bakimlar().aracinGecmisi(it.id) }
                )
            } ?: run { BelgeEkleyici.vazgec(context, secilen); return@launch }
            val (araclar, aracParcalari, aracGecmisleri) = bilgiler
            val gorunum = LayoutInflater.from(context).inflate(R.layout.pencere_kitapcik_ekle, null)
            val etAd = gorunum.findViewById<TextInputEditText>(R.id.etKitapcikAdi)
            val tilAd = gorunum.findViewById<TextInputLayout>(R.id.tilKitapcikAdi)
            val actTur = gorunum.findViewById<MaterialAutoCompleteTextView>(R.id.actBelgeTuru)
            val actArac = gorunum.findViewById<MaterialAutoCompleteTextView>(R.id.actKitapcikArac)
            val tilParca = gorunum.findViewById<TextInputLayout>(R.id.tilKitapcikParca)
            val actParca = gorunum.findViewById<MaterialAutoCompleteTextView>(R.id.actKitapcikParca)
            val tilBakim = gorunum.findViewById<TextInputLayout>(R.id.tilKitapcikBakim)
            val actBakim = gorunum.findViewById<MaterialAutoCompleteTextView>(R.id.actKitapcikBakim)

            etAd.setText(secilen.ad)
            var belgeTuru = BelgeTuru.KITAPCIK  // Varsayılan "Servis kitapçığı"
            var secilenArac = 0                  // 0: araç seçilmedi, 1..n: garajdaki araçlar
            var parcalar = emptyList<Parca>()    // Seçilen aracın takılı parçaları; 0: seçilmedi, 1..n: parçalar
            var secilenParca = 0
            var kayitlar = emptyList<GecmisBakim>() // Seçilen aracın bakım geçmişi; 0: seçilmedi, 1..n: kayıtlar
            var secilenKayit = 0

            // Araç ya da tür değişince parça / bakım kutuları baştan kurulur (seçimleri sıfırlanır).
            // Kutu, seçilecek bir şey yoksa gizlenir.
            fun baglantiKutulariniKur() {
                val aracId = if (secilenArac > 0) araclar[secilenArac - 1].id else null
                val fis = belgeTuru == BelgeTuru.BAKIM_FISI
                parcalar = if (aracId != null && !fis) aracParcalari[aracId].orEmpty() else emptyList()
                kayitlar = if (aracId != null && fis) aracGecmisleri[aracId].orEmpty() else emptyList()
                secilenParca = 0
                secilenKayit = 0
                tilParca.visibility = if (parcalar.isEmpty()) View.GONE else View.VISIBLE
                actParca.setAdapter(ArrayAdapter(context, R.layout.satir_acilir_liste,
                    listOf(PARCA_YOK) + parcalar.map { parcaAdi(it) }))
                actParca.setText(PARCA_YOK, false)
                tilBakim.visibility = if (kayitlar.isEmpty()) View.GONE else View.VISIBLE
                actBakim.setAdapter(ArrayAdapter(context, R.layout.satir_acilir_liste,
                    listOf(BAKIM_YOK) + kayitlar.map { "${islemiAyir(it.islem).first} – ${it.tarih.format(tarihBicimi)}" }))
                actBakim.setText(BAKIM_YOK, false)
            }

            actTur.setAdapter(ArrayAdapter(context, R.layout.satir_acilir_liste, BelgeTuru.entries.map { it.etiket }))
            actTur.setText(belgeTuru.etiket, false)
            actTur.setOnItemClickListener { _, _, konum, _ ->
                belgeTuru = BelgeTuru.entries[konum]
                baglantiKutulariniKur()
            }
            actArac.setAdapter(ArrayAdapter(context, R.layout.satir_acilir_liste, listOf(ARAC_YOK) + araclar.map { it.gorunenAd }))
            actArac.setText(ARAC_YOK, false)
            actArac.setOnItemClickListener { _, _, konum, _ ->
                secilenArac = konum
                baglantiKutulariniKur()
            }
            actParca.setOnItemClickListener { _, _, konum, _ -> secilenParca = konum }
            actBakim.setOnItemClickListener { _, _, konum, _ -> secilenKayit = konum }

            val pencere = MaterialAlertDialogBuilder(context, R.style.GearNote_Pencere)
                .setBackground(ContextCompat.getDrawable(context, R.drawable.pencere))
                .setTitle("Belge Ekle")
                .setView(gorunum)
                .setNegativeButton("Vazgeç", null)
                .setPositiveButton("Kaydet", null) // Ad boşsa pencere kapanmasın
                .show()
            // Vazgeç, geri tuşu ya da pencerenin dışına dokunma: çekilen fotoğraf silinir
            var kaydediliyor = false
            pencere.setOnDismissListener { if (!kaydediliyor) BelgeEkleyici.vazgec(context.applicationContext, secilen) }

            pencere.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
                val ad = etAd.text.toString().trim()
                tilAd.error = if (ad.isEmpty()) "Bir ad yazın" else null
                if (ad.isEmpty()) return@setOnClickListener
                kaydediliyor = true
                pencere.dismiss()
                val aracId = if (secilenArac > 0) araclar[secilenArac - 1].id else null
                val parcaId = if (secilenParca > 0) parcalar[secilenParca - 1].id else null
                val gecmisId = if (secilenKayit > 0) kayitlar[secilenKayit - 1].id else null
                kaydet(context.applicationContext, secilen) { dosyaAdi, tur ->
                    Kitapcik(id = 0, aracId = aracId, parcaId = parcaId, gecmisId = gecmisId, belgeTuru = belgeTuru,
                        ad = ad, dosyaAdi = dosyaAdi, tur = tur, eklenmeTarihi = LocalDate.now())
                }
            }
        }
    }

    private fun kaydet(context: Context, secilen: BelgeEkleyici.Secilen, belge: (String, String) -> Kitapcik) {
        viewLifecycleOwner.lifecycleScope.launch {
            val sonuc = BelgeEkleyici.kaydet(context, secilen, belge)
            Toast.makeText(context, sonuc ?: "Belge eklendi", Toast.LENGTH_SHORT).show()
            if (sonuc == null && view != null) listeyiYenile()
        }
    }

    // ---------------- Aç / Sil ----------------

    private fun silPenceresi(kitapcik: Kitapcik) {
        val context = requireContext()
        MaterialAlertDialogBuilder(context, R.style.GearNote_Pencere)
            .setBackground(ContextCompat.getDrawable(context, R.drawable.pencere))
            .setTitle("Belge silinsin mi?")
            .setMessage("\"${kitapcik.ad}\" uygulamadan silinecek. Bu işlem geri alınamaz.")
            .setNegativeButton("Vazgeç", null)
            .setPositiveButton("Sil") { _, _ ->
                val uygulama = context.applicationContext
                viewLifecycleOwner.lifecycleScope.launch {
                    try {
                        Veritabani.getir(uygulama).kitapciklar().sil(kitapcik)
                        withContext(Dispatchers.IO) { File(klasor(uygulama), kitapcik.dosyaAdi).delete() }
                        Toast.makeText(uygulama, "Belge silindi", Toast.LENGTH_SHORT).show()
                        listeyiYenile()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.e("GearNote", "Belge silinemedi", e)
                        Toast.makeText(uygulama, "Belge silinemedi, tekrar deneyin", Toast.LENGTH_LONG).show()
                    }
                }
            }
            .show()
    }
}

// Belge kartları, türe göre başlıklarla gruplu (Servis Kitapçıkları, Bakım Fişleri, ...; boş grup gösterilmez).
// Karta dokununca belge açılır, "Sil" ile silinir. ParcaKartlari'ndaki başlık + kart düzeninin aynısı.
class KitapcikKartlari(
    kitapciklar: List<Kitapcik>,
    private val araclar: Map<Long, AracBilgisi>,
    private val parcalar: Map<Long, Parca>,
    private val tiklaninca: (Kitapcik) -> Unit,
    private val silinince: (Kitapcik) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private val tarihBicimi = DateTimeFormatter.ofPattern("dd.MM.yyyy")

    private sealed class Satir {
        data class Baslik(val metin: String) : Satir()
        data class BelgeSatiri(val belge: Kitapcik) : Satir()
    }

    // groupBy listedeki sırayı (en yeni üstte) korur; gruplar BelgeTuru sırasıyla dizilir
    private val satirlar: List<Satir> = buildList {
        val gruplar = kitapciklar.groupBy { it.belgeTuru }
        for (tur in BelgeTuru.entries) {
            val grup = gruplar[tur] ?: continue
            add(Satir.Baslik("${tur.baslik} (${grup.size})"))
            grup.forEach { add(Satir.BelgeSatiri(it)) }
        }
    }

    private class BaslikSatiri(view: View) : RecyclerView.ViewHolder(view) {
        val tvBaslik: TextView = view.findViewById(R.id.tvKategoriBaslik)
    }

    private class KitapcikKarti(view: View) : RecyclerView.ViewHolder(view) {
        val tvAd: TextView = view.findViewById(R.id.tvKitapcikAdi)
        val tvBilgi: TextView = view.findViewById(R.id.tvKitapcikBilgi)
        val tvSil: TextView = view.findViewById(R.id.tvKitapcikSil)
    }

    override fun getItemViewType(position: Int) = if (satirlar[position] is Satir.Baslik) 0 else 1

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == 0) BaslikSatiri(inflater.inflate(R.layout.satir_parca_baslik, parent, false))
        else KitapcikKarti(inflater.inflate(R.layout.kart_kitapcik, parent, false))
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val satir = satirlar[position]) {
            is Satir.Baslik -> (holder as BaslikSatiri).tvBaslik.text = satir.metin
            is Satir.BelgeSatiri -> {
                val h = holder as KitapcikKarti
                val k = satir.belge
                h.tvAd.text = k.ad
                // Tür başlıkta yazdığı için kartta yok: "Volkswagen Golf • 01.12.2026", parçaya bağlıysa
                // "Volkswagen Golf • Turbo • 01.12.2026"
                val arac = k.aracId?.let { araclar[it]?.gorunenAd } ?: "Araç seçilmedi"
                val parca = k.parcaId?.let { parcalar[it] }?.let { KitapciklarEkrani.parcaAdi(it) }
                h.tvBilgi.text = listOfNotNull(arac, parca, k.eklenmeTarihi.format(tarihBicimi)).joinToString(" • ")
                h.itemView.setOnClickListener { tiklaninca(k) }
                h.tvSil.setOnClickListener { silinince(k) }
            }
        }
    }

    override fun getItemCount() = satirlar.size
}
