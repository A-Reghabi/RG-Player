import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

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
            resources.srcDir(layout.buildDirectory.dir("generated/oauth-resources"))
            dependencies {
                implementation(project(":shared"))
                implementation(compose.desktop.currentOs)
                implementation(compose.material3)
                implementation(compose.materialIconsExtended)
                implementation(libs.kotlinx.coroutines.swing)
            }
        }
        val desktopTest by getting {
            dependencies {
                implementation(libs.kotlin.test)
                implementation(libs.junit)
            }
        }
    }
}

val generateDesktopOAuthResources by tasks.registering {
    val outDir = layout.buildDirectory.dir("generated/oauth-resources")
    val clientId = System.getenv("GDRIVE_DESKTOP_CLIENT_ID") ?: ""
    val clientSecret = System.getenv("GDRIVE_DESKTOP_CLIENT_SECRET") ?: ""
    inputs.property("clientId", clientId)
    inputs.property("clientSecret", clientSecret)
    outputs.dir(outDir)
    doLast {
        val dir = outDir.get().asFile
        dir.mkdirs()
        val props = Properties().apply {
            setProperty("gdrive.client.id", clientId.trim())
            setProperty("gdrive.client.secret", clientSecret.trim())
        }
        dir.resolve("rgplayer_oauth.properties").outputStream().use { props.store(it, "Build-time OAuth defaults") }
    }
}

tasks.named("desktopProcessResources") {
    dependsOn(generateDesktopOAuthResources)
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
                ?: "1.4.0")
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
                iconFile.set(project.file("src/desktopMain/resources/rg_player_logo.icns"))
            }
        }
    }
}
