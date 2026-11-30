package com.Lumos.gearnote

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

// ================= KATALOG TABLOLARI =================
// Uygulamayla birlikte gelir (assets/katalog.json), kullanıcı değiştirmez.
// id'ler json dosyasında sabit yazılıdır; araclarim tablosu bu id'lerle katalogdaki araca bağlanır.
// Bu yüzden json'daki bir id SONRADAN DEĞİŞTİRİLMEMELİ, yeni kayıtlar yeni id ile eklenmeli.

object AracTipleri {
    const val OTOMOBIL = "OTOMOBIL"
    const val MOTOSIKLET = "MOTOSIKLET"
    const val IKISI = "IKISI" // Hem otomobil hem motosiklet üreten markalar (Honda, BMW, Suzuki ...)
}

@Entity(tableName = "markalar")
data class Marka(
    @PrimaryKey val id: Int,
    val ad: String,
    val tip: String // AracTipleri
)

@Entity(
    tableName = "modeller",
    foreignKeys = [ForeignKey(entity = Marka::class, parentColumns = ["id"], childColumns = ["marka_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("marka_id")]
)
data class Model(
    @PrimaryKey val id: Int,
    @ColumnInfo(name = "marka_id") val markaId: Int,
    val ad: String,
    val tip: String // OTOMOBIL veya MOTOSIKLET
)

// Bir modelin kasası (nesli): aynı kasa yıllarca aynı görünür, aynı teknik bilgilere sahiptir.
// Sadece tam bilgili araçlarda bulunur.
@Entity(
    tableName = "kasalar",
    foreignKeys = [ForeignKey(entity = Model::class, parentColumns = ["id"], childColumns = ["model_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("model_id")]
)
data class Kasa(
    @PrimaryKey val id: Int,
    @ColumnInfo(name = "model_id") val modelId: Int,
    val ad: String,                                                    // "8. nesil (AN120)"
    @ColumnInfo(name = "baslangic_yili") val baslangicYili: Int,
    @ColumnInfo(name = "bitis_yili") val bitisYili: Int?,             // null: hâlâ üretiliyor
    val gorsel: String?,                                               // drawable adı, örn. "hilux_8"
    @ColumnInfo(name = "fren_hidroligi") val frenHidroligi: String?    // "DOT 4"
)

// Donanım paketi (Standart, AMG Line, M Sport ...). Motoru değiştirmez ama lastik/jant ölçüsünü değiştirir.
// Kullanıcı paketini bilmiyorsa detay ekranında kasanın bütün paketlerinin lastikleri gösterilir.
@Entity(
    tableName = "paketler",
    foreignKeys = [ForeignKey(entity = Kasa::class, parentColumns = ["id"], childColumns = ["kasa_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("kasa_id")]
)
data class Paket(
    @PrimaryKey val id: Int,
    @ColumnInfo(name = "kasa_id") val kasaId: Int,
    val ad: String,                                                    // "M Sport"
    @ColumnInfo(name = "lastik_olcusu") val lastikOlcusu: String?,     // "ön 225/40 R19 · arka 255/35 R19"
    @ColumnInfo(name = "lastik_basinci") val lastikBasinci: String?    // "ön 2,4 bar · arka 2,7 bar"
)

// Motor ve motora bağlı teknik bilgiler (yağ, antifriz, şanzıman).
// Elektrikli araçlarda yağ/antifriz boş, batarya dolu olur.
@Entity(
    tableName = "motorlar",
    foreignKeys = [ForeignKey(entity = Kasa::class, parentColumns = ["id"], childColumns = ["kasa_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("kasa_id")]
)
data class Motor(
    @PrimaryKey val id: Int,
    @ColumnInfo(name = "kasa_id") val kasaId: Int,
    val ad: String,                                                    // "320d", "C 43 AMG", "2.4 D-4D"
    @ColumnInfo(name = "hacim_cc") val hacimCc: Int?,
    @ColumnInfo(name = "guc_hp") val gucHp: Int?,
    val yakit: String,                                                 // Benzin, Dizel, Hibrit, Elektrik
    @ColumnInfo(name = "motor_yagi_lt") val motorYagiLt: Double?,
    @ColumnInfo(name = "motor_yagi_tipi") val motorYagiTipi: String?,  // "0W-20"
    @ColumnInfo(name = "antifriz_lt") val antifrizLt: Double?,
    @ColumnInfo(name = "sanziman_yagi") val sanzimanYagi: String?,
    @ColumnInfo(name = "batarya_kwh") val bataryaKwh: Double?          // Sadece elektrikli
)

// Bir kasada hangi çekiş seçenekleri var (Hilux: "4x2 Arkadan İtiş", "4x4")
@Entity(
    tableName = "cekisler",
    foreignKeys = [ForeignKey(entity = Kasa::class, parentColumns = ["id"], childColumns = ["kasa_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("kasa_id")]
)
data class Cekis(
    @PrimaryKey val id: Int,
    @ColumnInfo(name = "kasa_id") val kasaId: Int,
    val ad: String
)

// Kitapçıktaki periyodik bakım: "Yağ değişimi, her 10.000 km veya 12 ayda bir"
// motor_id boşsa kasadaki bütün motorlar için geçerlidir.
@Entity(
    tableName = "bakim_planlari",
    foreignKeys = [ForeignKey(entity = Kasa::class, parentColumns = ["id"], childColumns = ["kasa_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("kasa_id"), Index("motor_id")]
)
data class BakimPlani(
    @PrimaryKey val id: Int,
    @ColumnInfo(name = "kasa_id") val kasaId: Int,
    @ColumnInfo(name = "motor_id") val motorId: Int?,
    val islem: String,
    @ColumnInfo(name = "her_km") val herKm: Int?,
    @ColumnInfo(name = "her_ay") val herAy: Int?
)
