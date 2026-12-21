package com.Lumos.gearnote

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

// Parça ömrü hatırlatmaları için AlarmManager.
//
//  - Ömrü girilmiş parçanın yaklaşan değişim kartının son TARİHİNDEN GUN_SINIRI gün önce, saat 10:00'a alarm kurulur.
//    Alarm çalınca ParcaAlarmAlici, BakimHatirlatici.kontrolEt()'i çağırır; bildirim oradan gönderilir
//    (aynı kart iki kez bildirilmez).
//  - Km'ye bağlı hatırlatma alarmla yapılamaz: telefon aracın ne zaman o km'ye geleceğini bilemez.
//    Km tarafını günlük WorkManager kontrolü (BakimHatirlatici) yapmaya devam eder.
//  - Tam saat alarmı (setExact) kullanılmaz: SCHEDULE_EXACT_ALARM izni gerekir ve Google Play bunu yalnızca
//    saat / takvim uygulamalarına verir. setAndAllowWhileIdle izin istemez, telefon uykudayken de çalışır;
//    Android birkaç dakika geciktirebilir.
//  - Alarmlar telefon yeniden başlayınca silinir: ParcaAlarmAlici açılışta onları yeniden kurar.
//  - yaklasan_bakimlar tablosu izlenir: parça eklenince / sökülünce, bakım tamamlanınca, yedek geri yüklenince
//    alarmlar kendiliğinden yeniden kurulur. Her ekrana ayrıca çağrı eklemek gerekmez.
object ParcaAlarmi {

    private const val SAAT = 10                       // Hatırlatma günü saat kaçta
    private const val AYARLAR = "parca_alarmlari"
    private const val KURULANLAR = "kurulan_alarmlar" // İptal edebilmek için kurulan alarmların kart kimlikleri
    const val ALARM_EYLEMI = "com.Lumos.gearnote.PARCA_ALARMI"

    private val kapsam = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var izleyen: Job? = null
    private var izlenenDb: Veritabani? = null

    // Uygulama açılınca çağrılır. Tabloyu izlemeye başlar; ilk değer hemen geldiği için alarmlar da hemen kurulur.
    // Yedekten geri yüklenince veritabanı yeniden açılır: o durumda yeni veritabanı izlenir.
    fun izle(context: Context) {
        val uygulama = context.applicationContext
        val db = Veritabani.getir(uygulama)
        synchronized(this) {
            if (izlenenDb === db && izleyen?.isActive == true) return
            izleyen?.cancel()
            izlenenDb = db
            izleyen = kapsam.launch {
                db.invalidationTracker.createFlow("yaklasan_bakimlar").collect { guvenliKur(uygulama) }
            }
        }
    }

    // Ayarlar'da hatırlatmalar açılıp kapatılınca: kapatılınca bütün alarmlar iptal edilir.
    fun yenile(context: Context) {
        val uygulama = context.applicationContext
        kapsam.launch { guvenliKur(uygulama) }
    }

    private suspend fun guvenliKur(context: Context) {
        try {
            kur(context)
        } catch (e: Exception) {
            Log.e("GearNote", "Parça alarmları kurulamadı", e)
        }
    }

    // Alarmları veritabanına göre baştan kurar: artık olmayan kartların alarmı iptal edilir, kalanlar (yeniden) kurulur.
    suspend fun kur(context: Context) {
        val alarmYoneticisi = context.getSystemService(AlarmManager::class.java)
        val ayar = context.getSharedPreferences(AYARLAR, Context.MODE_PRIVATE)
        val simdi = System.currentTimeMillis()

        // kart kimliği -> alarm zamanı. Zamanı geçmiş olanlar kurulmaz (günlük kontrol zaten bildirir).
        val hedefler: Map<Long, Long> =
            if (!BakimHatirlatici.acikMi(context)) emptyMap()
            else Veritabani.getir(context).bakimlar().yaklasanlar()
                .filter { it.parcaId != null && it.sonTarih != null }
                .associate { it.id to alarmZamani(it.sonTarih!!) }
                .filterValues { it > simdi }

        val eskiler = ayar.getStringSet(KURULANLAR, emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }
        (eskiler - hedefler.keys).forEach { alarmYoneticisi.cancel(niyet(context, it)) }
        // Aynı kimlikle kurulan alarm eskisinin yerine geçer (tarih değiştiyse güncellenmiş olur)
        hedefler.forEach { (kartId, zaman) ->
            alarmYoneticisi.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, zaman, niyet(context, kartId))
        }
        ayar.edit().putStringSet(KURULANLAR, hedefler.keys.map { it.toString() }.toSet()).apply()
        Log.i("GearNote", "Parça alarmları: ${hedefler.size} kuruldu, ${(eskiler - hedefler.keys).size} iptal " +
            "(hatırlatma açık: ${BakimHatirlatici.acikMi(context)})")
    }

    // Son tarihten GUN_SINIRI gün önce, saat 10:00 (telefonun saat diliminde)
    fun alarmZamani(sonTarih: LocalDate): Long =
        sonTarih.minusDays(BakimHatirlatici.GUN_SINIRI).atTime(LocalTime.of(SAAT, 0))
            .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    // Her kartın kendi alarmı: requestCode = kart kimliği. Aynı kimlikle oluşturulan niyet iptal edilebilir.
    private fun niyet(context: Context, kartId: Long): PendingIntent {
        val intent = Intent(context, ParcaAlarmAlici::class.java).setAction(ALARM_EYLEMI)
        return PendingIntent.getBroadcast(
            context, kartId.toInt(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }
}

// Alarm çalınca ya da telefon yeniden başlayınca / uygulama güncellenince Android bunu çağırır.
// onReceive kısa sürmeli; veritabanı işi goAsync() ile arka planda bitirilir.
class ParcaAlarmAlici : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val uygulama = context.applicationContext
        val sonuc = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    ParcaAlarmi.ALARM_EYLEMI -> BakimHatirlatici.kontrolEt(uygulama)
                    // Alarmlar telefon kapanınca silinir: yeniden kurulur
                    Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> ParcaAlarmi.kur(uygulama)
                }
            } catch (e: Exception) {
                Log.e("GearNote", "Parça alarmı işlenemedi", e)
            } finally {
                sonuc.finish()
            }
        }
    }
}
