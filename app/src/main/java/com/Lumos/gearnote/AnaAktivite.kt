package com.Lumos.gearnote

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.util.TypedValue
import android.view.View
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.GravityCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.drawerlayout.widget.DrawerLayout
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.withStarted
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class AnaAktivite : AppCompatActivity() {

    private lateinit var drawerLayout: DrawerLayout

    // Yan menü maddeleri
    private lateinit var menuGarajim: TextView
    private lateinit var menuYaklasanBakimlar: TextView
    private lateinit var menuKitapciklar: TextView
    private lateinit var menuAyarlar: TextView
    private lateinit var menuAracEkle: TextView
    private lateinit var menuVeriKaynaklari: TextView
    private lateinit var menuGucCevirici: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        // Kayıtlı görünüm (koyu / açık / sistem) ekran çizilmeden önce uygulanır
        Gorunum.uygula(this)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.ana_aktivite)

        // XML'deki 20dp kenar boşluğu korunur, sistem çubuklarının (saat, gezinme tuşları) üstüne eklenir
        val kenarBosluk = (20 * resources.displayMetrics.density).toInt()
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            // Klavye açıksa alttaki boşluk klavye kadar olur; böylece form klavyenin altında kalmaz
            val klavye = insets.getInsets(WindowInsetsCompat.Type.ime())
            v.setPadding(
                systemBars.left + kenarBosluk,
                systemBars.top + kenarBosluk,
                systemBars.right + kenarBosluk,
                maxOf(systemBars.bottom, klavye.bottom) + kenarBosluk
            )
            insets
        }
        // Yan menü de saat çubuğunun altından başlasın (3 çizgi ana ekrandakiyle aynı hizada olsun)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.menuPanel)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top + kenarBosluk, 0, systemBars.bottom + kenarBosluk)
            insets
        }

        yanMenuyuKur()

        // Araç kataloğunu (assets/katalog.json) veritabanına yükle. Sadece ilk açılışta
        // ya da json'daki "surum" artınca yükler; diğer açılışlarda hemen geçer.
        lifecycleScope.launch {
            try {
                KatalogYukleyici.yukleGerekirse(applicationContext)
            } catch (e: CancellationException) {
                throw e // Ekran kapanırken görev iptal edildi; bu bir hata değil, iptal devam etmeli
            } catch (e: Exception) {
                Log.e("GearNote", "Katalog yüklenemedi", e)
                // Katalog olmadan Araç Ekle'de marka listesi boş kalır; kullanıcı nedenini bilsin
                Toast.makeText(this@AnaAktivite,
                    "Araç kataloğu yüklenemedi. Uygulamayı kapatıp yeniden açın.", Toast.LENGTH_LONG).show()
            }
            // Genel kontrol listesi değişince (GenelBakimlar.SURUM) daha önce eklenmiş araçlara eksikler bir kez eklenir
            try {
                val ayarlar = getSharedPreferences("bakim", MODE_PRIVATE)
                if (ayarlar.getInt("genel_kontrol_surumu", 0) < GenelBakimlar.SURUM) {
                    BakimHesaplayici.genelOnerileriTamamla(Veritabani.getir(applicationContext))
                    ayarlar.edit().putInt("genel_kontrol_surumu", GenelBakimlar.SURUM).apply()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("GearNote", "Genel öneriler eklenemedi", e)
            }
        }

        // Garajda araç varsa uygulama doğrudan Garajım ile açılsın (sadece ilk açılışta, döndürmede değil).
        // Araç yoksa ve daha önce gösterilmediyse kısa kullanım anlatımı açılır.
        if (savedInstanceState == null) {
            lifecycleScope.launch {
                val aracVar = Veritabani.getir(applicationContext).araclar().sayi() > 0
                // Veritabanı okunurken uygulama arka plana alındıysa ekran değiştirilemez (Android hata verir, uygulama
                // çökerdi). withStarted: uygulama öndeyse hemen çalışır, değilse kullanıcı geri dönünce çalışır.
                withStarted {
                    val acikEkran = supportFragmentManager.findFragmentById(R.id.fragmentContainer)
                    if (acikEkran is AnaSayfaEkrani) {
                        if (aracVar) anaEkraniDegistir(GarajEkrani())
                        else if (!TanitimEkrani.gosterildiMi(this@AnaAktivite)) ekranAc(TanitimEkrani())
                    }
                }
            }
        }

        // Uygulama ilk açıldığında ana ekranı göster (ekran döndürülünce tekrar ekleme)
        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .replace(R.id.fragmentContainer, AnaSayfaEkrani())
                .commit()
        }
        // Hangi ekran açıksa menüde o madde kırmızı görünsün
        supportFragmentManager.addOnBackStackChangedListener { seciliMaddeyiGuncelle() }
        supportFragmentManager.registerFragmentLifecycleCallbacks(object : FragmentManager.FragmentLifecycleCallbacks() {
            override fun onFragmentResumed(fm: FragmentManager, f: Fragment) = seciliMaddeyiGuncelle()
        }, false)

        // Günlük bakım / km kontrolü (zaten kuruluysa dokunulmaz)
        BakimHatirlatici.kur(applicationContext)
        ParcaAlarmi.izle(applicationContext) // Parça ömrü alarmları (tarihe bağlı)
        // Bildirime dokunularak açıldıysa ilgili ekran; değilse km'si eskiyen araç varsa km penceresi
        if (savedInstanceState == null) bildirimdenAc(intent, acilis = true)
    }

    // Uygulama zaten açıkken bildirime dokunulursa yeni pencere açılmaz, niyet buraya gelir
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        bildirimdenAc(intent, acilis = false)
    }

    // ---------------- Bildirimden açılış / km hatırlatması ----------------

    private fun bildirimdenAc(intent: Intent, acilis: Boolean) {
        val ekran = intent.getStringExtra(BakimHatirlatici.ACILIS_EKRANI)
        intent.removeExtra(BakimHatirlatici.ACILIS_EKRANI) // Döndürmede / geri gelişte tekrar açılmasın
        when (ekran) {
            BakimHatirlatici.EKRAN_YAKLASAN -> anaEkraniDegistir(YaklasanBakimlarEkrani())
            BakimHatirlatici.EKRAN_KM -> kmSor(bildirimden = true)
            else -> if (acilis) kmSor(bildirimden = false)
        }
    }

    // Açılışta: km'si 7 günden uzun süredir girilmemiş araçlar sorulur ("Sonra" denince 7 gün sorulmaz).
    // Bildirimden gelince erteleme dikkate alınmaz; hepsi güncelse bütün araçlar gösterilir.
    private fun kmSor(bildirimden: Boolean) {
        if (!bildirimden && !BakimHatirlatici.kmSorulabilir(this)) return
        lifecycleScope.launch {
            val araclar = try {
                Veritabani.getir(applicationContext).araclar().hepsiBilgileriyle()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("GearNote", "Km hatırlatması için araçlar okunamadı", e)
                return@launch
            }
            val sorulacaklar = BakimHatirlatici.kmEskiAraclar(araclar).ifEmpty { if (bildirimden) araclar else emptyList() }
            KmGuncellePenceresi.goster(this@AnaAktivite, lifecycleScope, sorulacaklar, ertelenebilir = !bildirimden) {
                // Açık ekran km'yi gösteriyorsa (Garajım, Araç Detayı) yenilensin (uygulama arkadaysa geri dönünce)
                lifecycleScope.launch {
                    withStarted {
                        supportFragmentManager.findFragmentById(R.id.fragmentContainer)?.let { ekran ->
                            supportFragmentManager.beginTransaction().detach(ekran).attach(ekran).commit()
                        }
                    }
                }
            }
        }
    }

    // ---------------- 4. ekran: Yan menü ----------------

    private fun yanMenuyuKur() {
        drawerLayout = findViewById(R.id.drawerLayout)
        menuGarajim = findViewById(R.id.menuGarajim)
        menuYaklasanBakimlar = findViewById(R.id.menuYaklasanBakimlar)
        menuKitapciklar = findViewById(R.id.menuKitapciklar)
        menuAyarlar = findViewById(R.id.menuAyarlar)
        menuAracEkle = findViewById(R.id.menuAracEkle)
        menuVeriKaynaklari = findViewById(R.id.menuVeriKaynaklari)
        menuGucCevirici = findViewById(R.id.menuGucCevirici)

        findViewById<ImageButton>(R.id.btnMenu).setOnClickListener {
            drawerLayout.openDrawer(GravityCompat.START)
        }
        findViewById<ImageButton>(R.id.btnMenuKapat).setOnClickListener {
            drawerLayout.closeDrawer(GravityCompat.START)
        }
        // Geri oku: telefonun geri tuşuyla aynı işi yapar
        findViewById<ImageButton>(R.id.btnGeri).setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        menuGarajim.setOnClickListener { menudenAc { anaEkraniDegistir(GarajEkrani()) } }
        menuYaklasanBakimlar.setOnClickListener { menudenAc { anaEkraniDegistir(YaklasanBakimlarEkrani()) } }
        menuKitapciklar.setOnClickListener { menudenAc { ekranAc(KitapciklarEkrani()) } }
        menuAyarlar.setOnClickListener { menudenAc { ekranAc(AyarlarEkrani()) } }
        menuAracEkle.setOnClickListener { menudenAc { ekranAc(AracEkleEkrani()) } }
        menuVeriKaynaklari.setOnClickListener { menudenAc { ekranAc(VeriKaynaklariEkrani()) } }
        menuGucCevirici.setOnClickListener { menudenAc { ekranAc(GucCeviriciEkrani()) } }

        // Menü açıkken geri tuşu önce menüyü kapatsın
        val menuyuKapatGeri = object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() = drawerLayout.closeDrawer(GravityCompat.START)
        }
        onBackPressedDispatcher.addCallback(this, menuyuKapatGeri)
        drawerLayout.addDrawerListener(object : DrawerLayout.SimpleDrawerListener() {
            override fun onDrawerOpened(drawerView: View) { menuyuKapatGeri.isEnabled = true }
            override fun onDrawerClosed(drawerView: View) { menuyuKapatGeri.isEnabled = false }
        })
    }

    private fun menudenAc(islem: () -> Unit) {
        drawerLayout.closeDrawer(GravityCompat.START)
        islem()
    }

    // Açık olan ekranın menü maddesini kırmızı yapar, diğerlerini normal bırakır.
    // Geri dönülecek ekran varsa (Araç Ekle, Araç Detay, Parçalar ...) geri okunu da gösterir.
    private fun seciliMaddeyiGuncelle() {
        findViewById<ImageButton>(R.id.btnGeri).visibility =
            if (supportFragmentManager.backStackEntryCount > 0) View.VISIBLE else View.GONE

        val seciliMadde = when (val ekran = supportFragmentManager.findFragmentById(R.id.fragmentContainer)) {
            is GarajEkrani, is AracDetayEkrani, is ParcalarEkrani, is ParcaEkleEkrani, is MasraflarEkrani -> menuGarajim
            is YaklasanBakimlarEkrani -> menuYaklasanBakimlar
            is AracEkleEkrani -> if (ekran.guncellemeModu) menuGarajim else menuAracEkle
            is VeriKaynaklariEkrani -> menuVeriKaynaklari
            is GucCeviriciEkrani -> menuGucCevirici
            is KitapciklarEkrani -> menuKitapciklar
            is AyarlarEkrani -> menuAyarlar
            else -> null
        }
        val normalYazi = ContextCompat.getColor(this, R.color.gn_yazi)
        val seciliYazi = ContextCompat.getColor(this, R.color.gn_menu_secili_yazi)
        // Seçili olmayan maddelerin arka planı: dokununca dalgalanan şeffaf arka plan
        val normalArkaPlan = TypedValue().also {
            theme.resolveAttribute(android.R.attr.selectableItemBackground, it, true)
        }.resourceId

        for (madde in listOf(menuGarajim, menuYaklasanBakimlar, menuKitapciklar, menuAyarlar, menuAracEkle, menuVeriKaynaklari, menuGucCevirici)) {
            if (madde == seciliMadde) {
                madde.setBackgroundResource(R.drawable.menu_secili)
                madde.setTextColor(seciliYazi)
            } else {
                madde.setBackgroundResource(normalArkaPlan)
                madde.setTextColor(normalYazi)
            }
        }
    }

    // ---------------- Ekran geçişleri ----------------

    // Açık ekranların hepsini kapatıp verilen ekranı ana ekran yapar (geri tuşu uygulamadan çıkar).
    // Örnek: Araç kaydedilince form kapanır, Garajım ana ekran olur.
    fun anaEkraniDegistir(fragment: Fragment) {
        supportFragmentManager.popBackStack(null, FragmentManager.POP_BACK_STACK_INCLUSIVE)
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragmentContainer, fragment)
            .commit()
    }

    // Yeni bir ekran açar; geri tuşu bir önceki ekrana döner.
    fun ekranAc(fragment: Fragment) {
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragmentContainer, fragment)
            .addToBackStack(null)
            .commit()
    }
}
