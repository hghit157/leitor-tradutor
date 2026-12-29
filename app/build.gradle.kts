plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

android {
    namespace = "com.multifontes.leitor.tradutor"
    // 1.0.3: OkHttp 5.4.0 (runtime Mihon) exige compileSdk 36 — o
    // build #4 falhou nesta verificação, antes de compilar o código.
    // targetSdk fica 35 e minSdk 26; build-tools 36.0.0. AGP 8.9.2
    // mantido — foi testado até à API 35, por isso o Actions é quem
    // valida se ele aceita o 36; se recusar, o fallback é subir o
    // AGP para 8.10+ (ver STATUS.md).
    compileSdk = 36
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "com.multifontes.leitor.tradutor"
        minSdk = 26
        targetSdk = 35
        versionCode = 9
        versionName = "1.0.8"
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
        // Build #7 falhou no empacotamento: o ficheiro
        // META-INF/versions/9/OSGI-INF/MANIFEST.MF vem duplicado —
        // um do okhttp-brotli 5.4.0 e outro do jspecify 1.0.0 — e o
        // Gradle não aceita o duplicado. Excluir é seguro: é só
        // metadado OSGi, nada que o app use em runtime.
        resources {
            excludes += "META-INF/versions/9/OSGI-INF/MANIFEST.MF"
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
    // compileSdk 37, e esta base usa 36 (ver STATUS.md). O Coil 2.7.0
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

    implementation("com.squareup.okhttp3:okhttp:5.4.0")
    // 1.0.2 — runtime Mihon/Komikku: a versão exata contra a qual o
    // keiyoushi compila as extensões (ver libs.versions.toml do
    // extensions-source). O Coil 2.7.0 pedia 4.12.0 — o Gradle
    // resolve tudo para 5.4.0; o Coil 2 usa só APIs estáveis do
    // OkHttp (Call.Factory/Request/Response), presentes na 5.x.
    // okhttp-brotli + okhttp-zstd: o KeiSource exige-os no cliente
    // (CompressionInterceptor com Gzip/Deflate/Brotli/Zstd) e o
    // cache de filtros usa com.squareup.zstd.okio.
    implementation("com.squareup.okhttp3:okhttp-brotli:5.4.0")
    implementation("com.squareup.okhttp3:okhttp-zstd:5.4.0")
    // Jsoup 1.18.3: as fontes Mihon fazem parse de HTML com ele.
    implementation("org.jsoup:jsoup:1.18.3")
    // Injekt (fork null2264, via JitPack — ver settings.gradle.kts):
    // a mesma versão contra a qual o keiyoushi compila as extensões.
    // O dex lê Application/Json/NetworkHelper por Injekt.get().
    implementation("com.github.null2264.injekt:injekt-core:4135455a2a")
    // androidx.preference: a ConfigurableSource recebe um
    // PreferenceScreen; a tela de configurações da fonte ainda não
    // existe (1.0.2 usa os valores por omissão), mas a interface
    // precisa da classe no classpath e no runtime.
    implementation("androidx.preference:preference:1.2.1")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.11.0")
    // 1.0.6 — libs que o host TEM de fornecer às extensões Mihon
    // (igual ao Mihon: ver o registo em STATUS.md, secção 1.0.6).
    // As extensões compilam contra elas com compileOnly — não vêm
    // no dex delas — e o ChildFirstClassLoader delega os pacotes ao
    // pai. Sem isto, a fonte rebenta com NoClassDefFoundError ao
    // primeiro uso (foi o OkioStreamsKt do Comikey na 1.0.5).
    // json-okio 1.11.0: decodeFromBufferedSource/encodeToBufferedSink
    // (o artefacto json normal NÃO traz o pacote .okio — a partir
    // da 1.8.0 ele vive neste artefacto separado).
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json-okio:1.11.0")
    // protobuf 1.11.0: o Mihon expõe-no às extensões; nenhuma das
    // 7 extensões varridas na 1.0.6 o referencia, mas fica por
    // prevenção, igual ao Mihon (custa ~115 KB).
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-protobuf:1.11.0")
    // RxJava 1.3.8 (pacote rx.*): o Mihon expõe-no às extensões;
    // nenhuma das 7 extensões varridas o referencia (a lib 1.6 é
    // suspend-first), mas fica por prevenção, igual ao Mihon.
    implementation("io.reactivex:rxjava:1.3.8")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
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
    // ML Kit Language Identification no aparelho (1.0.7): deteta o
    // idioma da página sozinho (en, ja, ko, zh, pt...) para a
    // tradução automática. Modelo bundled dentro do AAR (~315 KB) —
    // funciona sem internet, sem download.
    implementation("com.google.mlkit:language-id:17.0.6")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
