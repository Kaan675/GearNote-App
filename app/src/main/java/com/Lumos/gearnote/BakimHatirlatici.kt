package com.Lumos.gearnote

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.concurrent.TimeUnit

// Bakım ve km hatırlatmaları. İnternet gerekmez: kontrol telefonda, veritabanına bakarak yapılır.
//
//  - WorkManager günde bir kez arka planda kontrolEt()'i çalıştırır (telefon yeniden başlasa da sürer).
//  - Bakım: son tarihe GUN_SINIRI gün kala ya da aracın kayıtlı km'si son km'ye KM_SINIRI km yaklaşınca
//    (ya da geçince) bildirim. Her bakım kartı bir kez bildirilir; bakım tamamlanınca yeni kart oluşur.
//  - Km: bir aracın km'si KM_SORMA_GUN günden uzun süredir girilmediyse haftada en fazla bir kez
//    "Km'nizi güncelleyin" bildirimi. Uygulama aracın gerçek km'sini bilemez; km bildirimi bu yüzden var.
//  - Bildirime dokununca uygulama Yaklaşan Bakımlar ekranında ya da km penceresiyle açılır.
object BakimHatirlatici {

    const val GUN_SINIRI = 7L       // Son tarihe kaç gün kala hatırlatılır
    const val KM_SINIRI = 1_000     // Son km'ye kaç km kala hatırlatılır
    const val KM_SORMA_GUN = 7L     // Km kaç gündür girilmediyse sorulur

    // Bildirimden açılınca AnaAktivite'nin hangi ekranı açacağı
    const val ACILIS_EKRANI = "acilisEkrani"
    const val EKRAN_YAKLASAN = "yaklasan"
    const val EKRAN_KM = "km"

    private const val KANAL = "bakim_hatirlatma"
    private const val IS_ADI = "gunluk_bakim_kontrolu"
    private const val BILDIRIM_BAKIM = 1
    private const val BILDIRIM_KM = 2

    private const val AYARLAR = "hatirlatma"
    private const val ACIK = "acik"
    private const val IZIN_SORULDU = "izin_soruldu"
    private const val BILDIRILENLER = "bildirilen_bakimlar"
    private const val KM_BILDIRIM_GUNU = "km_bildirim_gunu"
    private const val KM_SORMA_ERTELE = "km_sorma_ertele"

    private val tarihBicimi = DateTimeFormatter.ofPattern("dd.MM.yyyy")

    private fun ayarlar(context: Context) = context.getSharedPreferences(AYARLAR, Context.MODE_PRIVATE)

    // ---------------- Ayarlar ----------------

    // Kullanıcının Ayarlar'daki seçimi (varsayılan açık). İzin yoksa açık olsa da bildirim gönderilmez.
    fun acikMi(context: Context) = ayarlar(context).getBoolean(ACIK, true)
    fun ayarla(context: Context, acik: Boolean) {
        ayarlar(context).edit().putBoolean(ACIK, acik).apply()
        ParcaAlarmi.yenile(context) // Kapatılınca parça alarmları iptal edilir, açılınca kurulur
    }

    // Telefon bildirim göstermeye izin veriyor mu? (Android 13+ izin; eski sürümlerde uygulamanın bildirimleri kapatılmış olabilir)
    fun izinVar(context: Context) = NotificationManagerCompat.from(context).areNotificationsEnabled()

    // Yaklaşan Bakımlar ekranı izni sadece bir kez kendiliğinden sorar; sonra Ayarlar'dan açılır
    fun izinSorulduMu(context: Context) = ayarlar(context).getBoolean(IZIN_SORULDU, false)
    fun izinSoruldu(context: Context) = ayarlar(context).edit().putBoolean(IZIN_SORULDU, true).apply()

    // "Sonra" denince km penceresi bu güne kadar açılışta sorulmaz
    fun kmSormayiErtele(context: Context) =
        ayarlar(context).edit().putLong(KM_SORMA_ERTELE, LocalDate.now().plusDays(KM_SORMA_GUN).toEpochDay()).apply()
    fun kmSorulabilir(context: Context) =
        LocalDate.now().toEpochDay() >= ayarlar(context).getLong(KM_SORMA_ERTELE, 0)

