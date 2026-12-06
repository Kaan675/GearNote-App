package com.Lumos.gearnote

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

// GearNote veritabanı (telefonda "gearnote.db" dosyası). Uygulama boyunca tek bir tane açılır.
@Database(
    entities = [
        // Katalog
        Marka::class, Model::class, Kasa::class, Motor::class, Sanziman::class, Paket::class, Cekis::class,
        BakimPlani::class,
        // Kullanıcının verileri
        AracKaydi::class, Bakim::class, GecmisBakim::class, Parca::class, Kitapcik::class
    ],
    // 2: paketler tablosu, motorlar.guc_hp, araclarim.paket_id, yaklasan_bakimlar son_km/plan_id/parca_id
    // 3: markalar.rozet_adi
    // 4: sanzimanlar tablosu, motorlar.sanziman_yagi kaldırıldı, araclarim.sanziman_tipi, yaklasan_bakimlar.sanziman_id
    // 5: kasalar.bijon_duzeni / merkez_delik_mm / fabrika_janti (ANKUSI jant bilgisi)
    // 6: yaklasan_bakimlar.genel_id (genel öneri bakımları)
    // 7: yaklasan_bakimlar.takip_km / takip_tarihi / kontrol_sayisi (genel kontrol takibi)
    // 8: kitapciklar tablosu (kullanıcının eklediği servis kitapçıkları)
    version = 8,
    // Her sürümün tablo yapısı app/schemas/ klasörüne JSON olarak yazılır (Git'e eklenmeli);
    // böylece migration'lar önceki sürümün şemasıyla karşılaştırılıp test edilebilir.
    exportSchema = true
)
@TypeConverters(Donusturuculer::class)
abstract class Veritabani : RoomDatabase() {

    abstract fun katalog(): KatalogIslemleri
    abstract fun araclar(): AracIslemleri
    abstract fun bakimlar(): BakimIslemleri
    abstract fun parcalar(): ParcaIslemleri
    abstract fun kitapciklar(): KitapcikIslemleri

    companion object {
        @Volatile private var ornek: Veritabani? = null

        // 2 -> 3: markalara rozet_adi sütunu. Kullanıcının araçları, bakımları, parçaları silinmez.
        private val GOC_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE markalar ADD COLUMN rozet_adi INTEGER NOT NULL DEFAULT 0")
            }
        }

        // 3 -> 4: şanzıman. Kullanıcının araçları, bakımları, parçaları silinmez.
        // motorlar ve sanzimanlar katalog tablosu olduğu için baştan kurulur; içleri katalog.json'dan
        // (surum 4) bir sonraki açılışta yeniden yüklenir.
        private val GOC_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // motorlar: sanziman_yagi sütunu çıkarıldı
                db.execSQL("DROP TABLE IF EXISTS `motorlar`")
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `motorlar` (
                        `id` INTEGER NOT NULL, `kasa_id` INTEGER NOT NULL, `ad` TEXT NOT NULL,
                        `hacim_cc` INTEGER, `guc_hp` INTEGER, `yakit` TEXT NOT NULL,
                        `motor_yagi_lt` REAL, `motor_yagi_tipi` TEXT, `antifriz_lt` REAL, `batarya_kwh` REAL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`kasa_id`) REFERENCES `kasalar`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_motorlar_kasa_id` ON `motorlar` (`kasa_id`)")

                // sanzimanlar: yeni tablo
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `sanzimanlar` (
                        `id` INTEGER NOT NULL, `kasa_id` INTEGER NOT NULL, `motor_id` INTEGER,
                        `tip` TEXT NOT NULL, `ad` TEXT NOT NULL, `baslangic_yili` INTEGER, `bitis_yili` INTEGER,
                        `yag_tipi` TEXT, `yag_lt` REAL, `degisim_km` INTEGER, `degisim_ay` INTEGER,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`kasa_id`) REFERENCES `kasalar`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_sanzimanlar_kasa_id` ON `sanzimanlar` (`kasa_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_sanzimanlar_motor_id` ON `sanzimanlar` (`motor_id`)")

                // Kullanıcı tabloları: yeni sütunlar (eski kayıtlarda boş)
                db.execSQL("ALTER TABLE araclarim ADD COLUMN sanziman_tipi TEXT")
                db.execSQL("ALTER TABLE yaklasan_bakimlar ADD COLUMN sanziman_id INTEGER")

                // Kataloğun yeniden yüklenmesini garanti et (motorlar boşaldı)
                db.execSQL("DELETE FROM markalar")
            }
        }

        // 4 -> 5: kasalara jant bilgisi sütunları. Kullanıcının verileri silinmez; değerler katalog.json'dan
        // (surum 6) bir sonraki açılışta yüklenir.
        private val GOC_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE kasalar ADD COLUMN bijon_duzeni TEXT")
                db.execSQL("ALTER TABLE kasalar ADD COLUMN merkez_delik_mm REAL")
                db.execSQL("ALTER TABLE kasalar ADD COLUMN fabrika_janti TEXT")
            }
        }

        // 5 -> 6: genel öneri bakımlarını tanımak için sütun. Kullanıcının verileri silinmez.
        private val GOC_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE yaklasan_bakimlar ADD COLUMN genel_id INTEGER")
            }
        }

        // 6 -> 7: genel kontrol takibi. Kullanıcının verileri silinmez.
        private val GOC_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE yaklasan_bakimlar ADD COLUMN takip_km INTEGER")
                db.execSQL("ALTER TABLE yaklasan_bakimlar ADD COLUMN takip_tarihi INTEGER")
                db.execSQL("ALTER TABLE yaklasan_bakimlar ADD COLUMN kontrol_sayisi INTEGER NOT NULL DEFAULT 0")
            }
        }

        // 7 -> 8: kullanıcının kitapçıkları için yeni tablo. Mevcut veriler silinmez.
        private val GOC_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `kitapciklar` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `arac_id` INTEGER, `ad` TEXT NOT NULL,
                        `dosya_adi` TEXT NOT NULL, `tur` TEXT NOT NULL, `eklenme_tarihi` INTEGER NOT NULL,
                        FOREIGN KEY(`arac_id`) REFERENCES `araclarim`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL)
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_kitapciklar_arac_id` ON `kitapciklar` (`arac_id`)")
            }
        }

        fun getir(context: Context): Veritabani =
            ornek ?: synchronized(this) {
                ornek ?: Room.databaseBuilder(context.applicationContext, Veritabani::class.java, "gearnote.db")
                    // Kayıtları koruyarak tablo yapısını günceller
                    .addMigrations(GOC_2_3, GOC_3_4, GOC_4_5, GOC_5_6, GOC_6_7, GOC_7_8)
                    .build()
                    .also { ornek = it }
            }
    }
}
