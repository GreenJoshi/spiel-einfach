import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.hilt)
}

// Zugangsdaten liegen in der gitignorierten local.properties, nie im Quellcode.
val localProps = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
// Der eigene App-Schlüssel, siehe tools/create-key.sh. Ohne ihn bleibt die Fassung für die Familie unsigniert.
val keystoreProps = Properties().apply {
    rootProject.file("keystore.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
fun secret(name: String) = "\"${localProps.getProperty(name, "").trim()}\""

android {
    namespace = "io.github.greenjoshi.spieleinfach"
    compileSdk {
        version = release(36)
    }

    defaultConfig {
        applicationId = "io.github.greenjoshi.spieleinfach"
        minSdk = 26
        targetSdk = 36
        versionCode = 14
        versionName = "0.5.0"
        // Öffentliches Repository, in dem die App nach neuen Versionen sieht.
        buildConfigField("String", "UPDATE_REPOSITORY", "\"GreenJoshi/spiel-einfach\"")
        buildConfigField("String", "BGG_TOKEN", secret("bgg.token"))
        buildConfigField("String", "GAMEUPC_KEY", secret("gameupc.key"))
        javaCompileOptions {
            annotationProcessorOptions {
                arguments["room.schemaLocation"] = "$projectDir/schemas"
            }
        }
    }
    signingConfigs {
        create("family") {
            storeFile = keystoreProps.getProperty("storeFile")?.let { file(it) }
            storePassword = keystoreProps.getProperty("storePassword")
            keyAlias = keystoreProps.getProperty("keyAlias")
            keyPassword = keystoreProps.getProperty("keyPassword")
        }
    }
    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("family").takeIf { it.storeFile != null }
            // Diese Fassung geht an die Familie: Persönliche Zugangsdaten dürfen nie darin stecken.
            buildConfigField("String", "BGG_TOKEN", "\"\"")
            buildConfigField("String", "GAMEUPC_KEY", "\"\"")
        }
    }
    buildFeatures {
        viewBinding = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(libs.appcompat)
    implementation(libs.material)
    implementation(libs.constraintlayout)
    implementation(libs.lifecycle.viewmodel)
    implementation(libs.lifecycle.livedata)
    implementation(libs.navigation.fragment)
    implementation(libs.navigation.ui)
    implementation(libs.recyclerview)
    implementation(libs.room.runtime)
    annotationProcessor(libs.room.compiler)
    implementation(libs.hilt.android)
    annotationProcessor(libs.hilt.compiler)
    implementation(libs.okhttp)
    implementation(libs.gson)
    implementation(libs.glide)
    implementation(libs.code.scanner)
    implementation(libs.work.runtime)
    implementation(libs.zxing)

    testImplementation(libs.junit)
}
