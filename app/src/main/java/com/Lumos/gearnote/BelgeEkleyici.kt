package com.Lumos.gearnote

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.OpenableColumns
import android.provider.Settings
import android.util.Log
import android.view.View
import android.webkit.MimeTypeMap
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.UUID

// Belge (kitapçık, fiş, fatura, parça fotoğrafı) eklemenin ortak kısmı: kamerayla çekme, galeriden ya da
// dosyadan seçme. Belgeler, Parça ve Bakım ekranları aynı kodu kullanır.
//
// Kamera izni:
//  - İzin verilmişse kamera doğrudan açılır, yoksa Android'in izin penceresi çıkar.
//  - Reddedilirse uygulama çökmez: "Galeriden seçebilirsiniz" penceresi çıkar. Kullanıcı "Bir daha sorma"
//    dediyse Android izin penceresini artık göstermez; o zaman pencerede "Ayarları Aç" da olur.
//  - Galeri (Android'in fotoğraf seçicisi) ve dosya seçici izin istemez, her zaman çalışır.
//
// Fragment'ın alanı olarak oluşturulmalı (registerForActivityResult ekran oluşurken bir kez çağrılmalı):
//   private val belgeEkleyici = BelgeEkleyici(this) { secilen -> ... }
// Seçilen dosya varsayilan'a gider; sor(..., hedef) ile o seferlik başka bir yere (örn. açık bir pencereye)
// yönlendirilebilir. Kimse beklemiyorsa çekilen fotoğraf silinir.
class BelgeEkleyici(
    private val fragment: Fragment,
    private val varsayilan: ((Secilen) -> Unit)? = null
) {
    private var hedef: ((Secilen) -> Unit)? = null

    private fun teslimEt(secilen: Secilen) {
        val alici = hedef ?: varsayilan
        if (alici != null) alici(secilen) else vazgec(fragment.requireContext(), secilen)
    }

    // Seçilen ya da çekilen dosya
    sealed interface Secilen {
        val tur: String   // image/jpeg, application/pdf ...
        val ad: String    // Ad kutusuna önerilecek ad

        // Kameradan: fotoğraf doğrudan files/kitapciklar/ içine yazıldı, kopyalamaya gerek yok
        data class KameraFotografi(val dosyaAdi: String) : Secilen {
            override val tur = "image/jpeg"
            override val ad = "Fotoğraf ${LocalDate.now().format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))}"
        }

        // Galeriden ya da dosyadan: kaydedilirken uygulamanın klasörüne kopyalanır
        data class TelefondanDosya(val uri: Uri, override val tur: String, override val ad: String) : Secilen
    }

    // Kamera açılmadan önce oluşturulan boş dosyanın adı. Kameradan dönünce kullanılır; Android uygulamayı
    // arka planda kapatıp yeniden açsa da kaybolmasın diye ekranın kayıtlı durumunda saklanır.
    private var bekleyenFotograf: String? = null

    private val izinIste = fragment.registerForActivityResult(ActivityResultContracts.RequestPermission()) { verildi ->
        if (verildi) kamerayiAc() else izinReddedildi()
    }

    private val fotografCek = fragment.registerForActivityResult(ActivityResultContracts.TakePicture()) { cekildi ->
        val ad = bekleyenFotograf ?: return@registerForActivityResult
        bekleyenFotograf = null
        val dosya = File(KitapciklarEkrani.klasor(fragment.requireContext()), ad)
        // Kameradan geri tuşuyla çıkıldıysa boş dosya silinir
        if (cekildi && dosya.length() > 0) teslimEt(Secilen.KameraFotografi(ad)) else dosya.delete()
    }

    private val galeridenSec = fragment.registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { teslimEt(telefondan(it)) }
    }

    private val dosyadanSec = fragment.registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { teslimEt(telefondan(it)) }
    }

    init {
        // bekleyenFotograf'ı ekran yeniden oluşturulurken geri al, kapanırken sakla
        fragment.lifecycle.addObserver(LifecycleEventObserver { _, olay ->
            if (olay == Lifecycle.Event.ON_CREATE) {
                bekleyenFotograf = fragment.savedStateRegistry.consumeRestoredStateForKey(KAYIT_ANAHTARI)
                    ?.getString("bekleyen")
            }
        })
        fragment.savedStateRegistry.registerSavedStateProvider(KAYIT_ANAHTARI) { bundleOf("bekleyen" to bekleyenFotograf) }
    }

    // "Kamerayla Çek / Galeriden Seç / Dosyadan Seç (PDF)" penceresi.
    // hedef verilirse seçilen dosya bu sefer ona gider (örn. Bakım penceresindeki fiş listesi).
    // sadeceResim: PDF seçeneği gösterilmez (örn. parça numarasını fotoğraftan okurken)
    fun sor(baslik: String = "Belge Ekle", sadeceResim: Boolean = false, hedef: ((Secilen) -> Unit)? = null) {
        this.hedef = hedef
        val context = fragment.requireContext()
        val secenekler = if (sadeceResim) arrayOf("Kamerayla Çek", "Galeriden Seç")
            else arrayOf("Kamerayla Çek", "Galeriden Seç", "Dosyadan Seç (PDF ya da resim)")
        MaterialAlertDialogBuilder(context, R.style.GearNote_Pencere)
            .setBackground(ContextCompat.getDrawable(context, R.drawable.pencere))
            .setTitle(baslik)
            .setItems(secenekler) { _, secim ->
                when (secim) {
                    0 -> kamerayla()
                    1 -> galeriden()
                    else -> dosyadan()
                }
            }
            .setNegativeButton("Vazgeç", null)
            .show()
    }

    fun kamerayla() {
        val izinVar = ContextCompat.checkSelfPermission(fragment.requireContext(), Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        if (izinVar) kamerayiAc() else izinIste.launch(Manifest.permission.CAMERA)
    }

    fun galeriden() = baslat("Galeri açılamadı") {
        galeridenSec.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    fun dosyadan() = baslat("Dosya seçici açılamadı") {
        dosyadanSec.launch(arrayOf("application/pdf", "image/*"))
    }

    // Kameranın yazacağı boş dosya oluşturulur ve FileProvider adresiyle kameraya verilir
    private fun kamerayiAc() {
        val context = fragment.requireContext()
        val dosya = File(KitapciklarEkrani.klasor(context).apply { mkdirs() }, "${UUID.randomUUID()}.jpg")
        val adres = FileProvider.getUriForFile(context, "${context.packageName}.dosyalar", dosya)
        bekleyenFotograf = dosya.name
        try {
            fotografCek.launch(adres)
        } catch (e: ActivityNotFoundException) {
            // Telefonda kamera uygulaması yok (ya da kapatılmış): galeri önerilir
            bekleyenFotograf = null
            dosya.delete()
            galeriOner("Kamera açılamadı.", ayarlar = false)
        }
    }

    // İzin reddedildi. Android artık izin penceresini göstermeyecekse ("Bir daha sorma") Ayarlar da önerilir.
    private fun izinReddedildi() {
        val kaliciRed = !fragment.shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)
        galeriOner("Kamera izni verilmedi.", ayarlar = kaliciRed)
    }

    private fun galeriOner(neden: String, ayarlar: Boolean) {
        val context = fragment.context ?: return
        val pencere = MaterialAlertDialogBuilder(context, R.style.GearNote_Pencere)
            .setBackground(ContextCompat.getDrawable(context, R.drawable.pencere))
            .setTitle("Kamera kullanılamıyor")
            .setMessage(
                if (ayarlar) "$neden Belgeyi galeriden seçebilir ya da kamera iznini Ayarlar'dan açabilirsiniz."
                else "$neden Belgeyi galeriden seçebilirsiniz."
            )
            .setPositiveButton("Galeriden Seç") { _, _ -> galeriden() }
            .setNegativeButton("Vazgeç", null)
        if (ayarlar) pencere.setNeutralButton("Ayarları Aç") { _, _ -> ayarlariAc(context) }
        pencere.show()
    }

    private fun ayarlariAc(context: Context) {
        val niyet = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
        try {
            fragment.startActivity(niyet)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, "Ayarlar açılamadı", Toast.LENGTH_SHORT).show()
        }
    }

    private inline fun baslat(hata: String, islem: () -> Unit) {
        try {
            islem()
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(fragment.requireContext(), hata, Toast.LENGTH_SHORT).show()
        }
    }

    private fun telefondan(uri: Uri): Secilen.TelefondanDosya {
        val context = fragment.requireContext()
        val tur = context.contentResolver.getType(uri) ?: "application/pdf"
        val ad = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        } ?: "Belge"
        return Secilen.TelefondanDosya(uri, tur, ad.substringBeforeLast('.'))
    }

    companion object {
        private const val KAYIT_ANAHTARI = "belgeEkleyici"

        // Belgeyi kaydeder: telefondan seçildiyse önce uygulamanın klasörüne kopyalar, sonra veritabanına yazar.
        // Kopyalama + kayıt yarıda kesilmez (NonCancellable): kullanıcı ekrandan çıksa bile ya ikisi de tamamlanır
        // ya da dosya silinir; telefonda sahipsiz dosya kalmaz. Başarılıysa null, değilse hata mesajı döner.
        // belge: kaydedilecek satırı dosya adı ve türüyle oluşturur.
        suspend fun kaydet(context: Context, secilen: Secilen, belge: (dosyaAdi: String, tur: String) -> Kitapcik): String? =
            withContext(NonCancellable + Dispatchers.IO) {
                val dosya = dosyayaAl(context, secilen) ?: return@withContext "Dosya okunamadı"
                try {
                    Veritabani.getir(context).kitapciklar().ekle(belge(dosya, secilen.tur))
                    null
                } catch (e: Exception) {
                    Log.e("GearNote", "Belge kaydedilemedi", e)
                    File(KitapciklarEkrani.klasor(context), dosya).delete()
                    "Belge eklenemedi, tekrar deneyin"
                }
            }

        // Dosyayı okumak için adresi: kameradan geldiyse uygulamanın klasöründeki dosya, değilse telefondaki adres
        fun adres(context: Context, secilen: Secilen): Uri = when (secilen) {
            is Secilen.KameraFotografi -> Uri.fromFile(File(KitapciklarEkrani.klasor(context), secilen.dosyaAdi))
            is Secilen.TelefondanDosya -> secilen.uri
        }

        // Kullanıcı Ekle penceresinde vazgeçti: kameranın çektiği fotoğraf silinir (telefondan seçilen dosyaya dokunulmaz)
        fun vazgec(context: Context, secilen: Secilen) {
            if (secilen is Secilen.KameraFotografi) File(KitapciklarEkrani.klasor(context), secilen.dosyaAdi).delete()
        }

        // Seçilen dosyanın uygulama klasöründeki adı: kameradan geldiyse zaten orada, telefondan seçildiyse kopyalanır.
        // Okunamazsa null.
        suspend fun dosyayaAl(context: Context, secilen: Secilen): String? = withContext(Dispatchers.IO) {
            when (secilen) {
                is Secilen.KameraFotografi -> secilen.dosyaAdi
                is Secilen.TelefondanDosya -> kopyala(context, secilen.uri, secilen.tur)
            }
        }

        // Belgeyi telefondaki PDF / resim uygulamasında açar
        fun ac(context: Context, dosyaAdi: String, tur: String) {
            val dosya = File(KitapciklarEkrani.klasor(context), dosyaAdi)
            if (!dosya.exists()) {
                Toast.makeText(context, "Dosya bulunamadı", Toast.LENGTH_SHORT).show()
                return
            }
            val adres = FileProvider.getUriForFile(context, "${context.packageName}.dosyalar", dosya)
            val niyet = Intent(Intent.ACTION_VIEW)
                .setDataAndType(adres, tur)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            try {
                context.startActivity(niyet)
            } catch (e: ActivityNotFoundException) {
                Toast.makeText(context, "Bu dosyayı açacak bir uygulama bulunamadı", Toast.LENGTH_LONG).show()
            }
        }

        // Kartlardaki 📎'ye dokununca: tek belge doğrudan açılır, birden fazlaysa önce hangisi sorulur
        fun belgeleriAc(context: Context, belgeler: List<Kitapcik>) {
            when (belgeler.size) {
                0 -> return
                1 -> belgeler[0].let { ac(context, it.dosyaAdi, it.tur) }
                else -> MaterialAlertDialogBuilder(context, R.style.GearNote_Pencere)
                    .setBackground(ContextCompat.getDrawable(context, R.drawable.pencere))
                    .setTitle("Belgeler")
                    .setItems(belgeler.map { "${it.belgeTuru.etiket} – ${it.ad}" }.toTypedArray()) { _, i ->
                        ac(context, belgeler[i].dosyaAdi, belgeler[i].tur)
                    }
                    .setNegativeButton("Kapat", null)
                    .show()
            }
        }

        // Seçilen dosyayı files/kitapciklar/ içine benzersiz bir adla kopyalar; kopyalanan dosyanın adını döner.
        private fun kopyala(context: Context, uri: Uri, tur: String): String? {
            val uzanti = MimeTypeMap.getSingleton().getExtensionFromMimeType(tur) ?: "pdf"
            val hedef = File(KitapciklarEkrani.klasor(context).apply { mkdirs() }, "${UUID.randomUUID()}.$uzanti")
            return try {
                val giris = context.contentResolver.openInputStream(uri) ?: return null
                giris.use { g -> hedef.outputStream().use { g.copyTo(it) } }
                hedef.name
            } catch (e: Exception) {
                hedef.delete()
                null
            }
        }
    }
}

