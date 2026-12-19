import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val versionProps = Properties().apply {
    val f = rootProject.file("version.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
val vName: String = (project.findProperty("appVersionName") as String?)
    ?: versionProps.getProperty("versionName", "1.0.0")
val vCode: Int = ((project.findProperty("appVersionCode") as String?)
    ?: versionProps.getProperty("versionCode", "1")).toInt()

android {
    namespace = "com.pagewise.reader"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.irisreader.app"
        minSdk = 26
        targetSdk = 35
        versionCode = vCode
        versionName = vName
    }

    // One stable key so every new build installs as an update over the old one.
    signingConfigs {
        create("ci") {
            val ks = rootProject.file("ci/pagewise-ci.jks")
            if (ks.exists()) {
                // CI passes empty strings when a secret isn't set, so treat blank as "use the default".
                fun env(n: String, d: String) = System.getenv(n)?.takeIf { it.isNotBlank() } ?: d
                storeFile = ks
                storeType = "pkcs12"
                storePassword = env("KEYSTORE_PASSWORD", "pagewise-ci")
                keyAlias = env("KEY_ALIAS", "pagewise")
                keyPassword = env("KEY_PASSWORD", "pagewise-ci")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("ci")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        debug {
            signingConfig = signingConfigs.getByName("ci")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }

    packaging {
        resources.excludes += setOf(
            "META-INF/DEPENDENCIES", "META-INF/LICENSE*", "META-INF/NOTICE*",
            "META-INF/AL2.0", "META-INF/LGPL2.1", "META-INF/INDEX.LIST"
        )
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.documentfile:documentfile:1.0.1")
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    // Text positions for long-press word lookup in PDFs (rendering itself uses Android's PdfRenderer).
    implementation("com.tom-roush:pdfbox-android:2.0.27.0")
    // Only used for MDX/MDD files that use LZO compression.
    implementation("org.anarres.lzo:lzo-core:1.0.6")
}
