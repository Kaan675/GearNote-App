package com.Lumos.gearnote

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
import kotlinx.coroutines.launch

class AnaAktivite : AppCompatActivity() {

    private lateinit var drawerLayout: DrawerLayout

    // Yan menü maddeleri
    private lateinit var menuGarajim: TextView
    private lateinit var menuYaklasanBakimlar: TextView
    private lateinit var menuKitapciklar: TextView
    private lateinit var menuAyarlar: TextView
    private lateinit var menuAracEkle: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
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
            } catch (e: Exception) {
                Log.e("GearNote", "Katalog yüklenemedi", e)
            }
        }

        // Garajda araç varsa uygulama doğrudan Garajım ile açılsın (sadece ilk açılışta, döndürmede değil)
        if (savedInstanceState == null) {
            lifecycleScope.launch {
                val aracVar = Veritabani.getir(applicationContext).araclar().sayi() > 0
                val acikEkran = supportFragmentManager.findFragmentById(R.id.fragmentContainer)
                if (aracVar && acikEkran is AnaSayfaEkrani) anaEkraniDegistir(GarajEkrani())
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
    }

    // ---------------- 4. ekran: Yan menü ----------------

    private fun yanMenuyuKur() {
        drawerLayout = findViewById(R.id.drawerLayout)
        menuGarajim = findViewById(R.id.menuGarajim)
        menuYaklasanBakimlar = findViewById(R.id.menuYaklasanBakimlar)
        menuKitapciklar = findViewById(R.id.menuKitapciklar)
        menuAyarlar = findViewById(R.id.menuAyarlar)
        menuAracEkle = findViewById(R.id.menuAracEkle)

        findViewById<ImageButton>(R.id.btnMenu).setOnClickListener {
            drawerLayout.openDrawer(GravityCompat.START)
        }
        findViewById<ImageButton>(R.id.btnMenuKapat).setOnClickListener {
            drawerLayout.closeDrawer(GravityCompat.START)
        }

        menuGarajim.setOnClickListener { menudenAc { anaEkraniDegistir(GarajEkrani()) } }
        menuYaklasanBakimlar.setOnClickListener { menudenAc { anaEkraniDegistir(YaklasanBakimlarEkrani()) } }
        menuKitapciklar.setOnClickListener { menudenAc { yakinda("Kitapçıklar") } }
        menuAyarlar.setOnClickListener { menudenAc { yakinda("Ayarlar") } }
        menuAracEkle.setOnClickListener { menudenAc { ekranAc(AracEkleEkrani()) } }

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

    private fun yakinda(ekranAdi: String) {
        Toast.makeText(this, "$ekranAdi yakında eklenecek", Toast.LENGTH_SHORT).show()
    }

    // Açık olan ekranın menü maddesini kırmızı yapar, diğerlerini normal bırakır.
    private fun seciliMaddeyiGuncelle() {
        val seciliMadde = when (val ekran = supportFragmentManager.findFragmentById(R.id.fragmentContainer)) {
            is GarajEkrani, is AracDetayEkrani, is ParcalarEkrani, is ParcaEkleEkrani -> menuGarajim
            is YaklasanBakimlarEkrani -> menuYaklasanBakimlar
            is AracEkleEkrani -> if (ekran.guncellemeModu) menuGarajim else menuAracEkle
            else -> null
        }
        val normalYazi = ContextCompat.getColor(this, R.color.gn_yazi)
        val seciliYazi = ContextCompat.getColor(this, R.color.gn_menu_secili_yazi)
        // Seçili olmayan maddelerin arka planı: dokununca dalgalanan şeffaf arka plan
        val normalArkaPlan = TypedValue().also {
            theme.resolveAttribute(android.R.attr.selectableItemBackground, it, true)
        }.resourceId

        for (madde in listOf(menuGarajim, menuYaklasanBakimlar, menuKitapciklar, menuAyarlar, menuAracEkle)) {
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
