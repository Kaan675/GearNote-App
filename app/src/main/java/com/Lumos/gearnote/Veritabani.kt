package com.Lumos.gearnote

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

// GearNote veritabanı (telefonda "gearnote.db" dosyası). Uygulama boyunca tek bir tane açılır.
@Database(
    entities = [
        // Katalog
        Marka::class, Model::class, Kasa::class, Motor::class, Paket::class, Cekis::class, BakimPlani::class,
        // Kullanıcının verileri
        AracKaydi::class, Bakim::class, GecmisBakim::class, Parca::class
    ],
    // 2: paketler tablosu, motorlar.guc_hp, araclarim.paket_id, yaklasan_bakimlar son_km/plan_id/parca_id
    version = 2,
    exportSchema = false
)
@TypeConverters(Donusturuculer::class)
abstract class Veritabani : RoomDatabase() {

    abstract fun katalog(): KatalogIslemleri
    abstract fun araclar(): AracIslemleri
    abstract fun bakimlar(): BakimIslemleri
    abstract fun parcalar(): ParcaIslemleri

    companion object {
        @Volatile private var ornek: Veritabani? = null

        fun getir(context: Context): Veritabani =
            ornek ?: synchronized(this) {
                ornek ?: Room.databaseBuilder(context.applicationContext, Veritabani::class.java, "gearnote.db")
                    // GELİŞTİRME AŞAMASI: tablo yapısı değişince (version artınca) veritabanı sıfırdan kurulur.
                    // Uygulama yayınlanmadan önce kayıtları koruyan Migration'lar yazılacak.
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { ornek = it }
            }
    }
}