    // Km'si KM_SORMA_GUN günden uzun süredir girilmemiş araçlar (tarihi bilinmeyenler de)
    fun kmEskiAraclar(araclar: List<AracBilgisi>): List<AracBilgisi> {
        val sinir = LocalDate.now().minusDays(KM_SORMA_GUN)
        return araclar.filter { it.kmTarihi == null || it.kmTarihi.isBefore(sinir) }
    }

    // "bugün", "dün", "12 gün önce"
    fun kacGunOnce(tarih: LocalDate?): String {
        tarih ?: return "tarih bilinmiyor"
        return when (val gun = ChronoUnit.DAYS.between(tarih, LocalDate.now())) {
            0L -> "bugün"
            1L -> "dün"
            else -> "$gun gün önce"
        }
    }

    // ---------------- Günlük kontrolün kurulması ----------------

    // Uygulama her açıldığında çağrılır. KEEP: zaten kuruluysa dokunulmaz (sayaç baştan başlamaz).
    fun kur(context: Context) {
        val istek = PeriodicWorkRequestBuilder<GunlukKontrol>(1, TimeUnit.DAYS).build()
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork(IS_ADI, ExistingPeriodicWorkPolicy.KEEP, istek)
    }

    // WorkManager'ın çalıştırdığı iş. Hata olursa sadece log'a yazılır; ertesi gün yine dener.
    class GunlukKontrol(context: Context, parametreler: WorkerParameters) : CoroutineWorker(context, parametreler) {
        override suspend fun doWork(): Result {
            try {
                kontrolEt(applicationContext)
            } catch (e: Exception) {
                Log.e("GearNote", "Bakım hatırlatma kontrolü yapılamadı", e)
            }
            return Result.success()
        }
    }

    // ---------------- Kontrol ----------------

    // Günlük işte ve km güncellenince çağrılır.
    suspend fun kontrolEt(context: Context) {
        if (!acikMi(context) || !izinVar(context)) return
        kanaliKur(context)
        val db = Veritabani.getir(context)
        val araclar = db.araclar().hepsiBilgileriyle()
        if (araclar.isEmpty()) return
        bakimlariKontrolEt(context, db.bakimlar().yaklasanlar(), araclar.associateBy { it.id })
        kmKontrolEt(context, araclar)
    }

    private fun bakimlariKontrolEt(context: Context, bakimlar: List<Bakim>, araclar: Map<Long, AracBilgisi>) {
        val bugun = LocalDate.now()
        val yaklasanlar = bakimlar.filter { bakim ->
            val arac = araclar[bakim.aracId] ?: return@filter false
            val tarihYakin = bakim.sonTarih?.let { !it.isAfter(bugun.plusDays(GUN_SINIRI)) } ?: false
            val kmYakin = bakim.sonKm?.let { arac.km >= it - KM_SINIRI } ?: false
            tarihYakin || kmYakin
        }

        // Daha önce bildirilenler tekrar bildirilmez. Listede sadece hâlâ var olan kartlar tutulur
        // (tamamlanan / silinen kartın kimliği listeden düşer).
        val ayar = ayarlar(context)
        val eskiler = ayar.getStringSet(BILDIRILENLER, emptySet()).orEmpty()
        val yaklasanKimlikler = yaklasanlar.map { it.id.toString() }.toSet()
        val yeniler = yaklasanlar.filter { it.id.toString() !in eskiler }
        ayar.edit().putStringSet(BILDIRILENLER, yaklasanKimlikler).apply()
        if (yeniler.isEmpty()) return

        // "Volkswagen Passat · Son tarih: 06.12.2027 ya da Son km: 285.000"
        fun ayrinti(bakim: Bakim): String {
            val arac = araclar[bakim.aracId]?.gorunenAd.orEmpty()
            val sinirlar = listOfNotNull(
                bakim.sonTarih?.let { "Son tarih: ${it.format(tarihBicimi)}" },
                bakim.sonKm?.let { "Son km: ${it.binlikNokta()}" }
            ).joinToString(" ya da ")
            return "$arac · $sinirlar"
        }

        val bildirim = temelBildirim(context, EKRAN_YAKLASAN)
        if (yeniler.size == 1) {
            val bakim = yeniler.first()
            bildirim.setContentTitle("${bakim.islem} yaklaşıyor")
                .setContentText(ayrinti(bakim))
                .setStyle(NotificationCompat.BigTextStyle().bigText(ayrinti(bakim)))
        } else {
            val liste = NotificationCompat.InboxStyle()
            yeniler.take(6).forEach { liste.addLine("${it.islem} · ${araclar[it.aracId]?.gorunenAd.orEmpty()}") }
            if (yeniler.size > 6) liste.setSummaryText("+${yeniler.size - 6} bakım daha")
            bildirim.setContentTitle("${yeniler.size} bakım yaklaşıyor")
                .setContentText(yeniler.joinToString(", ") { it.islem })
                .setStyle(liste)
        }
        gonder(context, BILDIRIM_BAKIM, bildirim)
    }

