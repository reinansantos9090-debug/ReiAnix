pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
    resolutionStrategy {
        eachPlugin {
            if (requested.id.id == "com.google.android.gms.oss-licenses-plugin") {
                useModule("com.google.android.gms:oss-licenses-plugin:0.13.0")
            }
        }
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        // The Google-hosted Maven Central mirror also serves test dependencies
        // such as JUnit and ASM, which can hit HTTP 429 on GitHub Actions.
        maven {
            name = "GoogleHostedMavenCentralMirror"
            url = uri("https://maven-central.storage-download.googleapis.com/maven2/")
        }
        mavenCentral()
    }
}
rootProject.name = "ReiAnixNative"
include(":app")
// The experimental build disables the benchmark/release variants of :app.
// The existing benchmark project is still included in every normal build.
if (providers.gradleProperty("reianixExperimentalAss").orNull != "true" &&
    !providers.gradleProperty("reianixExperimentalMpvAar").isPresent) {
    include(":macrobenchmark")
}
