package com.Lumos.gearnote

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction

// Katalog sorguları: araç ekleme formundaki birbirini daraltan listeler bunları kullanır.
@Dao
interface KatalogIslemleri {

    // ---------- Form listeleri ----------

    @Query("SELECT * FROM markalar ORDER BY ad COLLATE NOCASE")
    suspend fun markalar(): List<Marka>

    @Query("SELECT * FROM modeller WHERE marka_id = :markaId ORDER BY ad COLLATE NOCASE")
    suspend fun modeller(markaId: Int): List<Model>

    // Sadece otomobil ya da sadece motosiklet markaları (ikisini de üretenler her iki listede)
    @Query("SELECT * FROM markalar WHERE tip = :tip OR tip = 'IKISI' ORDER BY ad COLLATE NOCASE")
    suspend fun tipinMarkalari(tip: String): List<Marka>

    // Markanın sadece verilen tipteki modelleri (Honda + MOTOSIKLET -> Africa Twin, PCX ...)
    @Query("SELECT * FROM modeller WHERE marka_id = :markaId AND tip = :tip ORDER BY ad COLLATE NOCASE")
    suspend fun tipinModelleri(markaId: Int, tip: String): List<Model>

    @Query("SELECT * FROM kasalar WHERE model_id = :modelId ORDER BY baslangic_yili")
    suspend fun kasalar(modelId: Int): List<Kasa>

    // Verilen yıl hangi kasaya düşüyor? (bitis_yili boşsa kasa hâlâ üretiliyor)
    // Nesil geçiş yıllarında iki kasa da kapsayabilir: yeni nesil seçilir.
    @Query("""
        SELECT * FROM kasalar
        WHERE model_id = :modelId AND baslangic_yili <= :yil AND (bitis_yili IS NULL OR bitis_yili >= :yil)
        ORDER BY baslangic_yili DESC
        LIMIT 1
    """)
    suspend fun yilinKasasi(modelId: Int, yil: Int): Kasa?

    @Query("SELECT * FROM motorlar WHERE kasa_id = :kasaId ORDER BY ad")
    suspend fun motorlar(kasaId: Int): List<Motor>

    @Query("SELECT * FROM cekisler WHERE kasa_id = :kasaId ORDER BY id")
    suspend fun cekisler(kasaId: Int): List<Cekis>

    @Query("SELECT * FROM paketler WHERE kasa_id = :kasaId ORDER BY id")
    suspend fun paketler(kasaId: Int): List<Paket>

    // ---------- Şanzıman ----------

    // Kasanın şanzıman bilgisi var mı? Yoksa motor listesi şanzımana göre daraltılmaz.
    @Query("SELECT COUNT(*) FROM sanzimanlar WHERE kasa_id = :kasaId")
    suspend fun sanzimanSayisi(kasaId: Int): Int

    // Seçilen yıl ve şanzıman tipinde (Otomatik/Manuel) gerçekten satılmış motorlar.
    // Şanzıman bilgisi hiç olmayan motorlar da listelenir (veri setinde şanzımanı bilinmeyen sürümler gizlenmesin).
    @Query("""
        SELECT * FROM motorlar m
        WHERE m.kasa_id = :kasaId AND (EXISTS (
            SELECT 1 FROM sanzimanlar s
            WHERE s.kasa_id = :kasaId AND s.tip = :tip
              AND (s.motor_id IS NULL OR s.motor_id = m.id)
              AND (s.baslangic_yili IS NULL OR s.baslangic_yili <= :yil)
              AND (s.bitis_yili IS NULL OR s.bitis_yili >= :yil))
          OR NOT EXISTS (
            SELECT 1 FROM sanzimanlar s2
            WHERE s2.kasa_id = :kasaId AND (s2.motor_id IS NULL OR s2.motor_id = m.id)))
        ORDER BY m.ad
    """)
    suspend fun sanzimanaUygunMotorlar(kasaId: Int, tip: String, yil: Int): List<Motor>

    // Kullanıcının aracına uyan şanzımanlar. Motor bilinmiyorsa (null) o tip ve yıldaki hepsi gelir.
    @Query("""
        SELECT * FROM sanzimanlar
        WHERE kasa_id = :kasaId AND tip = :tip
          AND (:motorId IS NULL OR motor_id IS NULL OR motor_id = :motorId)
          AND (baslangic_yili IS NULL OR baslangic_yili <= :yil)
          AND (bitis_yili IS NULL OR bitis_yili >= :yil)
        ORDER BY id
    """)
    suspend fun eslesenSanzimanlar(kasaId: Int, tip: String, yil: Int, motorId: Int?): List<Sanziman>

    @Query("SELECT * FROM sanzimanlar WHERE id = :id")
    suspend fun sanziman(id: Int): Sanziman?

    // ---------- Araç detayı / güncelleme ----------

    @Query("SELECT * FROM markalar WHERE id = :id")
    suspend fun marka(id: Int): Marka?

    @Query("SELECT * FROM modeller WHERE id = :id")
    suspend fun model(id: Int): Model?

    @Query("SELECT * FROM kasalar WHERE id = :id")
    suspend fun kasa(id: Int): Kasa?

    @Query("SELECT * FROM motorlar WHERE id = :id")
    suspend fun motor(id: Int): Motor?

    @Query("SELECT * FROM paketler WHERE id = :id")
    suspend fun paket(id: Int): Paket?

    @Query("SELECT * FROM bakim_planlari WHERE id = :id")
    suspend fun bakimPlani(id: Int): BakimPlani?

    // Bu kasa + motor için geçerli bakım planları (motor_id boş olanlar bütün motorlar için)
    @Query("SELECT * FROM bakim_planlari WHERE kasa_id = :kasaId AND (motor_id IS NULL OR motor_id = :motorId)")
    suspend fun bakimPlanlari(kasaId: Int, motorId: Int?): List<BakimPlani>

    // ---------- Katalog yükleme (KatalogYukleyici kullanır) ----------

    @Query("SELECT COUNT(*) FROM markalar")
    suspend fun markaSayisi(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun markalariEkle(liste: List<Marka>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun modelleriEkle(liste: List<Model>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun kasalariEkle(liste: List<Kasa>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun motorlariEkle(liste: List<Motor>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun paketleriEkle(liste: List<Paket>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun sanzimanlariEkle(liste: List<Sanziman>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun cekisleriEkle(liste: List<Cekis>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun bakimPlanlariniEkle(liste: List<BakimPlani>)

    // Markalar silinince bağlı modeller, kasalar, motorlar, çekişler ve planlar da silinir (CASCADE)
    @Query("DELETE FROM markalar")
    suspend fun kataloguSil()

    // Kataloğu tek seferde değiştirir: yarıda kalırsa hiçbir şey değişmez
    @Transaction
    suspend fun kataloguYenile(
        markalar: List<Marka>, modeller: List<Model>, kasalar: List<Kasa>,
        motorlar: List<Motor>, sanzimanlar: List<Sanziman>, paketler: List<Paket>, cekisler: List<Cekis>,
        planlar: List<BakimPlani>
    ) {
        kataloguSil()
        markalariEkle(markalar)
        modelleriEkle(modeller)
        kasalariEkle(kasalar)
        motorlariEkle(motorlar)
        sanzimanlariEkle(sanzimanlar)
        paketleriEkle(paketler)
        cekisleriEkle(cekisler)
        bakimPlanlariniEkle(planlar)
    }
}