// Parça formundaki ve Bakım pencerelerindeki belge listesi (📎 satırları).
// Kayıtlı belgeler veritabanından gelir; yeni eklenenler "bekleyen" olarak tutulur ve form kaydedilince
// aynı işlemde (transaction) veritabanına yazılır. Form kaydedilmeden kapanırsa bekleyen dosyalar silinir.
// Bekleyenin dosyası kopyalanmış olarak hazırdır: kaydederken sadece veritabanına satır eklenir.
//
// bekleyenler dışarıdan verilebilir: ekran döndürülünce kutu yeniden oluşur ama liste ekranda (Fragment) kalır.
class BelgeListesi(
    private val kutu: LinearLayout,
    private val bekleyenler: MutableList<Bekleyen> = mutableListOf()
) {

    data class Bekleyen(val dosyaAdi: String, val tur: String, val belgeTuru: BelgeTuru, val ad: String)

    private var kayitlilar: List<Kitapcik> = emptyList()

    init {
        ciz() // Döndürmeden önce eklenmiş belgeler varsa hemen görünsün
    }

    fun kayitlilariGoster(belgeler: List<Kitapcik>) {
        kayitlilar = belgeler
        ciz()
    }

    // Seçilen / çekilen dosyayı klasöre alır ve listeye ekler. Okunamazsa mesaj gösterir.
    suspend fun ekle(secilen: BelgeEkleyici.Secilen, belgeTuru: BelgeTuru) {
        val context = kutu.context
        val dosya = BelgeEkleyici.dosyayaAl(context.applicationContext, secilen)
        if (dosya == null) {
            Toast.makeText(context, "Dosya okunamadı", Toast.LENGTH_SHORT).show()
            return
        }
        bekleyenler += Bekleyen(dosya, secilen.tur, belgeTuru, secilen.ad)
        ciz()
    }

    // Formun kendi kaydıyla aynı withTransaction içinde çağrılır
    suspend fun veritabaninaYaz(db: Veritabani, aracId: Long, parcaId: Long? = null, gecmisId: Long? = null) {
        for (b in bekleyenler) {
            db.kitapciklar().ekle(Kitapcik(id = 0, aracId = aracId, parcaId = parcaId, gecmisId = gecmisId,
                belgeTuru = b.belgeTuru, ad = b.ad, dosyaAdi = b.dosyaAdi, tur = b.tur, eklenmeTarihi = LocalDate.now()))
        }
    }

    // Kaydedildi: dosyalar artık veritabanına bağlı, listeden çıkarılır (silinmez)
    fun kaydedildi() = bekleyenler.clear()

    // Form kaydedilmeden kapandı: bekleyen dosyalar silinir, telefonda sahipsiz dosya kalmaz
    fun vazgec(context: Context) = dosyalariSil(context, bekleyenler)

    companion object {
        // Bekleyen belgelerin dosyalarını siler ve listeyi boşaltır
        fun dosyalariSil(context: Context, bekleyenler: MutableList<Bekleyen>) {
            bekleyenler.forEach { File(KitapciklarEkrani.klasor(context), it.dosyaAdi).delete() }
            bekleyenler.clear()
        }

        // Bekleyenler ekranın kayıtlı durumuna (Bundle) düz yazı listesi olarak yazılır: her belge art arda 4 yazı
        fun yaziya(bekleyenler: List<Bekleyen>): ArrayList<String> =
            bekleyenler.flatMapTo(ArrayList()) { listOf(it.dosyaAdi, it.tur, it.belgeTuru.name, it.ad) }

        fun yazidan(yazilar: List<String>): List<Bekleyen> =
            yazilar.chunked(4).map { (dosyaAdi, tur, belgeTuru, ad) -> Bekleyen(dosyaAdi, tur, BelgeTuru.valueOf(belgeTuru), ad) }
    }

    // "📎 Parça faturası – Fotoğraf 07.12.2026"; bekleyenlerde "(kaydedince eklenir)". Dokununca açılır.
    private fun ciz() {
        val context = kutu.context
        kutu.removeAllViews()
        val satirlar = kayitlilar.map { Triple("📎 ${it.belgeTuru.etiket} – ${it.ad}", it.dosyaAdi, it.tur) } +
            bekleyenler.map { Triple("📎 ${it.belgeTuru.etiket} – ${it.ad} (kaydedince eklenir)", it.dosyaAdi, it.tur) }
        for ((metin, dosyaAdi, tur) in satirlar) {
            kutu.addView(TextView(context).apply {
                text = metin
                textSize = 15f
                setTextColor(ContextCompat.getColor(context, R.color.gn_yazi_soluk))
                val bosluk = (10 * resources.displayMetrics.density).toInt()
                setPadding(0, bosluk, 0, bosluk)
                setOnClickListener { BelgeEkleyici.ac(context, dosyaAdi, tur) }
            })
        }
        kutu.visibility = if (satirlar.isEmpty()) View.GONE else View.VISIBLE
    }
}
