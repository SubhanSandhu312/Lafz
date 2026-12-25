import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.roborazzi)
}

// API keys live only in local.properties, which git ignores.
val secrets = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}
// The first entry of versions.json is the version being built. The website and the release script read the same file.
// Gradle remembers this set-up between builds. Reading through `providers` makes it notice a new version.
// -Pas=1.1 builds today's code as an older version, to see how a phone asks about the update.
@Suppress("UNCHECKED_CAST")
val newest = (groovy.json.JsonSlurper().parseText(providers.fileContents(rootProject.layout.projectDirectory.file("versions.json")).asText.get()) as List<Map<String, Any>>).let { all -> all.find { it["name"] == findProperty("as") } ?: all.first() }
fun secret(name: String, default: String = "") = "\"${secrets.getProperty(name, default).trim()}\""

android {
    namespace = "com.lafz.keyboard"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.lafz.keyboard"
        minSdk = 26
        targetSdk = 36
        versionCode = (newest["code"] as Number).toInt()
        versionName = newest["name"] as String

        val geminiKeys = (1..4).joinToString(",") { secrets.getProperty("GEMINI_KEY_$it", "").trim() }
        buildConfigField("String", "GEMINI_KEYS", "\"$geminiKeys\"")
        buildConfigField("String", "OPENROUTER_API_KEY", secret("OPENROUTER_API_KEY"))
        buildConfigField("String", "OPENROUTER_MODEL", secret("OPENROUTER_MODEL", "openrouter/free"))
        buildConfigField("String", "OPENROUTER_BASE_URL", secret("OPENROUTER_BASE_URL", "https://openrouter.ai/api/v1"))
    }

    buildTypes {
        // Uses the keys from local.properties and needs no server. -Pserver=http://... tries accounts in it.
        debug { buildConfigField("String", "SERVER_URL", "\"${providers.gradleProperty("server").getOrElse("")}\"") }
        // The fast build for daily use. It shares the debug signature, so it installs over the debug build and keeps the data.
        release {
            isMinifyEnabled = true
            // With a server the AI keys stay out of the app: anyone can unpack an APK and read them.
            val server = providers.gradleProperty("server").getOrElse(secrets.getProperty("SERVER_URL", "").trim())
            buildConfigField("String", "SERVER_URL", "\"$server\"")
            // -Pmine keeps them as a fallback, for the maker's own phone only. Never share that APK.
            if (server.isNotEmpty() && !providers.gradleProperty("mine").isPresent) {
                buildConfigField("String", "GEMINI_KEYS", "\"\"")
                buildConfigField("String", "OPENROUTER_API_KEY", "\"\"")
            }
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.maxHeapSize = "1536m"
                it.maxParallelForks = 2
                it.systemProperty("lafz.live", providers.gradleProperty("live").getOrElse(""))
                it.systemProperty("robolectric.graphicsMode", "NATIVE")
            }
        }
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.service)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.lucide)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.androidx.compose.ui.test.junit4)
}
