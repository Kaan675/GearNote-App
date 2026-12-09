package com.Lumos.gearnote

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update

// Yaklaşan bakımlar ve bakım geçmişi
@Dao
interface BakimIslemleri {

    // ---------- Yaklaşan bakımlar ----------

    @Insert suspend fun yaklasanEkle(bakim: Bakim): Long
    @Insert suspend fun yaklasanlariEkle(bakimlar: List<Bakim>)
    @Delete suspend fun yaklasanSil(bakim: Bakim)
    @Update suspend fun yaklasanGuncelle(bakim: Bakim)

    // Sıra: tarihi olanlar en yakın tarihten başlayarak, sonra sadece km'si olanlar en küçük km'den
    @Query("SELECT * FROM yaklasan_bakimlar ORDER BY son_tarih IS NULL, son_tarih, son_km")
    suspend fun yaklasanlar(): List<Bakim>

    @Query("SELECT * FROM yaklasan_bakimlar WHERE arac_id = :aracId ORDER BY son_tarih IS NULL, son_tarih, son_km")
    suspend fun aracinYaklasanlari(aracId: Long): List<Bakim>

    // Araç güncellenince (motor değişti vb.) kitapçık planından gelenler yeniden hesaplanır
    @Query("DELETE FROM yaklasan_bakimlar WHERE arac_id = :aracId AND (plan_id IS NOT NULL OR sanziman_id IS NOT NULL OR genel_id IS NOT NULL)")
    suspend fun planliYaklasanlariSil(aracId: Long)

    // Parça güncellenince / sökülünce o parçanın yaklaşan değişimi yeniden hesaplanır
    @Query("DELETE FROM yaklasan_bakimlar WHERE parca_id = :parcaId")
    suspend fun parcaninYaklasaniniSil(parcaId: Long)

    // ---------- Bakım geçmişi ----------

    @Insert suspend fun gecmiseEkle(kayit: GecmisBakim): Long
    @Update suspend fun gecmisGuncelle(kayit: GecmisBakim) // Araç detayında kayda dokunup düzeltince
    @Delete suspend fun gecmisSil(kayit: GecmisBakim)       // Yanlış girilen kaydı silmek için

    @Query("SELECT * FROM gecmis_bakimlar WHERE arac_id = :aracId ORDER BY tarih DESC, id DESC")
    suspend fun aracinGecmisi(aracId: Long): List<GecmisBakim>

    // "Tamamlandı": yaklaşanlardan çıkar, geçmişe ekle, varsa bir sonrakini ekle — hepsi ya da hiçbiri.
    // Geçmiş kaydının id'sini döner (pencerede eklenen fişler bu kayda bağlanır).
    @Transaction
    suspend fun tamamla(bakim: Bakim, kayit: GecmisBakim, sonraki: Bakim?): Long {
        yaklasanSil(bakim)
        val id = gecmiseEkle(kayit)
        if (sonraki != null) yaklasanEkle(sonraki)
        return id
    }
}
