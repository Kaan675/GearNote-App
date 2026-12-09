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
// Ekranda "Belgeler" olarak görünür: servis kitapçığı, bakım fişi, parça faturası ya da parça fotoğrafı
// (tablonun adı ilk sürümden kaldığı için "kitapciklar"). Dosya telefondan seçilir ya da kamerayla çekilir.
// İsteğe bağlı olarak aracın bir parçasına (örn. turbonun faturası) ya da bakım geçmişindeki bir kayda
// (o bakımın fişi) bağlanabilir.
// Araç silinirse belge silinmez, "araç seçilmemiş" olarak kalır; parça ya da bakım kaydı silinirse de bağı kalkar.
@Entity(
    tableName = "kitapciklar",
    foreignKeys = [
        ForeignKey(entity = AracKaydi::class, parentColumns = ["id"], childColumns = ["arac_id"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(entity = Parca::class, parentColumns = ["id"], childColumns = ["parca_id"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(entity = GecmisBakim::class, parentColumns = ["id"], childColumns = ["gecmis_id"], onDelete = ForeignKey.SET_NULL)
    ],
    indices = [Index("arac_id"), Index("parca_id"), Index("gecmis_id")]
)
data class Kitapcik(
    @PrimaryKey(autoGenerate = true) val id: Long,
    @ColumnInfo(name = "arac_id") val aracId: Long?,
    @ColumnInfo(name = "parca_id") val parcaId: Long? = null,   // Boşsa belge aracın geneli için
    @ColumnInfo(name = "gecmis_id") val gecmisId: Long? = null, // Bakım fişiyse bağlı olduğu bakım kaydı
    @ColumnInfo(name = "belge_turu", defaultValue = "KITAPCIK") val belgeTuru: BelgeTuru = BelgeTuru.KITAPCIK,
    val ad: String,
    @ColumnInfo(name = "dosya_adi") val dosyaAdi: String,   // files/kitapciklar/ içindeki dosyanın adı
    val tur: String,                                         // application/pdf, image/jpeg ...
    @ColumnInfo(name = "eklenme_tarihi") val eklenmeTarihi: LocalDate
)

// Belgenin türü. etiket: Tür kutusunda ve 📎 listesinde; baslik: Belgeler ekranındaki grup başlığı.
// Sıra, Belgeler ekranındaki grupların sırasıdır.
enum class BelgeTuru(val etiket: String, val baslik: String) {
    KITAPCIK("Servis kitapçığı", "Servis Kitapçıkları"),
    BAKIM_FISI("Bakım fişi", "Bakım Fişleri"),
    FATURA("Parça faturası", "Parça Faturaları"),
    PARCA_FOTO("Parça fotoğrafı", "Parça Fotoğrafları");
}

@Dao
interface KitapcikIslemleri {

    @Query("SELECT * FROM kitapciklar ORDER BY eklenme_tarihi DESC, id DESC")
    suspend fun hepsi(): List<Kitapcik>

    // Araç detayı ve Parçalar ekranındaki 📎 işaretleri için: aracın bütün belgeleri
    @Query("SELECT * FROM kitapciklar WHERE arac_id = :aracId ORDER BY eklenme_tarihi DESC, id DESC")
    suspend fun aracinBelgeleri(aracId: Long): List<Kitapcik>

    // Parça formunda parçanın, Bakım Düzenle penceresinde kaydın belgeleri
    @Query("SELECT * FROM kitapciklar WHERE parca_id = :parcaId ORDER BY eklenme_tarihi DESC, id DESC")
    suspend fun parcaninBelgeleri(parcaId: Long): List<Kitapcik>

    @Query("SELECT * FROM kitapciklar WHERE gecmis_id = :gecmisId ORDER BY eklenme_tarihi DESC, id DESC")
    suspend fun gecmisinBelgeleri(gecmisId: Long): List<Kitapcik>

    @Insert
    suspend fun ekle(kitapcik: Kitapcik): Long

    @Delete
    suspend fun sil(kitapcik: Kitapcik)
}
