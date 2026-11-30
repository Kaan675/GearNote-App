package com.Lumos.gearnote

import androidx.room.TypeConverter
import java.time.LocalDate

// Veritabanı tarih ve parça türünü doğrudan saklayamaz; bunları sayıya / yazıya çevirir.
class Donusturuculer {

    // Tarih <-> 1970'ten bu yana geçen gün sayısı
    @TypeConverter
    fun tarihtenSayiya(tarih: LocalDate?): Long? = tarih?.toEpochDay()

    @TypeConverter
    fun sayidanTarihe(gun: Long?): LocalDate? = gun?.let { LocalDate.ofEpochDay(it) }

    // Parça türü <-> "OEM", "PERFORMANS" ...
    @TypeConverter
    fun turdenYaziya(tur: ParcaTuru): String = tur.name

    @TypeConverter
    fun yazidanTure(yazi: String): ParcaTuru = ParcaTuru.valueOf(yazi)
}
