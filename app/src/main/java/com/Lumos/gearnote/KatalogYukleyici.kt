package com.Lumos.gearnote

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

// assets/katalog.json dosyasını veritabanının katalog tablolarına yükler.
//
// Ne zaman yükler: İlk açılışta, ya da json'daki "surum" numarası artırıldığında.
// Yani kataloğa araç ekledikten sonra json'daki "surum"u 1 artırmak yeterli; uygulama
// bir sonraki açılışta kataloğu yeniler. Kullanıcının araçları, bakımları, parçaları silinmez.
//
// json'da yer kazanmak için boş (null) alanlar hiç yazılmaz; olmayan alan null sayılır.
// json'da yer kazanmak için kısaltmalar:
//   tip: "O" = otomobil, "M" = motosiklet, "I" = ikisi de (sadece markalarda)
//   model: [id, "ad"]  ya da markası "I" ise [id, "ad", "O"/"M"]
object KatalogYukleyici {

    private const val DOSYA = "katalog.json"
    private const val AYARLAR = "katalog"
    private const val SURUM_ANAHTARI = "yuklu_surum"

    // Dosya okuma ve json çözme ekranı dondurmasın diye arka planda (IO) yapılır
    suspend fun yukleGerekirse(context: Context) = withContext(Dispatchers.IO) {
        val ayarlar = context.getSharedPreferences(AYARLAR, Context.MODE_PRIVATE)
        val katalog = Veritabani.getir(context).katalog()

        // Önce sadece dosyanın başındaki sürüm okunur; katalog zaten bu sürümle yüklüyse
        // 3,4 MB'lık dosyanın tamamını okumadan hemen çıkılır.
        val bastakiSurum = dosyaSurumu(context)
        if (bastakiSurum != null && ayarlar.getInt(SURUM_ANAHTARI, -1) == bastakiSurum && katalog.markaSayisi() > 0) {
            return@withContext
        }

        // Yükleme gerekiyor: dosyanın tamamı okunur
        val json = JSONObject(context.assets.open(DOSYA).bufferedReader(Charsets.UTF_8).use { it.readText() })
        val surum = json.getInt("surum")
        // Baştan sürüm okunamadıysa (yedek yol) kontrol burada yapılır
        if (ayarlar.getInt(SURUM_ANAHTARI, -1) == surum && katalog.markaSayisi() > 0) return@withContext

        val markalar = mutableListOf<Marka>()
        val modeller = mutableListOf<Model>()
        json.getJSONArray("markalar").nesneler().forEach { m ->
            val markaId = m.getInt("id")
            val markaTipi = tip(m.getString("tip"))
            markalar += Marka(markaId, m.getString("ad"), markaTipi, rozetAdi = m.optBoolean("rozet", false))

            val liste = m.getJSONArray("modeller")
            for (i in 0 until liste.length()) {
                val satir = liste.getJSONArray(i)
                val modelTipi = if (satir.length() > 2) tip(satir.getString(2)) else markaTipi
                modeller += Model(satir.getInt(0), markaId, satir.getString(1), modelTipi)
            }
        }

        val kasalar = json.optJSONArray("kasalar").nesneler().map { k ->
            Kasa(
                id = k.getInt("id"), modelId = k.getInt("model"), ad = k.getString("ad"),
                baslangicYili = k.getInt("baslangic"), bitisYili = k.intYaDaNull("bitis"),
                gorsel = k.yaziYaDaNull("gorsel"), frenHidroligi = k.yaziYaDaNull("fren"),
                bijonDuzeni = k.yaziYaDaNull("bijon"), merkezDelikMm = k.ondalikYaDaNull("merkezDelik"),
                fabrikaJanti = k.yaziYaDaNull("jant")
            )
        }
        val motorlar = json.optJSONArray("motorlar").nesneler().map { m ->
            Motor(
                id = m.getInt("id"), kasaId = m.getInt("kasa"), ad = m.getString("ad"),
                hacimCc = m.intYaDaNull("cc"), gucHp = m.intYaDaNull("hp"), yakit = m.getString("yakit"),
                motorYagiLt = m.ondalikYaDaNull("yagLt"), motorYagiTipi = m.yaziYaDaNull("yagTipi"),
                antifrizLt = m.ondalikYaDaNull("antifrizLt"), bataryaKwh = m.ondalikYaDaNull("bataryaKwh")
            )
        }
        // tip: "O" = otomatik, "M" = manuel
        val sanzimanlar = json.optJSONArray("sanzimanlar").nesneler().map { s ->
            Sanziman(
                id = s.getInt("id"), kasaId = s.getInt("kasa"), motorId = s.intYaDaNull("motor"),
                tip = if (s.getString("tip") == "M") SanzimanTipleri.MANUEL else SanzimanTipleri.OTOMATIK,
                ad = s.getString("ad"), baslangicYili = s.intYaDaNull("baslangic"), bitisYili = s.intYaDaNull("bitis"),
                yagTipi = s.yaziYaDaNull("yagTipi"), yagLt = s.ondalikYaDaNull("yagLt"),
                degisimKm = s.intYaDaNull("km"), degisimAy = s.intYaDaNull("ay")
            )
        }
        val paketler = json.optJSONArray("paketler").nesneler().map { p ->
            Paket(p.getInt("id"), p.getInt("kasa"), p.getString("ad"), p.yaziYaDaNull("lastik"), p.yaziYaDaNull("basinc"))
        }
        val cekisler = json.optJSONArray("cekisler").nesneler().map { c ->
            Cekis(c.getInt("id"), c.getInt("kasa"), c.getString("ad"))
        }
        val planlar = json.optJSONArray("bakimPlanlari").nesneler().map { p ->
            BakimPlani(p.getInt("id"), p.getInt("kasa"), p.intYaDaNull("motor"), p.getString("islem"),
                p.intYaDaNull("km"), p.intYaDaNull("ay"))
        }

        katalog.kataloguYenile(markalar, modeller, kasalar, motorlar, sanzimanlar, paketler, cekisler, planlar)
        ayarlar.edit().putInt(SURUM_ANAHTARI, surum).apply()
    }

    private fun tip(kisa: String) = when (kisa) {
        "M" -> AracTipleri.MOTOSIKLET
        "I" -> AracTipleri.IKISI
        else -> AracTipleri.OTOMOBIL
    }

    // katalog.json'un ilk 200 karakterinden "surum" değerini okur ("surum": 7 dosyanın en başındadır).
    // Bulamazsa null döner; o zaman dosyanın tamamı okunup sürüm oradan alınır.
    private fun dosyaSurumu(context: Context): Int? {
        val bas = CharArray(200)
        val okunan = context.assets.open(DOSYA).bufferedReader(Charsets.UTF_8).use { it.read(bas) }
        if (okunan <= 0) return null
        return SURUM_DESENI.find(String(bas, 0, okunan))?.groupValues?.get(1)?.toIntOrNull()
    }

    private val SURUM_DESENI = Regex("\"surum\"\\s*:\\s*(\\d+)")

    // ---- json yardımcıları ----
    private fun JSONArray?.nesneler(): List<JSONObject> =
        if (this == null) emptyList() else (0 until length()).map { getJSONObject(it) }

    private fun JSONObject.intYaDaNull(ad: String): Int? = if (isNull(ad)) null else getInt(ad)
    private fun JSONObject.ondalikYaDaNull(ad: String): Double? = if (isNull(ad)) null else getDouble(ad)
    private fun JSONObject.yaziYaDaNull(ad: String): String? = if (isNull(ad)) null else getString(ad)
}
