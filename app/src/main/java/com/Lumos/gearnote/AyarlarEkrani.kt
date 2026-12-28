package com.Lumos.gearnote

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import android.util.Log
import android.view.View
import android.widget.RadioGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.google.android.material.materialswitch.MaterialSwitch
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter
import java.util.Locale

// Menü > Ayarlar: görünüm (Koyu / Açık / Sistem), bildirimler (bakım hatırlatmaları) ve yedekleme (Yedek Al / Yedekten Geri Yükle).
class AyarlarEkrani : Fragment(R.layout.ekran_ayarlar) {

    // Geri yüklenecek yedek dosyasını seçmek için
    private val yedekSec = registerForActivityResult(IndirilenlerdenSec()) { uri ->
        uri?.let { yedegiSec(it) }
    }

    // Anahtar açılınca bildirim izni istenir; verilmezse anahtar kapanır
    private val bildirimIzni = BildirimIzni(this) { verildi ->
        context?.let { BakimHatirlatici.ayarla(it, verildi) }
        view?.findViewById<MaterialSwitch>(R.id.swHatirlatma)?.isChecked = verildi
    }

    override fun onResume() {
        super.onResume()
        // Telefonun ayarlarından dönünce anahtar gerçek durumu göstersin
        val context = requireContext()
        view?.findViewById<MaterialSwitch>(R.id.swHatirlatma)?.isChecked =
            BakimHatirlatici.acikMi(context) && BakimHatirlatici.izinVar(context)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        // Kullanıcı dokununca (koddan isChecked değişince değil) çalışır
        view.findViewById<MaterialSwitch>(R.id.swHatirlatma).setOnClickListener { anahtar ->
            if ((anahtar as MaterialSwitch).isChecked) {
                anahtar.isChecked = false // İzin gelirse bildirimIzni açar
                bildirimIzni.iste()
            } else {
                BakimHatirlatici.ayarla(requireContext(), false)
            }
        }
        view.findViewById<MaterialButton>(R.id.btnYedekAl).setOnClickListener {
            // PIN belirlenince yedek doğrudan İndirilenler klasörüne kaydedilir
            YedekParolaPenceresi.yeniParola(requireContext()) { yedekAl(it) }
        }
        view.findViewById<MaterialButton>(R.id.btnGeriYukle).setOnClickListener { yedekListesi() }

        view.findViewById<MaterialButton>(R.id.btnNasilKullanilir).setOnClickListener {
            (requireActivity() as AnaAktivite).ekranAc(TanitimEkrani())
        }

        val grup = view.findViewById<RadioGroup>(R.id.rgGorunum)
        grup.check(
            when (Gorunum.secili(requireContext())) {
                Gorunum.ACIK -> R.id.rbAcik
                Gorunum.SISTEM -> R.id.rbSistem
                else -> R.id.rbKoyu
            }
        )
        // Seçim değişince kaydedilir ve hemen uygulanır (ekran yeni renklerle yeniden çizilir)
        grup.setOnCheckedChangeListener { _, id ->
            val secim = when (id) {
                R.id.rbAcik -> Gorunum.ACIK
                R.id.rbSistem -> Gorunum.SISTEM
                else -> Gorunum.KOYU
            }
            Gorunum.kaydet(requireContext(), secim)
            Gorunum.uygula(requireContext())
        }
    }

    // ---------------- Yedekleme ----------------

