import java.security.MessageDigest
import java.util.zip.ZipFile

plugins {
    id("com.android.application")
    id("com.google.android.gms.oss-licenses-plugin")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val reianixEnableR8 = providers.gradleProperty("reianixEnableR8")
    .map { it.toBoolean() }
    .getOrElse(true)

// The normal APK/AAB workflow supplies pinned native AARs and license notices.
// Source-only validation can still compile the Media3 fallback without native artifacts.
val experimentalAss = providers.gradleProperty("reianixExperimentalAss")
    .map { it.toBooleanStrict() }
    .getOrElse(false)

// Build both experimental native engines from pinned sources; do not resolve a GPL MPV AAR.
val nativeLicenseAssets = providers.gradleProperty("reianixNativeLicenseAssets").orNull?.let(::file)
val assAarDir = providers.gradleProperty("reianixExperimentalAssAarDir").orNull?.let(::file)
val assAars = if (experimentalAss) {
    requireNotNull(assAarDir) { "Build the pinned libass adapter AARs first." }
    listOf("lib_ass_kt-release.aar", "lib_ass_media-release.aar")
        .map { name -> assAarDir.resolve(name).also { require(it.isFile) { "Missing ASS AAR: $name" } } }
} else emptyList()

// Optional local AAR: only a separately compiled LGPL candidate is accepted.
val mpvAar = providers.gradleProperty("reianixExperimentalMpvAar").orNull?.let(::file)
val experimentalMpv = mpvAar != null
// Both engines share the MPV AAR's libass.so; the adapter no longer embeds it.
require(!experimentalAss || experimentalMpv) { "The ASS adapter requires the matching shared-libass MPV AAR." }
if (mpvAar != null) {
    require(mpvAar.isFile && mpvAar.name.endsWith(".aar")) {
        "Provide a locally built LGPL MPV AAR; the published GPL artifact is not supported."
    }
    val expected = providers.gradleProperty("reianixExperimentalMpvSha256").orNull
    require(expected?.matches(Regex("[0-9a-fA-F]{64}")) == true) { "Specify the audited AAR SHA-256." }
    val digest = MessageDigest.getInstance("SHA-256")
    mpvAar.inputStream().use { input ->
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            digest.update(buffer, 0, count)
        }
    }
    val actual = digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) }
    require(actual.equals(expected, ignoreCase = true)) { "MPV AAR checksum mismatch." }
}

// Both upstream libraries may package libc++_shared.so. Deduplicate only byte-identical
// copies; never silently choose between incompatible versions.
val identicalNativeEntries = mutableSetOf<String>()
val nativeEntryHashes = mutableMapOf<String, String>()
for (aar in assAars + listOfNotNull(mpvAar)) {
    ZipFile(aar).use { archive ->
        archive.entries().asSequence()
            .filter { !it.isDirectory && it.name.startsWith("jni/arm64-v8a/") && it.name.endsWith(".so") }
            .forEach { entry ->
                val hash = archive.getInputStream(entry).use { input ->
                    val digest = MessageDigest.getInstance("SHA-256")
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        digest.update(buffer, 0, count)
                    }
                    digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) }
                }
                val prior = nativeEntryHashes.putIfAbsent(entry.name, hash)
                require(prior == null || prior == hash) { "Conflicting native library: ${entry.name}" }
                if (prior != null) identicalNativeEntries += entry.name.replaceFirst("jni/", "lib/")
            }
    }
}

// Compress standalone APK libraries (as Nova does). Play delivery keeps its
// optimized uncompressed/aligned native payload when explicitly building the AAB.
val compactNativeApk = providers.gradleProperty("reianixCompactNativeApk")
    .map { it.toBooleanStrict() }
    .getOrElse(true)

