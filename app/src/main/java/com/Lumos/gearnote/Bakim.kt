package com.Lumos.gearnote

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.LocalDate

// Bir aracın yapılması gereken (yaklaşan) bakımı. Araç silinince bakımları da silinir.
// Kitapçıktaki bakım planından (plan_id) ya da parçanın değişim ömründen (parca_id) otomatik oluşur.
// Son tarih ve son km'den hangisi önce gelirse o geçerlidir; ikisinden biri boş olabilir.
@Entity(
    tableName = "yaklasan_bakimlar",
    foreignKeys = [ForeignKey(entity = AracKaydi::class, parentColumns = ["id"], childColumns = ["arac_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("arac_id"), Index("plan_id"), Index("parca_id")]
)
data class Bakim(
    @PrimaryKey(autoGenerate = true) val id: Long,
    @ColumnInfo(name = "arac_id") val aracId: Long,
    val islem: String,       // Yağ değişimi, Buji değişimi ...
    @ColumnInfo(name = "son_tarih") val sonTarih: LocalDate?,
    @ColumnInfo(name = "son_km") val sonKm: Int?,
    @ColumnInfo(name = "plan_id") val planId: Int? = null,     // Kitapçık planından geldiyse
    @ColumnInfo(name = "parca_id") val parcaId: Long? = null,  // Parça ömründen geldiyse
    @ColumnInfo(name = "sanziman_id") val sanzimanId: Int? = null, // Şanzıman yağı değişim aralığından geldiyse
    @ColumnInfo(name = "genel_id") val genelId: Int? = null,       // Genel öneriden geldiyse (GenelBakimlar)
    // Genel kontrollerde: takibin başladığı (ya da son "Değiştirildi" denen) km ve tarih, o zamandan beri kontrol sayısı
    @ColumnInfo(name = "takip_km") val takipKm: Int? = null,
    @ColumnInfo(name = "takip_tarihi") val takipTarihi: LocalDate? = null,
    @ColumnInfo(name = "kontrol_sayisi", defaultValue = "0") val kontrolSayisi: Int = 0
)

// İşlem adından kalemi ve türünü ayırır (kartlarda düğme ve geçmişte durum yazısı için):
//  "Fren balatası kontrolü" -> ("Fren balatası", kontrol = true)
//  "Buji değişimi"          -> ("Buji", kontrol = false)
//  "Hava filtresi"          -> ("Hava filtresi", kontrol = false)  (üretici planları değişimdir)
fun islemiAyir(islem: String): Pair<String, Boolean> = when {
    islem.endsWith(" kontrolü") -> islem.removeSuffix(" kontrolü") to true
    islem.endsWith(" değişimi") -> islem.removeSuffix(" değişimi") to false
    else -> islem to false
}

// Yapılmış bakım: "Tamamlandı" işaretlenince oluşur, aracın Bakım Geçmişi'nde görünür.
@Entity(
    tableName = "gecmis_bakimlar",
    foreignKeys = [ForeignKey(entity = AracKaydi::class, parentColumns = ["id"], childColumns = ["arac_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("arac_id")]
)
data class GecmisBakim(
    @PrimaryKey(autoGenerate = true) val id: Long,
    @ColumnInfo(name = "arac_id") val aracId: Long,
    val islem: String,
    val tarih: LocalDate,
    val km: Int,
    val tutar: Int? = null,     // ₺
    @ColumnInfo(name = "servis_yeri") val servisYeri: String = "",
    @ColumnInfo(name = "notlar") val not: String = ""
)
