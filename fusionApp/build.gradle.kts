import java.io.File as Arquivo
import java.util.Properties

plugins {
    id("com.android.application")
    id("com.google.protobuf")
    id("kotlin-parcelize")
}

// ---------------------------------------------------------------------------------------------------------------------------
// CriCri Mods (06/12/2026, Operação 2.0, frente Play Store): três canais, cada um com o seu build. Detalhes em PLAY-STORE.md.
//   stable → Google Play (AAB). br.com.cricribr.mods. NADA de código baixado: sem libunity/bibliotecas da Unity/interop/mods do
//            site e sem autoatualização (política "Device and Network Abuse"). Mods só os que vêm dentro do app.
//   site   → (08/12) o APK do site virou o CriCri Mods BETA: br.com.cricribr.mods (o pacote de sempre do site, por cima do 0.3.7),
//            nome e ícone BETA, canal beta por padrão (cai no estável enquanto /mods/beta/ não existir), login do "V" (link de 1 toque).
//   beta   → br.com.cricribr.mods.beta (pacote separado, ao lado do da loja). Baixa o catálogo assinado de mods e se
//            atualiza pelo campo "app_beta" do catálogo. (08/12) Não é o APK do site: esse é o sabor site.
//   dev    → só para teste. br.com.cricribr.mods.teste (o mesmo app de teste que já existe no celular dele).
// versionCode sai do versionName (0.4.0 → 40000; +cricriBuild para refazer a mesma versão): sempre maior que os 1..11 já no site.
// ---------------------------------------------------------------------------------------------------------------------------
fun codigoDaVersao(nome: String, build: Int): Int {
    val p = nome.substringBefore('-').split('.').map { it.toInt() }
    require(p.size == 3 && p.all { it in 0..99 } && build in 0..99) { "versionName precisa ser X.Y.Z (0-99 cada) e cricriBuild 0-99: $nome/$build" }
    return p[0] * 1_000_000 + p[1] * 10_000 + p[2] * 100 + build
}
val versaoDoApp = (project.findProperty("cricriVersao") as String?) ?: "0.4.0"
val buildDoApp = ((project.findProperty("cricriBuild") as String?) ?: "0").toInt()
// (07/12) o .teste com o login da Play (página da Innersloth), só para provar no celular; sem a opção, o .teste usa o link de 1 toque
val loginPlayNoTeste = (project.findProperty("cricriLoginPlay") as String?) == "true"
// (07/12) a faixa da Play deste build: "teste-fechado" no AAB do teste fechado (Tester Fundador); vazio na produção e fora da Play
val faixaDaPlay = ((project.findProperty("cricriFaixa") as String?) ?: "").also {
    require(it == "" || it == "teste-fechado") { "cricriFaixa: só teste-fechado ou nada (veio $it)" }
}

// (21/12) -PcricriEnsaio=true: o MESMO código da Play num pacote ao lado (…cricrimods.ensaio, "CriCri Mods ENSAIO"), para provar no
// celular sem tirar o app da loja. Só muda o applicationId e o nome na tela. Nunca vai para a Play.
val ensaioDaPlay = (project.findProperty("cricriEnsaio") as String?) == "true"

// Assinatura: -PcricriAssinatura=<arquivo .properties> com storeFile, storePassword, keyAlias, keyPassword (fora do repositório).
// Sem ele, as variáveis de ambiente antigas (KEYSTORE_PATH etc.), como o gerar-apk-final.ps1 já faz.
val assinatura: Properties? = (project.findProperty("cricriAssinatura") as String?)?.let { caminho ->
    Properties().apply { Arquivo(caminho).inputStream().use { load(it) } }
}

dependencies {
    implementation("androidx.core:core:1.19.0")
    implementation("androidx.annotation:annotation:1.10.0")
    implementation("androidx.appcompat:appcompat:1.8.0")
    implementation("androidx.coordinatorlayout:coordinatorlayout:1.3.0")
    // (21/12) Custom Tabs: the login tab warmed up before the tap (tools/AbaDoLogin)
    implementation("androidx.browser:browser:1.8.0")
    implementation("com.google.android.material:material:1.14.0")
    implementation("com.google.protobuf:protobuf-javalite:4.36.1")

    // CriCri Mods: tests that walk the home screen like a person would (Robolectric, on the PC; also save
    // screenshots of each screen to fusionApp/build/telas for a visual check without a phone).
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("androidx.test.ext:junit:1.2.1")
}

