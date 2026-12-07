package com.Lumos.gearnote

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import java.time.LocalDate

// Kullanıcının kendi eklediği servis / bakım kitapçığı (PDF ya da fotoğraf).
// Telif nedeniyle uygulama kitapçık içermez; dosya kullanıcının telefonundan kopyalanır ve
// uygulamanın kendi klasöründe (files/kitapciklar/) saklanır.
// İsteğe bağlı olarak aracın bir parçasına bağlanabilir (örn. turbonun montaj / garanti belgesi).
// Araç silinirse kitapçık silinmez, "araç seçilmemiş" olarak kalır; parça silinirse de parça bağı kalkar.
@Entity(
    tableName = "kitapciklar",
    foreignKeys = [
        ForeignKey(entity = AracKaydi::class, parentColumns = ["id"], childColumns = ["arac_id"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(entity = Parca::class, parentColumns = ["id"], childColumns = ["parca_id"], onDelete = ForeignKey.SET_NULL)
    ],
    indices = [Index("arac_id"), Index("parca_id")]
)
data class Kitapcik(
    @PrimaryKey(autoGenerate = true) val id: Long,
    @ColumnInfo(name = "arac_id") val aracId: Long?,
    @ColumnInfo(name = "parca_id") val parcaId: Long? = null,   // Boşsa kitapçık aracın geneli için
    val ad: String,
    @ColumnInfo(name = "dosya_adi") val dosyaAdi: String,   // files/kitapciklar/ içindeki dosyanın adı
    val tur: String,                                         // application/pdf, image/jpeg ...
    @ColumnInfo(name = "eklenme_tarihi") val eklenmeTarihi: LocalDate
)

@Dao
interface KitapcikIslemleri {

    @Query("SELECT * FROM kitapciklar ORDER BY eklenme_tarihi DESC, id DESC")
    suspend fun hepsi(): List<Kitapcik>

    @Insert
    suspend fun ekle(kitapcik: Kitapcik): Long

    @Delete
    suspend fun sil(kitapcik: Kitapcik)
}
