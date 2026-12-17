import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.compose.multiplatform)
}

kotlin {
    jvmToolchain(17)

    // Desktop first. The UI and the rig's logic live in commonMain so Android and iOS
    // (Oboe / AVAudioEngine backends) can be added as targets without moving them.
    jvm("desktop")

    sourceSets {
        commonMain.dependencies {
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
            implementation(libs.compose.ui)
            implementation(libs.kotlinx.coroutines.core)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
        val desktopMain by getting {
            dependencies {
                implementation(compose.desktop.currentOs)
                implementation(libs.kotlinx.coroutines.swing)
                // From the included build: the tonewire engine and its Kotlin binding.
                implementation("io.github.andersonkxiass:tonewire")
            }
        }
    }
}

compose.desktop {
    application {
        mainClass = "app.guitarlink.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Dmg)
            packageName = "Guitar Link"
            packageVersion = "1.0.0"
            macOS {
                bundleID = "app.guitarlink"
                // Without this the system kills the app the moment it opens an input.
                infoPlist {
                    extraKeysRawXml = """
                        <key>NSMicrophoneUsageDescription</key>
                        <string>Guitar Link listens to your guitar through the audio interface so you can play and tune.</string>
                    """.trimIndent()
                }
            }
        }
    }
}
