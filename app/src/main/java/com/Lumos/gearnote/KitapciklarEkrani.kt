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

// Menü > Kitapçıklar. Servis kitapçıkları telifli olduğu için uygulamada yok; kullanıcı kendi
// kitapçığını (PDF ya da fotoğraf) telefonundan seçer. Dosya uygulamanın klasörüne kopyalanır
// (asıl dosya silinse de kaybolmaz) ve dokununca telefondaki PDF / resim uygulamasında açılır.
// Dosya seçici sistemin kendi ekranıdır; depolama izni ya da internet gerekmez.
class KitapciklarEkrani : Fragment(R.layout.ekran_kitapciklar) {

    companion object {
        private const val KLASOR = "kitapciklar"
        private const val ARAC_YOK = "Araç seçilmedi"
        private const val PARCA_YOK = "Parça seçilmedi"

        fun klasor(context: Context) = File(context.filesDir, KLASOR)

        // Listede ve kartta parçanın adı: "Turbo (Garrett GT2860)", markası yoksa sadece "Turbo"
        fun parcaAdi(parca: Parca) =
            if (parca.markaModel.isBlank()) parca.ad else "${parca.ad} (${parca.markaModel})"
    }

    // Telefonun dosya seçicisi: sadece PDF ve resimler
    private val dosyaSec = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { eklePenceresi(it) }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        view.findViewById<RecyclerView>(R.id.rvKitapciklar).layoutManager = LinearLayoutManager(requireContext())
        view.findViewById<MaterialButton>(R.id.btnKitapcikEkle).setOnClickListener {
            try {
                dosyaSec.launch(arrayOf("application/pdf", "image/*"))
            } catch (e: ActivityNotFoundException) {
                Toast.makeText(requireContext(), "Dosya seçici açılamadı", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        listeyiYenile()
    }

    private fun listeyiYenile() {
        viewLifecycleOwner.lifecycleScope.launch {
            val db = Veritabani.getir(requireContext())
            val (kitapciklar, araclar, parcalar) = guvenliOku("Kitapçıklar yüklenemedi") {
                Triple(
                    db.kitapciklar().hepsi(),
                    db.araclar().hepsiBilgileriyle().associateBy { it.id },
                    db.parcalar().hepsi().associateBy { it.id }
                )
            } ?: return@launch
            val view = view ?: return@launch

            val liste = view.findViewById<RecyclerView>(R.id.rvKitapciklar)
            liste.adapter = KitapcikKartlari(kitapciklar, araclar, parcalar, ::ac, ::silPenceresi)
            liste.visibility = if (kitapciklar.isEmpty()) View.GONE else View.VISIBLE
            view.findViewById<TextView>(R.id.tvKitapcikYok).visibility =
                if (kitapciklar.isEmpty()) View.VISIBLE else View.GONE
        }
    }

    // ---------------- Ekle ----------------

    // Dosya seçildikten sonra ad, (isteğe bağlı) araç ve o aracın (isteğe bağlı) parçası sorulur.
    // Dosya "Kaydet"e basılınca kopyalanır.
    private fun eklePenceresi(uri: Uri) {
        val context = requireContext()
        val tur = context.contentResolver.getType(uri) ?: "application/pdf"
        val dosyaAdi = goruneAd(context, uri)

        viewLifecycleOwner.lifecycleScope.launch {
            val db = Veritabani.getir(context)
            val (araclar, aracParcalari) = guvenliOku("Araçlar yüklenemedi") {
                // Parça listesinde sadece takılı parçalar çıkar (sökülen parçaya belge bağlanmaz)
                db.araclar().hepsiBilgileriyle() to db.parcalar().hepsi().filter { it.takili }.groupBy { it.aracId }
            } ?: return@launch
            val gorunum = LayoutInflater.from(context).inflate(R.layout.pencere_kitapcik_ekle, null)
            val etAd = gorunum.findViewById<TextInputEditText>(R.id.etKitapcikAdi)
            val tilAd = gorunum.findViewById<TextInputLayout>(R.id.tilKitapcikAdi)
            val actArac = gorunum.findViewById<MaterialAutoCompleteTextView>(R.id.actKitapcikArac)
            val tilParca = gorunum.findViewById<TextInputLayout>(R.id.tilKitapcikParca)
            val actParca = gorunum.findViewById<MaterialAutoCompleteTextView>(R.id.actKitapcikParca)

            etAd.setText(dosyaAdi.substringBeforeLast('.'))
            // 0: araç seçilmedi, 1..n: garajdaki araçlar
            val secenekler = listOf(ARAC_YOK) + araclar.map { it.gorunenAd }
            var secilen = 0
            // Seçilen aracın takılı parçaları; 0: parça seçilmedi, 1..n: parçalar
            var parcalar = emptyList<Parca>()
            var secilenParca = 0
            actArac.setAdapter(ArrayAdapter(context, R.layout.satir_acilir_liste, secenekler))
            actArac.setText(ARAC_YOK, false)
            actArac.setOnItemClickListener { _, _, konum, _ ->
                secilen = konum
                // Araç değişince parça seçimi sıfırlanır; aracın takılı parçası yoksa parça kutusu gizlenir
                parcalar = if (konum > 0) aracParcalari[araclar[konum - 1].id].orEmpty() else emptyList()
                secilenParca = 0
                tilParca.visibility = if (parcalar.isEmpty()) View.GONE else View.VISIBLE
                actParca.setAdapter(ArrayAdapter(context, R.layout.satir_acilir_liste,
                    listOf(PARCA_YOK) + parcalar.map { parcaAdi(it) }))
                actParca.setText(PARCA_YOK, false)
            }
            actParca.setOnItemClickListener { _, _, konum, _ -> secilenParca = konum }

            val pencere = MaterialAlertDialogBuilder(context, R.style.GearNote_Pencere)
                .setBackground(ContextCompat.getDrawable(context, R.drawable.pencere))
                .setTitle("Kitapçık Ekle")
                .setView(gorunum)
                .setNegativeButton("Vazgeç", null)
                .setPositiveButton("Kaydet", null) // Ad boşsa pencere kapanmasın
                .show()

            pencere.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
                val ad = etAd.text.toString().trim()
                tilAd.error = if (ad.isEmpty()) "Bir ad yazın" else null
                if (ad.isEmpty()) return@setOnClickListener
                pencere.dismiss()
                val aracId = if (secilen > 0) araclar[secilen - 1].id else null
                val parcaId = if (secilenParca > 0) parcalar[secilenParca - 1].id else null
                kaydet(context.applicationContext, uri, tur, ad, aracId, parcaId)
            }
        }
    }

    private fun kaydet(context: Context, uri: Uri, tur: String, ad: String, aracId: Long?, parcaId: Long?) {
        viewLifecycleOwner.lifecycleScope.launch {
            // Kopyalama + veritabanı kaydı yarıda kesilmesin (NonCancellable): kullanıcı ekrandan çıksa bile
            // ya ikisi de tamamlanır ya da kopyalanan dosya silinir; telefonda sahipsiz dosya kalmaz.
            val sonuc = withContext(NonCancellable + Dispatchers.IO) {
                val dosya = kopyala(context, uri, tur) ?: return@withContext "Dosya okunamadı"
                try {
                    Veritabani.getir(context).kitapciklar()
                        .ekle(Kitapcik(id = 0, aracId = aracId, parcaId = parcaId, ad = ad, dosyaAdi = dosya,
                            tur = tur, eklenmeTarihi = LocalDate.now()))
                    null
                } catch (e: Exception) {
                    Log.e("GearNote", "Kitapçık kaydedilemedi", e)
                    File(klasor(context), dosya).delete()
                    "Kitapçık eklenemedi, tekrar deneyin"
                }
            }
            Toast.makeText(context, sonuc ?: "Kitapçık eklendi", Toast.LENGTH_SHORT).show()
            if (sonuc == null && view != null) listeyiYenile()
        }
    }

    // Seçilen dosyayı files/kitapciklar/ içine benzersiz bir adla kopyalar; kopyalanan dosyanın adını döner.
    private fun kopyala(context: Context, uri: Uri, tur: String): String? {
        val uzanti = MimeTypeMap.getSingleton().getExtensionFromMimeType(tur) ?: "pdf"
        val hedef = File(klasor(context).apply { mkdirs() }, "${UUID.randomUUID()}.$uzanti")
        return try {
            val giris = context.contentResolver.openInputStream(uri) ?: return null
            giris.use { g -> hedef.outputStream().use { g.copyTo(it) } }
            hedef.name
        } catch (e: Exception) {
            hedef.delete()
            null
        }
    }

    // Dosya seçicide görünen ad: "Golf7_Kitapcik.pdf"
    private fun goruneAd(context: Context, uri: Uri): String =
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        } ?: "Kitapçık"

