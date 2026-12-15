plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

/**
 * Commit Git du code compilé, inscrit dans l'APK (BuildConfig.GIT_COMMIT) et affiché en mode diagnostic.
 * « -modifié » si des fichiers suivis diffèrent du commit ; « -Pmotorsim.commit=… » force la valeur
 * (export `git archive` sans dossier .git).
 */
fun git(vararg a: String): String? = try {
    val p = ProcessBuilder("git", *a).directory(rootDir).redirectErrorStream(true).start()
    val out = p.inputStream.bufferedReader().readText().trim()
    if (p.waitFor() == 0) out else null
} catch (e: Exception) { null }
val gitCommit: String = (findProperty("motorsim.commit") as String?)
    ?: git("rev-parse", "--short=10", "HEAD")?.let { h -> h + if (git("status", "--porcelain", "--untracked-files=no").isNullOrEmpty()) "" else "-modifié" }
    ?: "inconnu"

android {
    namespace = "fr.motorsim"
    compileSdk = 34

    defaultConfig {
        applicationId = "fr.motorsim"
        minSdk = 26
        targetSdk = 34
        versionCode = 14
        versionName = "0.11.3"
        buildConfigField("String", "GIT_COMMIT", "\"$gitCommit\"")
    }
    buildFeatures { buildConfig = true }

    buildTypes {
        release {
            isMinifyEnabled = false
            // Signé avec la clé debug pour rester installable sans keystore privé.
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    androidResources { noCompress += listOf("wav", "json") }
    testOptions { unitTests.isIncludeAndroidResources = true; unitTests.all { it.maxHeapSize = "2g"; it.systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2"); listOf("motorsim.shots", "motorsim.vw", "motorsim.flapframes", "motorsim.trace", "motorsim.planche", "motorsim.huracanDir").forEach { k -> System.getProperty(k)?.let { v -> it.systemProperty(k, v) } }; System.getProperty("motorsim.jfr")?.let { f -> it.jvmArgs("-XX:StartFlightRecording=filename=$f,settings=profile") }; it.testLogging { showStandardStreams = true } } }
}

dependencies {
    // Aucune dépendance externe dans l'application : Android SDK uniquement.
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
}