    private fun kmKontrolEt(context: Context, araclar: List<AracBilgisi>) {
        val eskiler = kmEskiAraclar(araclar)
        if (eskiler.isEmpty()) return
        // Haftada en fazla bir kez
        val ayar = ayarlar(context)
        val bugun = LocalDate.now().toEpochDay()
        if (bugun - ayar.getLong(KM_BILDIRIM_GUNU, Long.MIN_VALUE / 2) < KM_SORMA_GUN) return
        ayar.edit().putLong(KM_BILDIRIM_GUNU, bugun).apply()

        val metin = if (eskiler.size == 1) {
            val arac = eskiler.first()
            "${arac.gorunenAd}: son kayıt ${arac.km.binlikNokta()} km (${kacGunOnce(arac.kmTarihi)}). " +
                "Güncel km'yi girin, yaklaşan bakımları doğru hatırlatalım."
        } else {
            "${eskiler.size} aracınızın km'si bir haftadan uzun süredir güncellenmedi. " +
                "Güncel km'yi girin, yaklaşan bakımları doğru hatırlatalım."
        }
        val bildirim = temelBildirim(context, EKRAN_KM)
            .setContentTitle("Km'nizi güncelleyin")
            .setContentText(metin)
            .setStyle(NotificationCompat.BigTextStyle().bigText(metin))
        gonder(context, BILDIRIM_KM, bildirim)
    }

    // ---------------- Bildirim ----------------

    // Android 8+ bildirimleri bir kanala ait olmak zorunda; kullanıcı kanalı telefon ayarlarından da kapatabilir
    private fun kanaliKur(context: Context) {
        val kanal = NotificationChannel(KANAL, "Bakım hatırlatmaları", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "Yaklaşan bakımlar ve km güncelleme hatırlatmaları"
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(kanal)
    }

    // Dokununca uygulamayı verilen ekranla açan bildirim iskeleti
    private fun temelBildirim(context: Context, ekran: String): NotificationCompat.Builder {
        val niyet = Intent(context, AnaAktivite::class.java)
            .putExtra(ACILIS_EKRANI, ekran)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val acilis = PendingIntent.getActivity(
            context, ekran.hashCode(), niyet, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(context, KANAL)
            .setSmallIcon(R.drawable.bildirim)
            .setContentIntent(acilis)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
    }

    private fun gonder(context: Context, kimlik: Int, bildirim: NotificationCompat.Builder) {
        if (!izinVar(context)) return
        try {
            NotificationManagerCompat.from(context).notify(kimlik, bildirim.build())
        } catch (e: SecurityException) {
            // İzin kontrol ile gönderme arasında geri alınmış olabilir; uygulama çökmesin
            Log.w("GearNote", "Bildirim izni yok", e)
        }
    }
}
