import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)

    implementation(libs.kotlinx.coroutines.core)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.10.2")
    implementation(libs.okhttp)
    implementation(libs.moshi.kotlin)
    implementation("org.json:json:20250107")
    implementation("com.google.zxing:core:3.5.3")

    // Native Windows DPAPI (CryptProtectData / CryptUnprotectData) via JNA
    implementation("net.java.dev.jna:jna:5.16.0")
    implementation("net.java.dev.jna:jna-platform:5.16.0")

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}

compose.desktop {
    application {
        mainClass = "com.example.desktop.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Exe, TargetFormat.Deb, TargetFormat.Rpm, TargetFormat.AppImage)
            packageName = "SkyPulse Weather"
            packageVersion = "1.4.0"
            description = "Privacy-first multi-station consensus weather dashboard for Windows & Linux"
            vendor = "SkyPulse Weather"

            windows {
                menuGroup = "SkyPulse Weather"
                perUserInstall = true
                shortcut = true
                dirChooser = true
                upgradeUuid = "9a6f4c1e-7b2d-4e3a-9c5b-8d1f2e3a4b5c"
                iconFile.set(project.file("src/main/resources/icons/skypulse.ico"))
            }

            linux {
                packageName = "skypulse-weather"
                debMaintainer = "SkyPulse Weather"
                menuGroup = "Utility"
                appCategory = "Utility"
                shortcut = true
                iconFile.set(project.file("src/main/resources/icons/skypulse.png"))
            }
        }
    }
}
