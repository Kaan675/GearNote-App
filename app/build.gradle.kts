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
        versionCode = 2
        versionName = "1.5"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            optimization {
                enable = false
            }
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
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
}