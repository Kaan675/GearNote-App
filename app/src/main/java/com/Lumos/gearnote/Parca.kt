package com.Lumos.gearnote

import androidx.annotation.ColorRes
import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.LocalDate

// Parçanın türü. Kartın solundaki şeridin rengi türe göre değişir.
enum class ParcaTuru(val etiket: String, @ColorRes val renk: Int) {
    ORIJINAL("Orijinal", R.color.gn_parca_orijinal),
    OEM("OEM", R.color.gn_parca_oem),
    YAN_SANAYI("Yan sanayi", R.color.gn_parca_yan_sanayi),
    PERFORMANS("Performans", R.color.gn_parca_performans);

    companion object {
        fun etiketten(etiket: String): ParcaTuru? = entries.find { it.etiket == etiket }
    }
}

// Araca takılan bir parça. Araç silinince parçaları da silinir.
@Entity(
    tableName = "parcalar",
    foreignKeys = [ForeignKey(entity = AracKaydi::class, parentColumns = ["id"], childColumns = ["arac_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("arac_id")]
)
data class Parca(
    @PrimaryKey(autoGenerate = true) val id: Long,
    @ColumnInfo(name = "arac_id") val aracId: Long,
    val ad: String,                 // Turbo, Amortisör (ön) ...
    val kategori: String,           // PARCA_KATEGORILERI'nden biri
    val tur: ParcaTuru,
    @ColumnInfo(name = "marka_model") val markaModel: String = "",    // Garrett GT2860
    @ColumnInfo(name = "parca_no") val parcaNo: String? = null,       // Parçanın üzerindeki numara, örn. 06H115562
    @ColumnInfo(name = "aracla_geldi") val araclaGeldi: Boolean = false, // Araç alındığında zaten takılıydı
    @ColumnInfo(name = "takilma_tarihi") val takilmaTarihi: LocalDate? = null,
    @ColumnInfo(name = "takildigi_km") val takildigiKm: Int? = null,
    val fiyat: Int? = null,         // ₺, parça + işçilik
    @ColumnInfo(name = "servis_yeri") val servisYeri: String = "",
    @ColumnInfo(name = "omur_km") val omurKm: Int? = null,        // Değişim ömrü: kaç km'de bir
    @ColumnInfo(name = "omur_ay") val omurAy: Int? = null,        // Değişim ömrü: kaç ayda bir
    @ColumnInfo(name = "notlar") val not: String = "",
    @ColumnInfo(name = "sokulme_tarihi") val sokulmeTarihi: LocalDate? = null, // Doluysa parça söküldü
    @ColumnInfo(name = "sokuldugu_km") val sokulduguKm: Int? = null
) {
    val takili: Boolean get() = sokulmeTarihi == null
}

val PARCA_KATEGORILERI = listOf(
    "Motor / Performans",
    "Süspansiyon",
    "Fren",
    "Egzoz",
    "Elektrik",
    "Kaporta / Dış",
    "İç",
    "Diğer"
)

// Parçalar ekranındaki sıra: önce takılı olanlar kategori sırasıyla, sonra sökülenler
fun List<Parca>.ekranSirasi(): List<Parca> =
    sortedWith(compareBy({ !it.takili }, { PARCA_KATEGORILERI.indexOf(it.kategori) }, { it.ad }))
