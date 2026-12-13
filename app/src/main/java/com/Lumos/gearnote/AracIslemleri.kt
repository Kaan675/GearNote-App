package com.Lumos.gearnote

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update

// Kullanıcının araçları (araclarim tablosu)
@Dao
interface AracIslemleri {

    @Insert
    suspend fun ekle(arac: AracKaydi): Long // Yeni aracın id'sini döndürür

    @Update
    suspend fun guncelle(arac: AracKaydi)

    @Delete
    suspend fun sil(arac: AracKaydi) // Aracın bakımları ve parçaları da silinir (CASCADE)

    @Query("SELECT * FROM araclarim WHERE id = :id")
    suspend fun kayit(id: Long): AracKaydi?

    @Query("SELECT COUNT(*) FROM araclarim")
    suspend fun sayi(): Int

    // Sadece yeni km daha büyükse günceller (bakım tamamlanınca / elle bakım eklenince). Km'nin girildiği gün de yazılır.
    @Query("UPDATE araclarim SET km = :km, km_tarihi = ${AracIslemleri.BUGUN} WHERE id = :id AND km < :km")
    suspend fun kmArtir(id: Long, km: Int)

    // "Km'nizi güncelleyin" penceresi: aynı km girilse bile tarih yenilenir (kullanıcı km'yi onayladı)
    @Query("UPDATE araclarim SET km = :km, km_tarihi = ${AracIslemleri.BUGUN} WHERE id = :id")
    suspend fun kmGuncelle(id: Long, km: Int)

    // Ekranlarda gösterilecek bilgiler: marka/model/motor adları katalogdan, yoksa elle yazılandan gelir
    @Query("${AracIslemleri.BILGI_SORGUSU} ORDER BY marka_adi COLLATE NOCASE, model_adi COLLATE NOCASE")
    suspend fun hepsiBilgileriyle(): List<AracBilgisi>

    @Query("${AracIslemleri.BILGI_SORGUSU} WHERE a.id = :id")
    suspend fun bilgileriyle(id: Long): AracBilgisi?

    companion object {
        // Bugünün tarihi SQL'de, LocalDate'in saklandığı biçimde (1970'ten beri gün sayısı, telefonun saatiyle)
        const val BUGUN = "CAST(julianday('now', 'localtime') - 2440587.5 AS INTEGER)"

        const val BILGI_SORGUSU = """
            SELECT a.id,
                   COALESCE(mr.ad, a.elle_marka, '')       AS marka_adi,
                   COALESCE(md.ad, a.elle_model, '')       AS model_adi,
                   COALESCE(md.tip, a.elle_tip, 'OTOMOBIL') AS tip,
                   a.yil, a.km, a.kasa_id, a.motor_id,
                   COALESCE(mt.ad, a.elle_motor, '')       AS motor_adi,
                   a.paket_id, a.cekis,
                   COALESCE(mr.rozet_adi, 0)               AS rozet_adi,
                   mt.ad                                   AS katalog_motor_adi,
                   a.sanziman_tipi, a.km_tarihi
            FROM araclarim a
            LEFT JOIN modeller md ON md.id = a.model_id
            LEFT JOIN markalar mr ON mr.id = md.marka_id
            LEFT JOIN motorlar mt ON mt.id = a.motor_id
        """
    }
}
