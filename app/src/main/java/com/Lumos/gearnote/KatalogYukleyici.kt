package com.Lumos.gearnote

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.util.JsonReader
import android.util.JsonToken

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

        // Yükleme gerekiyor. Dosya akış olarak (JsonReader) parça parça okunur: 3,4 MB'lık metnin tamamı ve
        // onun JSONObject ağacı aynı anda belleğe alınmaz; her kayıt okunduğu anda tabloya yazılacak nesneye çevrilir.
        var surum: Int? = null
        val markalar = mutableListOf<Marka>()
        val modeller = mutableListOf<Model>()
        val kasalar = mutableListOf<Kasa>()
        val motorlar = mutableListOf<Motor>()
        val sanzimanlar = mutableListOf<Sanziman>()
        val paketler = mutableListOf<Paket>()
        val cekisler = mutableListOf<Cekis>()
        val planlar = mutableListOf<BakimPlani>()

        JsonReader(context.assets.open(DOSYA).bufferedReader(Charsets.UTF_8)).use { okuyucu ->
            okuyucu.beginObject()
            while (okuyucu.hasNext()) {
                when (okuyucu.nextName()) {
                    "surum" -> surum = okuyucu.nextInt()
                    "markalar" -> okuyucu.diziOku { markayiOku(it, markalar, modeller) }
                    "kasalar" -> okuyucu.diziOku { k -> val n = k.nesne(); kasalar += Kasa(
                        id = n.int("id")!!, modelId = n.int("model")!!, ad = n.yazi("ad")!!,
                        baslangicYili = n.int("baslangic")!!, bitisYili = n.int("bitis"),
                        gorsel = n.yazi("gorsel"), frenHidroligi = n.yazi("fren"),
                        bijonDuzeni = n.yazi("bijon"), merkezDelikMm = n.ondalik("merkezDelik"),
                        fabrikaJanti = n.yazi("jant")) }
                    "motorlar" -> okuyucu.diziOku { m -> val n = m.nesne(); motorlar += Motor(
                        id = n.int("id")!!, kasaId = n.int("kasa")!!, ad = n.yazi("ad")!!,
                        hacimCc = n.int("cc"), gucHp = n.int("hp"), yakit = n.yazi("yakit")!!,
                        motorYagiLt = n.ondalik("yagLt"), motorYagiTipi = n.yazi("yagTipi"),
                        antifrizLt = n.ondalik("antifrizLt"), bataryaKwh = n.ondalik("bataryaKwh")) }
                    // tip: "O" = otomatik, "M" = manuel
                    "sanzimanlar" -> okuyucu.diziOku { s -> val n = s.nesne(); sanzimanlar += Sanziman(
                        id = n.int("id")!!, kasaId = n.int("kasa")!!, motorId = n.int("motor"),
                        tip = if (n.yazi("tip") == "M") SanzimanTipleri.MANUEL else SanzimanTipleri.OTOMATIK,
                        ad = n.yazi("ad")!!, baslangicYili = n.int("baslangic"), bitisYili = n.int("bitis"),
                        yagTipi = n.yazi("yagTipi"), yagLt = n.ondalik("yagLt"),
                        degisimKm = n.int("km"), degisimAy = n.int("ay")) }
                    "paketler" -> okuyucu.diziOku { p -> val n = p.nesne(); paketler += Paket(
                        n.int("id")!!, n.int("kasa")!!, n.yazi("ad")!!, n.yazi("lastik"), n.yazi("basinc")) }
                    "cekisler" -> okuyucu.diziOku { c -> val n = c.nesne(); cekisler += Cekis(
                        n.int("id")!!, n.int("kasa")!!, n.yazi("ad")!!) }
                    "bakimPlanlari" -> okuyucu.diziOku { p -> val n = p.nesne(); planlar += BakimPlani(
                        n.int("id")!!, n.int("kasa")!!, n.int("motor"), n.yazi("islem")!!, n.int("km"), n.int("ay")) }
                    else -> okuyucu.skipValue() // "aciklama" gibi kataloğa girmeyen alanlar
                }
            }
            okuyucu.endObject()
        }
        val okunanSurum = surum ?: error("katalog.json'da \"surum\" yok")
        // Baştan sürüm okunamadıysa (yedek yol) kontrol burada yapılır
        if (ayarlar.getInt(SURUM_ANAHTARI, -1) == okunanSurum && katalog.markaSayisi() > 0) return@withContext

        katalog.kataloguYenile(markalar, modeller, kasalar, motorlar, sanzimanlar, paketler, cekisler, planlar)
        ayarlar.edit().putInt(SURUM_ANAHTARI, okunanSurum).apply()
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

    // Marka: {"id", "ad", "tip", "rozet", "modeller": [[id, "ad"], [id, "ad", "O"/"M"], ...]}
    private fun markayiOku(okuyucu: JsonReader, markalar: MutableList<Marka>, modeller: MutableList<Model>) {
        var id = 0; var ad = ""; var tipKisa = "O"; var rozet = false
        val satirlar = mutableListOf<List<String>>() // Modeller markanın tipi okununca oluşturulur
        okuyucu.beginObject()
        while (okuyucu.hasNext()) {
            when (okuyucu.nextName()) {
                "id" -> id = okuyucu.nextInt()
                "ad" -> ad = okuyucu.nextString()
                "tip" -> tipKisa = okuyucu.nextString()
                "rozet" -> rozet = okuyucu.nextBoolean()
                "modeller" -> okuyucu.diziOku { m ->
                    val satir = mutableListOf<String>()
                    m.beginArray()
                    while (m.hasNext()) satir += m.nextString() // sayılar da yazı olarak okunur
                    m.endArray()
                    satirlar += satir
                }
                else -> okuyucu.skipValue()
            }
        }
        okuyucu.endObject()
        val markaTipi = tip(tipKisa)
        markalar += Marka(id, ad, markaTipi, rozetAdi = rozet)
        for (satir in satirlar) {
            val modelTipi = if (satir.size > 2) tip(satir[2]) else markaTipi
            modeller += Model(satir[0].toInt(), id, satir[1], modelTipi)
        }
    }

    // ---- akış (JsonReader) yardımcıları ----

    // [ {...}, {...} ] dizisindeki her eleman için islem çağrılır
    private inline fun JsonReader.diziOku(islem: (JsonReader) -> Unit) {
        beginArray()
        while (hasNext()) islem(this)
        endArray()
    }

    // Düz bir nesneyi (iç içe olmayan) ad -> değer haritasına okur. Sayılar yazı olarak tutulur;
    // null ve olmayan alan aynı sayılır (json'da yer kazanmak için boş alanlar yazılmıyor).
    private fun JsonReader.nesne(): Map<String, String> {
        val alanlar = HashMap<String, String>()
        beginObject()
        while (hasNext()) {
            val ad = nextName()
            when (peek()) {
                JsonToken.NULL -> nextNull()
                JsonToken.BOOLEAN -> alanlar[ad] = nextBoolean().toString()
                JsonToken.NUMBER, JsonToken.STRING -> alanlar[ad] = nextString()
                else -> skipValue()
            }
        }
        endObject()
        return alanlar
    }

    private fun Map<String, String>.int(ad: String): Int? = this[ad]?.toInt()
    private fun Map<String, String>.ondalik(ad: String): Double? = this[ad]?.toDouble()
    private fun Map<String, String>.yazi(ad: String): String? = this[ad]
}
