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
    @ColumnInfo(name = "parca_id") val parcaId: Long? = null   // Parça ömründen geldiyse
)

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
