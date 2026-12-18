plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "eu.kanade.tachiyomi.extension.tr.hentaiturk"
    compileSdk = 35

    defaultConfig {
        applicationId = "eu.kanade.tachiyomi.extension.tr.hentaiturk"
        minSdk = 26
        targetSdk = 34
        versionCode = 2
        versionName = "1.4.2"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget = "11"
    }
}

dependencies {
    // Uygulamanın kendisinde zaten var; sadece derleme için gerekli (stub).
    compileOnly("com.github.tachiyomiorg:extensions-lib:1.4")
    compileOnly("org.jsoup:jsoup:1.15.1")
    compileOnly("com.squareup.okhttp3:okhttp:4.12.0")
}
