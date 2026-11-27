import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
    alias(libs.plugins.kotlin.serialization)
}

// Versi aplikasi: MSI Windows mewajibkan format MAJOR.MINOR.BUILD (angka, maks 255.255.65535).
val appVersion = "1.0." + (System.getenv("ASETGA_BUILD_NUMBER") ?: "0")

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

room {
    // Skema sama persis dengan aplikasi Android (versi 13) agar file backup bisa dipertukarkan.
    schemaDirectory("$projectDir/schemas")
}

ksp {
    arg("room.generateKotlin", "true")
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
    implementation(compose.components.resources)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.paging)
    implementation(libs.androidx.sqlite.bundled)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.paging.common)

    implementation(libs.kotlinx.coroutines.swing)
    implementation(libs.javax.inject)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.zxing.core)
    implementation(libs.metadata.extractor)
    implementation(libs.pdfbox)
    implementation(libs.jetbrains.lifecycle.viewmodel.compose)
    implementation(libs.jetbrains.lifecycle.runtime.compose)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
}

compose.desktop {
    application {
        mainClass = "id.perusahaan.asetga.MainKt"
        jvmArgs += listOf("-Xmx1g", "-Dfile.encoding=UTF-8", "-Dasetga.version=$appVersion")

        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Exe, TargetFormat.Deb, TargetFormat.Dmg)
            packageName = "AsetGA"
            packageVersion = appVersion
            description = "Aset GA - Sistem Manajemen Aset & Inventaris (Desktop)"
            vendor = "Aset GA"
            copyright = "Aset GA"
            modules("java.sql", "java.naming", "java.instrument", "java.xml", "jdk.unsupported", "java.desktop", "jdk.crypto.ec", "jdk.httpserver")

            windows {
                // UUID tetap agar installer baru memperbarui instalasi lama (data tetap aman).
                upgradeUuid = "6f1d9a8e-4c2b-4e7a-9b1f-3a5d2c7e8b90"
                menuGroup = "Aset GA"
                shortcut = true
                dirChooser = true
                perUserInstall = true
                iconFile.set(project.file("icons/app.ico"))
            }
            linux {
                iconFile.set(project.file("icons/app.png"))
            }
        }

        buildTypes.release.proguard {
            isEnabled.set(false)
        }
    }
}
