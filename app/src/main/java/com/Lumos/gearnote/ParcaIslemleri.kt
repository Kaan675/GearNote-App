package com.Lumos.gearnote

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update

// Araçlara takılan parçalar
@Dao
interface ParcaIslemleri {

    @Insert suspend fun ekle(parca: Parca): Long
    @Update suspend fun guncelle(parca: Parca)

    @Query("SELECT * FROM parcalar WHERE id = :id")
    suspend fun parca(id: Long): Parca?

    // Önce takılı olanlar (sokulme_tarihi boş), sonra sökülenler; kategori sırası ekranda ayarlanır
    @Query("SELECT * FROM parcalar WHERE arac_id = :aracId ORDER BY sokulme_tarihi IS NOT NULL, kategori, ad")
    suspend fun aracinParcalari(aracId: Long): List<Parca>

    // Yaklaşan Bakımlar ekranında parça kartlarına tür / marka etiketi koymak için (bütün araçların)
    @Query("SELECT * FROM parcalar")
    suspend fun hepsi(): List<Parca>
}
