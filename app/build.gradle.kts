plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.ksp) // Room'un sorgu kodlarını otomatik üretir
}

android {
    namespace = "com.Lumos.gearnote"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.Lumos.gearnote"
        minSdk = 29
        targetSdk = 37
        versionCode = 5
        versionName = "1.9"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            // R8: kullanılmayan kodu siler, kalanını optimize eder ve sınıf adlarını kısaltır.
            // Google Play, DEX kodu 10 MB'ı aşan uygulamalarda bunu şart koşuyor (GearNote: R8'siz 11,4 MB).
            // Hata raporlarındaki kısaltılmış adlar için build/outputs/mapping/release/mapping.txt Play'e yüklenir.
            optimization {
                enable = true
            }
            // Kodda kullanılmayan resim / layout dosyaları da pakete girmez
            isShrinkResources = true
            // R8'in silmemesi gereken sınıflar (örn. ML Kit'in adıyla aradıkları): app/proguard-rules.pro
            proguardFiles("proguard-rules.pro")
        }
        // R8'li sürümü telefonda denemek için: release ile aynı, ama bilgisayarın debug anahtarıyla imzalı.
        // Play'e gönderilmez (Play'e giden AAB, Generate Signed Bundle ile GearNote.jks ile imzalanır).
        create("deneme") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

// Room veritabanı şemasının (her sürüm için bir JSON) yazılacağı klasör: app/schemas
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.core.ktx)
    implementation(libs.material)
    implementation(libs.androidx.recyclerview)

    // Room (veritabanı) ve ekranlarda arka plan işlemleri için lifecycleScope
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.lifecycle.runtime.ktx)

    // Bakım hatırlatması: günde bir kez arka planda kontrol (internet gerektirmez, telefon yeniden başlasa da sürer)
    implementation(libs.androidx.work.runtime.ktx)
    // ML Kit metin tanıma, modeli uygulamanın içinde (bundled): parça etiketindeki numarayı internetsiz okur.
    // Google Play Hizmetleri'nden model indiren "play-services-mlkit-text-recognition" sürümü kullanılmadı.
    implementation(libs.mlkit.metin.tanima)
    // SQLCipher: telefondaki veritabanı dosyasını AES-256 ile şifreler (VeritabaniSifresi.kt)
    implementation(libs.sqlcipher)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
}