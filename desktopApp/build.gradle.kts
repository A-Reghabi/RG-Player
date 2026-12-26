import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    jvm("desktop") {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    sourceSets {
        val desktopMain by getting {
            dependencies {
                implementation(project(":shared"))
                implementation(compose.desktop.currentOs)
                implementation(compose.material3)
                implementation(compose.materialIconsExtended)
                implementation(libs.kotlinx.coroutines.swing)
            }
        }
    }
}

compose.desktop {
    application {
        mainClass = "com.rgplayer.desktop.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Exe)
            packageName = "RG Player"
            packageVersion = (System.getenv("RGPLAYER_VERSION_NAME")
                ?.removePrefix("v")
                ?.takeIf { Regex("""^\d+\.\d+\.\d+$""").matches(it) }
                ?: "1.0.0")
            description = "RG Player — Local-first modern dark-studio Music Player"
            vendor = "RG Player"
            includeAllModules = true

            windows {
                menuGroup = "RG Player"
                shortcut = true
                dirChooser = true
                upgradeUuid = "c4a7e291-5d84-4b3e-8f2a-91d6e5c3b804"
                iconFile.set(project.file("src/desktopMain/resources/rg_player_logo.ico"))
            }

            macOS {
                bundleID = "com.rgplayer.desktop"
            }
        }
    }
}
