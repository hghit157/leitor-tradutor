plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

android {
    namespace = "com.multifontes.leitor.tradutor"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.multifontes.leitor.tradutor"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"
    }

    // Otaku Translate 1.0.0: só arm64-v8a — o APK universal (~520 MB
    // na base do teste) não baixa no telemóvel do usuário; o Edge 30
    // Pro é arm64-v8a.
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a")
            isUniversalApk = false
        }
    }

    // pickFirst do libc++_shared.so: inofensivo sem OpenCV/libmpv,
    // fica para o caso de uma dependência nativa futura trazer o mesmo
    // ficheiro (na base do teste o mergeDebugNativeLibs falhava sem isto).
    packaging {
        jniLibs {
            pickFirsts += "**/libc++_shared.so"
        }
    }

    // Assinatura FIXA de debug (ver README): a keystore é a mesma do
    // Otaku Life (debug.keystore.b64 no repositório; chave de debug
    // pública, sem identidade real). Sem isto cada build no Actions
    // gerava uma chave nova e a APK não atualizava por cima da anterior.
    // NÃO usar create("debug") — o AGP já cria esse SigningConfig.
    signingConfigs {
        getByName("debug") {
            storeFile = file("../debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debug")
        }
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.10.00")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.navigation:navigation-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")

    // Rota B (pesquisa em research-libraries.md):
    // Coil 2.7.0 — o Coil 3.6.3 foi REMOVIDO no fix do build #22: os
    // AARs do Coil 3 (e o Compose 1.12.0 que ele puxa) exigem
    // compileSdk 37, e esta base usa 35 (ver STATUS.md). O Coil 2.7.0
    // tem minCompileSdk=1 (verificado no AAR real) e a API do
    // AsyncImage usada nas telas é igual nas duas versões. Sem
    // coil-network-okhttp: o Coil 2 já traz o fetcher OkHttp.
    implementation("io.coil-kt:coil-compose:2.7.0")
    // Telephoto 0.19.0 — zoom/pan no leitor (zoomable + ZoomableAsyncImage
    // p/ Coil 2). A variante coil3 foi removida no mesmo fix do build #22.
    implementation("me.saket.telephoto:zoomable:0.19.0")
    implementation("me.saket.telephoto:zoomable-image-coil:0.19.0")
    // Lottie 6.7.1 — animações (loadings, empty states).
    implementation("com.airbnb.android:lottie-compose:6.7.1")
    // DataStore — preferências/ajustes (substituto do SharedPreferences).
    implementation("androidx.datastore:datastore-preferences:1.1.7")

    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("androidx.room:room-runtime:2.7.1")
    implementation("androidx.room:room-ktx:2.7.1")
    ksp("androidx.room:room-compiler:2.7.1")

    // 1.0.0 — sem player nesta v1 (sem anime): sem Media3, sem libmpv.
    // Palette 1.0.0 — cor de destaque da capa (tema pela capa).
    implementation("androidx.palette:palette:1.0.0")
    // ML Kit OCR no aparelho: latim base + japonês, coreano e chinês
    // (o latim cobre o inglês do MangaDex; os outros ficam para
    // extensões futuras).
    implementation("com.google.mlkit:text-recognition:16.0.1")
    implementation("com.google.mlkit:text-recognition-japanese:16.0.1")
    implementation("com.google.mlkit:text-recognition-korean:16.0.1")
    implementation("com.google.mlkit:text-recognition-chinese:16.0.1")
    // ML Kit Translate no aparelho: modelos só via Play Services,
    // não dá para embutir no APK.
    implementation("com.google.mlkit:translate:17.0.3")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