android {
    namespace = "dev.allofus.fusioncore"
    compileSdk = 37

    buildFeatures {
        prefab = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                // the PC has little free memory while other builds run
                it.maxHeapSize = "1280m"
                it.systemProperty("robolectric.graphicsMode", "NATIVE")
            }
        }
    }

    defaultConfig {
        minSdk = 24
        targetSdk = 36
        // CriCri Mods: the Play Store package id is permanent once published.
        applicationId = "br.com.cricribr.mods"
        // (06/12) a linha do site no pacote principal (sabor site) continua 0.3.x; stable/beta/dev usam -PcricriVersao (abaixo)
        // (08/12) 0.3.8 = o primeiro CriCri Mods BETA do site (por cima do 0.3.7, versionCode 11)
        versionCode = 12
        versionName = "0.3.8"
        // Google Play forbids downloading executable code at run time (Device and Network Abuse policy), so a Play
        // build never fetches the unstripped libunity and the Unity base libraries. The CriCri chose (08/11/2026) the
        // site only, no Play Store: gerar-apk-final.ps1 builds with -PcricriPermitirDownloads=true (the CriCri
        // Replay needs those pieces: without them the replay opens paused, no Time.set_timeScale).
        buildConfigField("boolean", "ALLOW_RUNTIME_DOWNLOADS", (project.findProperty("cricriPermitirDownloads") ?: "false").toString())
        // The only game this launcher starts.
        buildConfigField("String", "TARGET_PACKAGE", "\"com.innersloth.spacemafia\"")
        // (07/12) Conta.linkLogin: true = abre a página oficial da Innersloth (a Play); false = o link do Google de 1 toque
        buildConfigField("boolean", "LOGIN_PELA_INNERSLOTH", "false")
        // (23/12) login automático: quem já entrou e ligou a volta sozinha renova pelo link direto da mesma conta; false = sempre a página da Innersloth
        buildConfigField("boolean", "RENOVAR_DIRETO", (project.findProperty("cricriRenovarDireto") ?: "true").toString())
        // (07/12) Tester Fundador: só o AAB do teste fechado leva "teste-fechado" (tools/TesterFundador)
        buildConfigField("String", "FAIXA", "\"$faixaDaPlay\"")
        // GPL-3.0: where people get the source of the exact build they have. Must be filled before
        // distributing the app (gerar-apk-final.ps1 refuses to build a release without it).
        buildConfigField("String", "SOURCE_URL", "\"${project.findProperty("cricriSourceUrl") ?: ""}\"")
        // Mods updated from the site without a new APK (ModsRemotos): the signed catalog and the DLLs live here,
        // served as plain files by the CRICRI BR server. https only; "" turns the check off.
        // The CRICRI BR site, for "Conectar conta" (ConectarBr). The test server build passes -PcricriSiteUrl=https://cricribr.com.br:22034
        buildConfigField("String", "SITE_URL", "\"${project.findProperty("cricriSiteUrl") ?: "https://cricribr.com.br"}\"")
        buildConfigField("String", "MODS_URL", "\"${project.findProperty("cricriModsUrl") ?: "https://cricribr.com.br/mods/"}\"")
        ndk {
            abiFilters.add("arm64-v8a")
            // abiFilters.add("armeabi-v7a")
        }
    }

    externalNativeBuild {
        cmake {
            path = File("./src/main/jni/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    signingConfigs {
        create("release") {
            if (assinatura != null) {
                storeFile = file(assinatura.getProperty("storeFile"))
                storePassword = assinatura.getProperty("storePassword")
                keyAlias = assinatura.getProperty("keyAlias")
                keyPassword = assinatura.getProperty("keyPassword")
            } else {
                storeFile = file(System.getenv("KEYSTORE_PATH") ?: "keystore.jks")
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    flavorDimensions += "canal"
    productFlavors {
        // (06/12) site = o APK do site no pacote principal, como era antes dos sabores (linha 0.3.x, catálogo "app", canal trocável,
        // baixa as peças da Unity). É o que gerar-apk-final.ps1, compilar-debug.sh e testar-no-celular.ps1 montam. Some quando a Play
        // assumir o pacote (CANAIS-E-MIGRACAO.md, passo 4).
        create("site") {
            dimension = "canal"
            // (08/12, pedido do CriCri) o APK do site é a versão BETA: "-beta" no nome da versão, nome/ícone BETA (src/site/res e
            // src/iconeBeta/res), canal beta por padrão (src/site/res/values/canal.xml). O login fica o do "V" (LOGIN_PELA_INNERSLOTH false).
            versionNameSuffix = "-beta"
            buildConfigField("String", "CANAL", "\"site\"")
            buildConfigField("boolean", "ALLOW_RUNTIME_DOWNLOADS", (project.findProperty("cricriPermitirDownloads") ?: "true").toString())
            buildConfigField("String", "CAMPO_APP_NO_CATALOGO", "\"app\"")
        }
        create("stable") {
            dimension = "canal"
            // (08/12, decisão do CriCri, "a") na Play o pacote é outro: br.com.cricribr.mods está registrado na conta do Android
            // Developer Console dele (chave do site) e a Play Console é outra conta. O site continua br.com.cricribr.mods.
            applicationId = if (ensaioDaPlay) "br.com.cricribr.cricrimods.ensaio" else "br.com.cricribr.cricrimods"
            versionCode = codigoDaVersao(versaoDoApp, buildDoApp)
            versionName = versaoDoApp
            buildConfigField("String", "CANAL", "\"stable\"")
            // (07/12, decisão do CriCri) na Play o app não monta link do Google: abre accounts.innersloth.com
            buildConfigField("boolean", "LOGIN_PELA_INNERSLOTH", "true")
            // Play: nunca baixa código. Nenhuma propriedade liga isto no stable (cricriPermitirDownloads é ignorada aqui).
            buildConfigField("boolean", "ALLOW_RUNTIME_DOWNLOADS", "false")
            buildConfigField("String", "MODS_URL", "\"\"")
            buildConfigField("String", "CAMPO_APP_NO_CATALOGO", "\"\"")
        }
        create("beta") {
            dimension = "canal"
            applicationIdSuffix = ".beta"
            versionCode = codigoDaVersao(versaoDoApp, buildDoApp)
            versionName = versaoDoApp
            versionNameSuffix = "-beta"
            buildConfigField("String", "CANAL", "\"beta\"")
            buildConfigField("boolean", "ALLOW_RUNTIME_DOWNLOADS", (project.findProperty("cricriPermitirDownloads") ?: "true").toString())
            buildConfigField("String", "CAMPO_APP_NO_CATALOGO", "\"app_beta\"")
        }
        create("dev") {
            dimension = "canal"
            // (06/12) o mesmo pacote do app de TESTE que já existe no celular dele (ao lado do oficial; nunca vai para o site)
            applicationIdSuffix = ".teste"
            versionCode = codigoDaVersao(versaoDoApp, buildDoApp)
            versionName = versaoDoApp
            versionNameSuffix = "-dev"
            buildConfigField("String", "CANAL", "\"dev\"")
            buildConfigField("boolean", "LOGIN_PELA_INNERSLOTH", loginPlayNoTeste.toString())
            // (05/12, Among Us 2026.12.1) sem as peças baixadas o BepInEx não liga mais no jogo novo: o teste baixa como o site.
            buildConfigField("boolean", "ALLOW_RUNTIME_DOWNLOADS", (project.findProperty("cricriPermitirDownloads") ?: "true").toString())
            buildConfigField("String", "CAMPO_APP_NO_CATALOGO", "\"app_teste\"")
        }
    }

    buildTypes {
        debug {
            // O que baixa ou não é do sabor (o stable nunca baixa), não do tipo de build.
        }
        release {
            // (14/12) -PcricriSemAssinatura=true: o AAB/APK sai SEM assinatura (o CriCri assina depois com a chave dele, pelo
            // ASSINAR-AAB-NATAL.cmd / jarsigner). Sem a opção, assina como sempre pelo signingConfig "release".
            signingConfig = if ((project.findProperty("cricriSemAssinatura") as String?) == "true") null else signingConfigs.getByName("release")
            // we don't need minify tbh
            isMinifyEnabled = false
            //noinspection NotShrinkingResources
            isShrinkResources = false
            proguardFiles("proguard-unity.txt", getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
            keepDebugSymbols += listOf("*/armeabi-v7a/*.so", "*/arm64-v8a/*.so")
        }
    }

    // (06/12) o interop da versão atual do Among Us DENTRO do APK (InteropPronto.DoApp): a 1ª abertura não gera nada no celular (gerar
    // chegava a 2,2–3 GB). Só nos builds sem download: o Stable (Play) e o dev de teste. O site e o beta baixam o mesmo pacote assinado.
    // Trocar ao sair versão nova do jogo: node ferramentas/pacote-interop.js montar --do-celular, e os 2 arquivos vão para cá.
    sourceSets {
        getByName("stable").assets.srcDir("src/interopEmbutido/assets")
        getByName("dev").assets.srcDir("src/interopEmbutido/assets")
        // (08/12) o ícone com a etiqueta BETA: no app BETA do site e no sabor beta
        getByName("site").res.srcDir("src/iconeBeta/res")
        getByName("beta").res.srcDir("src/iconeBeta/res")
        // (07/12) login pela página da Innersloth (Conta.pelaPaginaDaInnersloth): os textos do passo a passo, no Stable sempre e no
        // dev só com -PcricriLoginPlay=true (para provar no celular o mesmo jeito da Play)
        getByName("stable").res.srcDir("src/loginPlay/res")
        if (ensaioDaPlay) getByName("stable").res.srcDir("src/ensaio/res")
        if (loginPlayNoTeste) getByName("dev").res.srcDir("src/loginPlay/res")
    }

    lint {
        abortOnError = false
    }
}


protobuf {
    protoc {
        artifact = "com.google.protobuf:protoc:4.35.1"
    }
    generateProtoTasks {
        all().forEach { task ->
            task.builtins {
                create("java") {
                    option("lite")
                }
            }
        }
    }
}