    // ---------------- Aç / Sil ----------------

    private fun ac(kitapcik: Kitapcik) {
        val context = requireContext()
        val dosya = File(klasor(context), kitapcik.dosyaAdi)
        if (!dosya.exists()) {
            Toast.makeText(context, "Dosya bulunamadı", Toast.LENGTH_SHORT).show()
            return
        }
        val adres = FileProvider.getUriForFile(context, "${context.packageName}.dosyalar", dosya)
        val niyet = Intent(Intent.ACTION_VIEW)
            .setDataAndType(adres, kitapcik.tur)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try {
            startActivity(niyet)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, "Bu dosyayı açacak bir uygulama bulunamadı", Toast.LENGTH_LONG).show()
        }
    }

    private fun silPenceresi(kitapcik: Kitapcik) {
        val context = requireContext()
        MaterialAlertDialogBuilder(context, R.style.GearNote_Pencere)
            .setBackground(ContextCompat.getDrawable(context, R.drawable.pencere))
            .setTitle("Kitapçık silinsin mi?")
            .setMessage("\"${kitapcik.ad}\" uygulamadan silinecek. Bu işlem geri alınamaz.")
            .setNegativeButton("Vazgeç", null)
            .setPositiveButton("Sil") { _, _ ->
                val uygulama = context.applicationContext
                viewLifecycleOwner.lifecycleScope.launch {
                    try {
                        Veritabani.getir(uygulama).kitapciklar().sil(kitapcik)
                        withContext(Dispatchers.IO) { File(klasor(uygulama), kitapcik.dosyaAdi).delete() }
                        Toast.makeText(uygulama, "Kitapçık silindi", Toast.LENGTH_SHORT).show()
                        listeyiYenile()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.e("GearNote", "Kitapçık silinemedi", e)
                        Toast.makeText(uygulama, "Kitapçık silinemedi, tekrar deneyin", Toast.LENGTH_LONG).show()
                    }
                }
            }
            .show()
    }
}

