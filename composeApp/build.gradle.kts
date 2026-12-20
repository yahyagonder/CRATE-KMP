import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
}

kotlin {
    @OptIn(ExperimentalKotlinGradlePluginApi::class)
    applyDefaultHierarchyTemplate()

    compilerOptions {
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    androidLibrary {
        namespace = "com.inkcreative.crate.shared"
        compileSdk = 37
        minSdk = 28
        androidResources.enable = true
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_11)
        }
    }

    jvm("desktop") {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_11)
        }
    }

    sourceSets {
        val jvmCommon by creating {
            dependsOn(commonMain.get())
        }

        androidMain {
            dependsOn(jvmCommon)
            dependencies {
                implementation(libs.androidx.activity.compose)
                implementation(libs.androidx.core.ktx)
                implementation(libs.kotlinx.coroutines.android)
            }
        }

        val desktopMain by getting {
            dependsOn(jvmCommon)
            dependencies {
                implementation(compose.desktop.currentOs)
                implementation(libs.kotlinx.coroutines.swing)
                implementation(libs.commons.compress)
                implementation(libs.zip4j)
                implementation(libs.junrar)
                implementation(libs.tukaani.xz)
            }
        }

        val desktopTest by getting {
            dependencies {
                implementation(libs.junit)
            }
        }

        commonMain.dependencies {
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
            implementation(libs.compose.ui)
            implementation(libs.compose.components.resources)
            implementation(libs.compose.ui.tooling.preview)
            implementation(libs.jetbrains.lifecycle.viewmodel.compose)
            implementation(libs.jetbrains.lifecycle.runtime.compose)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.haze)
        }
    }
}

compose.resources {
    publicResClass = false
    packageOfResClass = "com.inkcreative.crate.generated.resources"
    generateResClass = always
}

compose.desktop {
    application {
        mainClass = "com.inkcreative.crate.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Exe, TargetFormat.Dmg, TargetFormat.Deb)
            packageName = "CRATE"
            packageVersion = providers.gradleProperty("crate.packageVersion").orElse("1.0.0").get()
            description = "CRATE — Archive Inspector and Packer"
            vendor = "Yahya Gönder"
            modules(
                "java.desktop",
                "java.instrument",
                "java.prefs",
                "jdk.charsets",
                "jdk.unsupported",
            )

            windows {
                iconFile.set(rootProject.file("packaging/icons/crate.ico"))
                menu = true
                menuGroup = "CRATE"
                shortcut = true
                perUserInstall = true
                upgradeUuid = "ace53680-24c0-49c9-b612-c4943c0c193a"
            }

            macOS {
                iconFile.set(rootProject.file("packaging/icons/crate.icns"))
                bundleID = "com.inkcreative.crate"
            }

            linux {
                iconFile.set(rootProject.file("packaging/icons/crate-icon-1024.png"))
            }
        }
    }
}
