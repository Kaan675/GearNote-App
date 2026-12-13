package com.Lumos.gearnote

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.LocalDate

// ================= KULLANICININ ARAÇLARI =================
// Garajdaki her araç bir satır. Marka/model adı burada yazmaz; model_id ile katalogdan bulunur.
//
// Üç durum:
//  1. Tam bilgili araç (örn. Hilux 2019): model_id + kasa_id + motor_id dolu
//  2. Sadece adı olan araç (örn. Fiat Doblo): model_id dolu, kasa_id/motor_id boş, motor elle_motor'da
//  3. Listede olmayan araç: model_id boş, marka/model elle_marka / elle_model'de
//
// Katalog json'dan yeniden yüklenebildiği için katalog tablolarına ForeignKey bağlanmadı
// (yükleme sırasında kullanıcının araçları silinmesin diye).
@Entity(
    tableName = "araclarim",
    indices = [Index("model_id"), Index("kasa_id"), Index("motor_id")]
)
data class AracKaydi(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "model_id") val modelId: Int?,
    @ColumnInfo(name = "elle_marka") val elleMarka: String?,
    @ColumnInfo(name = "elle_model") val elleModel: String?,
    @ColumnInfo(name = "elle_tip") val elleTip: String?,      // Listede yoksa: OTOMOBIL / MOTOSIKLET
    val yil: Int,
    val km: Int,
    @ColumnInfo(name = "kasa_id") val kasaId: Int?,
    @ColumnInfo(name = "motor_id") val motorId: Int?,
    @ColumnInfo(name = "elle_motor") val elleMotor: String?,  // Motor katalogda yoksa, örn. "1.6 Multijet"
    @ColumnInfo(name = "paket_id") val paketId: Int?,         // Boşsa kullanıcı paketini bilmiyor
    val cekis: String,
    @ColumnInfo(name = "sanziman_tipi") val sanzimanTipi: String?, // SanzimanTipleri; boşsa bilinmiyor (eski kayıtlar)
    // Km'nin en son girildiği gün. Haftalık "Km'nizi güncelleyin" hatırlatması buna bakar.
    @ColumnInfo(name = "km_tarihi") val kmTarihi: LocalDate? = null
)
// Not: motor_id ve elle_motor ikisi de boşsa kullanıcı motoru "Bilmiyorum" olarak seçmiştir.

// Ekranlarda gösterilecek hali: aracın kaydı + katalogdan gelen marka/model adları ve tipi.
// AracIslemleri.bilgileriyle(...) sorgusu doldurur.
data class AracBilgisi(
    val id: Long,
    @ColumnInfo(name = "marka_adi") val markaAdi: String,
    @ColumnInfo(name = "model_adi") val modelAdi: String,
    val tip: String,
    val yil: Int,
    val km: Int,
    @ColumnInfo(name = "kasa_id") val kasaId: Int?,
    @ColumnInfo(name = "motor_id") val motorId: Int?,
    @ColumnInfo(name = "motor_adi") val motorAdi: String,     // Boşsa motor bilinmiyor
    @ColumnInfo(name = "paket_id") val paketId: Int?,
    val cekis: String,
    @ColumnInfo(name = "rozet_adi") val rozetAdi: Boolean,               // Markası rozetle adlandırılıyor mu (BMW, Mercedes)
    @ColumnInfo(name = "katalog_motor_adi") val katalogMotorAdi: String?, // Katalogdan seçilen motorun adı ("330d")
    @ColumnInfo(name = "sanziman_tipi") val sanzimanTipi: String?,
    @ColumnInfo(name = "km_tarihi") val kmTarihi: LocalDate?
) {
    // Ekranlarda görünen ad:
    //  - Rozetle adlandırılan markada motor biliniyorsa: "BMW 330d", "Mercedes-Benz C 200"
    //  - Diğer durumlarda: "Toyota Hilux", "BMW 3 Serisi" (motor bilinmiyorsa), "BMW M3"
    val gorunenAd: String
        get() = if (rozetAdi && katalogMotorAdi != null && !HACIM_ADI.containsMatchIn(katalogMotorAdi))
            "$markaAdi $katalogMotorAdi" else "$markaAdi $modelAdi"

    private companion object {
        // Rozet değil hacim olan motor adları ("2.0", "3.0 Turbo"): "BMW 2.0" yerine "BMW 3 Serisi" yazılır
        val HACIM_ADI = Regex("^\\d\\.\\d")
    }
}
