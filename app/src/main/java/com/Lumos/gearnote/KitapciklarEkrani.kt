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
import kotlinx.coroutines.Dispatchers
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

        fun klasor(context: Context) = File(context.filesDir, KLASOR)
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
            val kitapciklar = db.kitapciklar().hepsi()
            val araclar = db.araclar().hepsiBilgileriyle().associateBy { it.id }
            val view = view ?: return@launch

            val liste = view.findViewById<RecyclerView>(R.id.rvKitapciklar)
            liste.adapter = KitapcikKartlari(kitapciklar, araclar, ::ac, ::silPenceresi)
            liste.visibility = if (kitapciklar.isEmpty()) View.GONE else View.VISIBLE
            view.findViewById<TextView>(R.id.tvKitapcikYok).visibility =
                if (kitapciklar.isEmpty()) View.VISIBLE else View.GONE
        }
    }

    // ---------------- Ekle ----------------

    // Dosya seçildikten sonra ad ve (isteğe bağlı) araç sorulur. Dosya "Kaydet"e basılınca kopyalanır.
    private fun eklePenceresi(uri: Uri) {
        val context = requireContext()
        val tur = context.contentResolver.getType(uri) ?: "application/pdf"
        val dosyaAdi = goruneAd(context, uri)

        viewLifecycleOwner.lifecycleScope.launch {
            val araclar = Veritabani.getir(context).araclar().hepsiBilgileriyle()
            val gorunum = LayoutInflater.from(context).inflate(R.layout.pencere_kitapcik_ekle, null)
            val etAd = gorunum.findViewById<TextInputEditText>(R.id.etKitapcikAdi)
            val tilAd = gorunum.findViewById<TextInputLayout>(R.id.tilKitapcikAdi)
            val actArac = gorunum.findViewById<MaterialAutoCompleteTextView>(R.id.actKitapcikArac)

            etAd.setText(dosyaAdi.substringBeforeLast('.'))
            // 0: araç seçilmedi, 1..n: garajdaki araçlar
            val secenekler = listOf(ARAC_YOK) + araclar.map { it.gorunenAd }
            var secilen = 0
            actArac.setAdapter(ArrayAdapter(context, R.layout.satir_acilir_liste, secenekler))
            actArac.setText(ARAC_YOK, false)
            actArac.setOnItemClickListener { _, _, konum, _ -> secilen = konum }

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
                kaydet(context.applicationContext, uri, tur, ad, aracId)
            }
        }
    }

    private fun kaydet(context: Context, uri: Uri, tur: String, ad: String, aracId: Long?) {
        viewLifecycleOwner.lifecycleScope.launch {
            val dosya = withContext(Dispatchers.IO) { kopyala(context, uri, tur) }
            if (dosya == null) {
                Toast.makeText(context, "Dosya okunamadı", Toast.LENGTH_SHORT).show()
                return@launch
            }
            Veritabani.getir(context).kitapciklar()
                .ekle(Kitapcik(0, aracId, ad, dosya, tur, LocalDate.now()))
            Toast.makeText(context, "Kitapçık eklendi", Toast.LENGTH_SHORT).show()
            listeyiYenile()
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
                    Veritabani.getir(uygulama).kitapciklar().sil(kitapcik)
                    withContext(Dispatchers.IO) { File(klasor(uygulama), kitapcik.dosyaAdi).delete() }
                    listeyiYenile()
                }
            }
            .show()
    }
}

// Kitapçık kartları: dokununca açılır, "Sil" ile silinir
class KitapcikKartlari(
    private val kitapciklar: List<Kitapcik>,
    private val araclar: Map<Long, AracBilgisi>,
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
        // "PDF • Volkswagen Golf • 01.12.2026"
        val tur = when {
            k.tur == "application/pdf" -> "PDF"
            k.tur.startsWith("image/") -> "Fotoğraf"
            else -> "Dosya"
        }
        val arac = k.aracId?.let { araclar[it]?.gorunenAd } ?: "Araç seçilmedi"
        holder.tvBilgi.text = "$tur • $arac • ${k.eklenmeTarihi.format(tarihBicimi)}"
        holder.itemView.setOnClickListener { tiklaninca(k) }
        holder.tvSil.setOnClickListener { silinince(k) }
    }

    override fun getItemCount() = kitapciklar.size
}
