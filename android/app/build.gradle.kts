plugins { id("com.android.application") }
android {
    namespace = "app.otponly"
    compileSdk = 36
    defaultConfig {
        applicationId = "app.otponly"
        minSdk = 26
        targetSdk = 36
        versionCode = 12
        versionName = "0.1.11"
    }
    // Persistent signing key in ../signing (gitignored). Never use the
    // volatile ~/.android/debug.keystore: a changed key breaks upgrades.
    val signingDir = file("../signing")
    val pwFile = File(signingDir, "password.txt")
    signingConfigs {
        create("release") {
            storeFile = File(signingDir, "keystore.jks")
            if (pwFile.exists()) {
                storePassword = pwFile.readText().trim()
                keyAlias = "otponly"
                keyPassword = pwFile.readText().trim()
            }
        }
    }
    buildTypes {
        release { isMinifyEnabled = false; signingConfig = signingConfigs.getByName("release") }
        debug { signingConfig = signingConfigs.getByName("release") }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}