    private fun yedekAl(parola: CharArray) {
        val context = requireContext().applicationContext
        butonlar(false)
        Toast.makeText(context, "Yedek şifreleniyor…", Toast.LENGTH_SHORT).show()
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                Yedekleme.yedekAl(context, parola)
                Toast.makeText(context, "Şifreli yedek İndirilenler klasörüne kaydedildi", Toast.LENGTH_LONG).show()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("GearNote", "Yedek alınamadı", e)
                Toast.makeText(context, "Yedek alınamadı: ${e.message ?: "bilinmeyen hata"}", Toast.LENGTH_LONG).show()
            } finally {
                parola.fill(' ') // Parola bellekte gereğinden uzun kalmasın
                butonlar(true)
            }
        }
    }

    // Bu telefonda alınan yedekler tarihleriyle listelenir, klasör aramak gerekmez.
    // Liste boşsa (yeni telefon, yeniden kurulum) doğrudan dosya seçme ekranı açılır.
    private fun yedekListesi() {
        val context = requireContext().applicationContext
        butonlar(false)
        viewLifecycleOwner.lifecycleScope.launch {
            val yedekler = try {
                Yedekleme.kayitliYedekler(context)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("GearNote", "Yedekler listelenemedi", e)
                emptyList()
            } finally {
                butonlar(true)
            }
            if (yedekler.isEmpty()) { dosyaSec(); return@launch }

            // Aynı dakikada alınan iki yedek karışmasın diye saniye de yazılır
            val bicim = DateTimeFormatter.ofPattern("d MMMM yyyy, HH:mm:ss", Locale.forLanguageTag("tr"))
            MaterialAlertDialogBuilder(requireContext(), R.style.GearNote_Pencere)
                .setBackground(ContextCompat.getDrawable(requireContext(), R.drawable.pencere))
                .setTitle("Hangi yedek?")
                .setItems(yedekler.map { it.zaman.format(bicim) }.toTypedArray()) { _, sira -> yedegiSec(yedekler[sira].uri) }
                .setNeutralButton("Başka dosya seç") { _, _ -> dosyaSec() }
                .setNegativeButton("Vazgeç", null)
                .show()
        }
    }

    // Başka telefondan taşınan yedekler ve eski .zip'ler için telefonun dosya seçme ekranı.
    // Bazı dosya yöneticileri zip'i farklı türle gösterir; o yüzden her dosya seçilebilir, içi kontrol edilir
    private fun dosyaSec() {
        try { yedekSec.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) }
        catch (e: ActivityNotFoundException) { dosyaEkraniYok() }
    }

    // Şifreli yedekte önce parola sorulur; eski .zip yedekleri parolasız açılır
    private fun yedegiSec(kaynak: Uri) {
        val context = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                if (Yedekleme.sifreliMi(context, kaynak)) parolaSor(kaynak, Yedekleme.secilenAd(context, kaynak), null)
                else yedegiHazirla(kaynak, null, null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("GearNote", "Yedek okunamadı", e)
                Toast.makeText(context, "Yedek okunamadı", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun parolaSor(kaynak: Uri, dosyaAdi: String?, hata: String?) =
        YedekParolaPenceresi.parolaSor(requireContext(), dosyaAdi, hata) { yedegiHazirla(kaynak, dosyaAdi, it) }

    // Seçilen dosya açılıp kontrol edilir; sorun yoksa onay sorulur. Telefondaki veriler henüz değişmez.
    private fun yedegiHazirla(kaynak: Uri, dosyaAdi: String?, parola: CharArray?) {
        val context = requireContext().applicationContext
        butonlar(false)
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val bilgi = Yedekleme.hazirla(context, kaynak, parola)
                onaySor(bilgi)
            } catch (e: CancellationException) {
                throw e
            } catch (e: YedekSifreleme.CozmeHatasi) {
                parolaSor(kaynak, dosyaAdi, e.message) // Pencere hatayla yeniden açılır
            } catch (e: Yedekleme.YedekHatasi) {
                Toast.makeText(context, e.message, Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                Log.e("GearNote", "Yedek okunamadı", e)
                Toast.makeText(context, "Yedek okunamadı", Toast.LENGTH_LONG).show()
            } finally {
                parola?.fill(' ')
                butonlar(true)
            }
        }
    }

    private fun onaySor(bilgi: Yedekleme.YedekBilgisi) {
        val context = requireContext()
        val kitapcik = if (bilgi.kitapcikSayisi > 0) " ve ${bilgi.kitapcikSayisi} kitapçık" else ""
        MaterialAlertDialogBuilder(context, R.style.GearNote_Pencere)
            .setBackground(ContextCompat.getDrawable(context, R.drawable.pencere))
            .setTitle("Yedek geri yüklensin mi?")
            .setMessage("${bilgi.tarih} tarihli yedek$kitapcik bulundu.\n\n" +
                "Telefondaki mevcut araç, bakım, parça ve kitapçık bilgileri silinip yedektekilerle değiştirilecek. " +
                "Uygulama ardından yeniden başlayacak.")
            .setNegativeButton("Vazgeç") { _, _ -> Yedekleme.temizle(context) }
            .setOnCancelListener { Yedekleme.temizle(context) }
            .setPositiveButton("Geri Yükle") { _, _ -> geriYukle() }
            .show()
    }

    private fun geriYukle() {
        val aktivite = requireActivity()
        butonlar(false)
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                Yedekleme.geriYukle(aktivite.applicationContext)
                Toast.makeText(aktivite, "Yedek geri yüklendi", Toast.LENGTH_SHORT).show()
                // Uygulama baştan açılır: yeni veritabanıyla Garajım'dan kaldığı yerden devam eder
                val yeniden = Intent(aktivite, AnaAktivite::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                aktivite.startActivity(yeniden)
                aktivite.finish()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("GearNote", "Yedek geri yüklenemedi", e)
                Toast.makeText(aktivite, "Yedek geri yüklenemedi: ${e.message ?: "bilinmeyen hata"}",
                    Toast.LENGTH_LONG).show()
                butonlar(true)
            }
        }
    }

    // İşlem sürerken iki kez basılmasın
    private fun butonlar(acik: Boolean) {
        val view = view ?: return
        view.findViewById<MaterialButton>(R.id.btnYedekAl).isEnabled = acik
        view.findViewById<MaterialButton>(R.id.btnGeriYukle).isEnabled = acik
    }

    private fun dosyaEkraniYok() =
        Toast.makeText(requireContext(), "Dosya ekranı açılamadı", Toast.LENGTH_SHORT).show()
}

// Dosya seçme ekranını "İndirilenler" görünümünde açar; bu olmadan ekran en son kullanılan klasörde açılıyor.
// Aynı klasöre depolama yolundan ("primary:Download") gidilirse Android içini gizleyip boş gösteriyor.
private class IndirilenlerdenSec : ActivityResultContracts.OpenDocument() {
    override fun createIntent(context: Context, input: Array<String>): Intent =
        super.createIntent(context, input).putExtra(
            DocumentsContract.EXTRA_INITIAL_URI,
            DocumentsContract.buildRootUri("com.android.providers.downloads.documents", "downloads")
        )
}

// Uygulamanın görünümü (tema). Seçim telefonda saklanır; AnaAktivite açılırken uygular.
// Renkler: açık tema values/colors.xml, koyu tema values-night/colors.xml.
object Gorunum {
    const val KOYU = "koyu"
    const val ACIK = "acik"
    const val SISTEM = "sistem"

    private fun ayarlar(context: Context) = context.getSharedPreferences("ayarlar", Context.MODE_PRIVATE)

    fun secili(context: Context): String = ayarlar(context).getString("gorunum", KOYU) ?: KOYU

    fun kaydet(context: Context, secim: String) = ayarlar(context).edit().putString("gorunum", secim).apply()

    fun uygula(context: Context) {
        AppCompatDelegate.setDefaultNightMode(
            when (secili(context)) {
                ACIK -> AppCompatDelegate.MODE_NIGHT_NO
                SISTEM -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
                else -> AppCompatDelegate.MODE_NIGHT_YES
            }
        )
    }
}