// Kitapçık kartları: dokununca açılır, "Sil" ile silinir
class KitapcikKartlari(
    private val kitapciklar: List<Kitapcik>,
    private val araclar: Map<Long, AracBilgisi>,
    private val parcalar: Map<Long, Parca>,
    private val tiklaninca: (Kitapcik) -> Unit,
    private val silinince: (Kitapcik) -> Unit
) : RecyclerView.Adapter<KitapcikKartlari.KitapcikKarti>() {

    private val tarihBicimi = DateTimeFormatter.ofPattern("dd.MM.yyyy")

    class KitapcikKarti(view: View) : RecyclerView.ViewHolder(view) {
        val tvAd: TextView = view.findViewById(R.id.tvKitapcikAdi)
        val tvBilgi: TextView = view.findViewById(R.id.tvKitapcikBilgi)
        val tvSil: TextView = view.findViewById(R.id.tvKitapcikSil)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): KitapcikKarti =
        KitapcikKarti(LayoutInflater.from(parent.context).inflate(R.layout.kart_kitapcik, parent, false))

    override fun onBindViewHolder(holder: KitapcikKarti, position: Int) {
        val k = kitapciklar[position]
        holder.tvAd.text = k.ad
        // "PDF • Volkswagen Golf • 01.12.2026", parçaya bağlıysa "PDF • Volkswagen Golf • Turbo • 01.12.2026"
        val tur = when {
            k.tur == "application/pdf" -> "PDF"
            k.tur.startsWith("image/") -> "Fotoğraf"
            else -> "Dosya"
        }
        val arac = k.aracId?.let { araclar[it]?.gorunenAd } ?: "Araç seçilmedi"
        val parca = k.parcaId?.let { parcalar[it] }?.let { KitapciklarEkrani.parcaAdi(it) }
        holder.tvBilgi.text = listOfNotNull(tur, arac, parca, k.eklenmeTarihi.format(tarihBicimi)).joinToString(" • ")
        holder.itemView.setOnClickListener { tiklaninca(k) }
        holder.tvSil.setOnClickListener { silinince(k) }
    }

    override fun getItemCount() = kitapciklar.size
}