android {
    packaging {
        jniLibs {
            useLegacyPackaging = compactNativeApk
            pickFirsts += identicalNativeEntries
        }
    }
    sourceSets.getByName("main").java.srcDir(
        if (experimentalMpv) "src/experimentalMpv/kotlin" else "src/standardMpv/kotlin"
    )
    sourceSets.getByName("main").java.srcDir(
        if (experimentalAss) "src/experimentalAss/kotlin" else "src/standardAss/kotlin"
    )
    if (experimentalAss) {
        sourceSets.getByName("main").assets.srcDir("src/experimentalAss/assets")
    }
    if (experimentalAss || experimentalMpv) {
        require(nativeLicenseAssets != null) { "Native playback requires its corresponding license notices." }
    }
    if (nativeLicenseAssets != null) {
        require(nativeLicenseAssets.resolve("licenses/native_player_notices.txt").isFile) {
            "Missing generated native license notices"
        }
        sourceSets.getByName("main").assets.srcDir(nativeLicenseAssets)
    }
    namespace = "com.reianix.reianix_local"
    compileSdk = 36
    // Reuse the NDK already installed by the native source build, so AGP can
    // strip debug symbols from the APK without removing codecs or changing ABI.
    if (experimentalMpv || experimentalAss) {
        ndkVersion = "30.0.16248370"
    }

    // Keep app languages available offline in Play-delivered app bundles.
    bundle {
        language {
            enableSplit = false
        }
    }

    buildFeatures {
        buildConfig = true
        compose = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        // R20: mensagem do assert + stdout no log do CI
        // (sem isso falha de harness e cega).
        unitTests.all {
            it.testLogging {
                events("failed")
                exceptionFormat =
                    org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
                showStandardStreams = true
            }
        }
    }

    defaultConfig {
        applicationId = "com.reianix.app"
        minSdk = if (experimentalMpv) 26 else 24
        buildConfigField("boolean", "EXPERIMENTAL_MPV", experimentalMpv.toString())
        buildConfigField("boolean", "EXPERIMENTAL_NATIVE_NOTICES", (nativeLicenseAssets != null).toString())
        if (experimentalMpv || experimentalAss) {
            ndk { abiFilters += "arm64-v8a" }
        }
        targetSdk = 36
        versionCode = providers.gradleProperty("reianixBuildNumber").orNull?.toIntOrNull()?.takeIf { it >= 2 } ?: 2
        versionName = providers.gradleProperty("reianixBuildVersion").orNull?.takeIf { it.isNotBlank() } ?: "0.2.1"
        val aniListClientId = providers.gradleProperty("anilistClientId")
            .orElse(providers.environmentVariable("REIANIX_ANILIST_CLIENT_ID")).orNull.orEmpty().trim()
        require(aniListClientId.isEmpty() || aniListClientId.matches(Regex("[0-9]+"))) {
            "AniList client ID must be numeric."
        }
        buildConfigField("String", "ANILIST_CLIENT_ID", "\"$aniListClientId\"")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    signingConfigs {
        create("ciRelease") {
            val keystorePath = System.getenv("REIANIX_ANDROID_KEYSTORE_PATH")
            if (!keystorePath.isNullOrBlank()) {
                storeFile = file(keystorePath)
                storePassword = System.getenv("REIANIX_ANDROID_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("REIANIX_ANDROID_KEY_ALIAS")
                keyPassword = System.getenv("REIANIX_ANDROID_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        getByName("release") {
            // Optimize the same release variant in PR previews and official APK/AAB builds.
            isMinifyEnabled = reianixEnableR8
            isShrinkResources = reianixEnableR8
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-native-player.pro")
            // Release APKs must never silently inherit a changing debug key.
            // Only explicitly opted-in PR or manually dispatched branch previews
            // may use debug signing. Official main builds still require their key.
            val githubEvent = System.getenv("GITHUB_EVENT_NAME")
            val githubRef = System.getenv("GITHUB_REF").orEmpty()
            val isPreview = githubEvent == "pull_request" ||
                (githubEvent == "workflow_dispatch" &&
                    githubRef.startsWith("refs/heads/") && githubRef != "refs/heads/main")
            signingConfig = when {
                !System.getenv("REIANIX_ANDROID_KEYSTORE_PATH").isNullOrBlank() ->
                    signingConfigs.getByName("ciRelease")
                System.getenv("REIANIX_ALLOW_DEBUG_RELEASE_FOR_PR") == "true" && isPreview ->
                    signingConfigs.getByName("debug")
                else -> null // Local release without a key remains unsigned, not debug-signed.
            }
            ndk {
                abiFilters += "arm64-v8a"
            }
        }
        // Clone the FINAL release configuration (R8, ABI, assets), then
        // override only the signing needed for an authorized local benchmark.
        // Separate, locally signed performance-test variant. Official release
        // signing and behavior remain unchanged.
        create("benchmark") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            isDebuggable = false
            matchingFallbacks += listOf("release")
        }
        // Modo teste automatizado do Rei: clone do release (R8/ABI/assets
        // iguais ao que se testa) + porta deep link assinada em src/reiTest.
        // Assinatura debug: a Play rejeita e nao atualiza a instalacao da
        // loja. O bundleRelease nao compila src/reiTest: na loja o recurso
        // nao existe. Data de morte curta por rodada de teste.
        create("reiTest") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            isDebuggable = false
            matchingFallbacks += listOf("release")
            buildConfigField("long", "REI_TEST_UNTIL_EPOCH_S", "1799971200L")
        }
    }
}


kotlin { jvmToolchain(17) }

// Robolectric otherwise downloads android-all JARs itself during JUnit execution,
// bypassing Gradle repository selection/caching. On GitHub Actions that can
// fail intermittently and make unrelated tests fail before their bodies run.
// Resolve the SDKs used by our @Config tests (API 28 and 35) through Gradle
// first; no emulator, skipped test, or new workflow is involved.
// Resolve API 28 and 35 independently; one configuration would select only
// one version of the same Maven module and leave the other SDK unavailable.
val robolectricFrameworkJars28 = configurations.create("robolectricFrameworkJars28") {
    isCanBeConsumed = false
    isCanBeResolved = true
}
val robolectricFrameworkJars35 = configurations.create("robolectricFrameworkJars35") {
    isCanBeConsumed = false
    isCanBeResolved = true
}

dependencies {
    add("robolectricFrameworkJars28", "org.robolectric:android-all-instrumented:9-robolectric-4913185-2-i7")
    add("robolectricFrameworkJars35", "org.robolectric:android-all-instrumented:15-robolectric-12650502-i7")
}

val prepareRobolectricFrameworkJars by tasks.registering(Copy::class) {
    from(robolectricFrameworkJars28, robolectricFrameworkJars35)
    into(layout.buildDirectory.dir("robolectric/frameworks"))
}

tasks.withType<org.gradle.api.tasks.testing.Test>().configureEach {
    dependsOn(prepareRobolectricFrameworkJars)
    systemProperty(
        "robolectric.dependency.dir",
        layout.buildDirectory.dir("robolectric/frameworks").get().asFile.absolutePath,
    )
}

    // earlier validation stage 29: dependencies remain unchanged; the cleanup is structural and reuses
    // the existing Compose/Navigation/Lifecycle/Media3 stack without new abstractions.
dependencies {
    // Native AndroidX/Compose dependencies used by the installed application.
    implementation("androidx.activity:activity-ktx:1.13.0")
    // Compose line compatible with the existing compileSdk 36 / AGP 8.9.1 toolchain.
    implementation(platform("androidx.compose:compose-bom:2026.06.00"))
    implementation("androidx.activity:activity-compose:1.13.0")
    val coilVersion = "3.3.0"
    implementation("io.coil-kt.coil3:coil-compose:$coilVersion")
    implementation("io.coil-kt.coil3:coil-network-okhttp:$coilVersion")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    // Runtime do encoder MiniLM SO no reiTest (mistura A/B no A15);
    // release/loja sem runtime e sem modelo (download fora do APK).
    add("reiTestImplementation", "com.microsoft.onnxruntime:onnxruntime-android:1.20.0")
    // Pacote C/B: FuzzyKot (MIT, AAR 36 KB) so no reiTest,
    // atras do toggle Experimentos; release/loja sem DEX
    // novo. kmatch rejeitado: jar 240 KB de tabelas Unicode.
    // exclude stdlib: a lib pede Kotlin 2.3.20 e o projeto
    // compila com 2.2.10; quem manda e o stdlib do projeto.
    "reiTestImplementation"("com.github.terrakok:fuzzykot:1.0.0") {
        exclude(group = "org.jetbrains.kotlin")
    }
    "testImplementation"("com.github.terrakok:fuzzykot:1.0.0") {
        exclude(group = "org.jetbrains.kotlin")
    }
    implementation("androidx.compose.material3:material3")
    // Backdrop-only glass blur for the floating navigation; compatible with Kotlin 2.2.
    implementation("dev.chrisbanes.haze:haze:1.6.10")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.10.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")
    implementation("androidx.navigation:navigation-compose:2.9.8")
    // Opt-in route-tagged frame diagnostics; disabled in normal app usage.
    implementation("androidx.metrics:metrics-performance:1.0.0")
    // Install the packaged ART profile on sideloaded APKs as well as Play installs.
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    debugImplementation(platform("androidx.compose:compose-bom:2026.06.00"))
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    androidTestImplementation(platform("androidx.compose:compose-bom:2026.06.00"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.compose.ui:ui-test")
    androidTestImplementation("androidx.navigation:navigation-testing:2.9.8")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("androidx.documentfile:documentfile:1.0.1")
    implementation("androidx.webkit:webkit:1.14.0")
    implementation("androidx.work:work-runtime-ktx:2.11.1")
    implementation("androidx.media3:media3-exoplayer:1.11.1")
    implementation("androidx.media3:media3-ui:1.11.1")
    implementation("androidx.media3:media3-session:1.11.1")
    if (experimentalMpv) {
        implementation(files(requireNotNull(mpvAar)))
    }
    if (experimentalAss) {
        // Locally built MIT wrappers and native libass, compiled against our Media3.
        // Local AARs have no Maven dependency metadata.
        implementation(files(assAars))
        implementation("androidx.media3:media3-effect:1.11.1")
        implementation("androidx.annotation:annotation:1.9.1")
        implementation("androidx.annotation:annotation-experimental:1.5.1")
        implementation("com.google.guava:guava:33.4.8-android")
    }
    // Cast 22.3.x targets MediaRouter 1.8; Cast 23.x requires 1.9 / Android 37.
    // Keep the supported Android 36 / AGP 8.9.1 build without unsafe downgrades.
    implementation("com.google.android.gms:play-services-cast-framework:22.3.0")
    // The 17.5.x UI pulls Compose Adaptive 1.3 (SDK 37 / AGP 9.1).
    // Keep the compatible classic OSS viewer and generated license resources.
    implementation("com.google.android.gms:play-services-oss-licenses:17.1.0")
    implementation("androidx.mediarouter:mediarouter:1.8.1")
    // NativePlayerActivity uses FragmentActivity for lifecycle and full-screen playback.
    implementation("androidx.fragment:fragment:1.8.9")
    implementation("androidx.appcompat:appcompat:1.7.1")

    testImplementation("junit:junit:4.13.2")
    // Robolectric exercises Android SQLiteDatabase on the JVM; no emulator or instrumentation runner.
    testImplementation("org.robolectric:robolectric:4.14.1")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:core:1.6.1")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.3.0")
}
