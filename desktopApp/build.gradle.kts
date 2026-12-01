import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.kotlinCompose)
}

kotlin {
    jvmToolchain(17)
}

val desktopTarget = providers.gradleProperty("desktopTarget").orNull

dependencies {
    implementation(project(":composeApp"))
    when (desktopTarget) {
        "linux-x64" -> implementation(compose.desktop.linux_x64)
        "linux-arm64" -> implementation(compose.desktop.linux_arm64)
        else -> implementation(compose.desktop.currentOs)
    }
}

compose.desktop {
    application {
        mainClass = "com.hereip.herelist.desktop.MainKt"
        jvmArgs("-Djava.net.preferIPv4Stack=true")

        buildTypes.release.proguard {
            isEnabled.set(false)
        }

        nativeDistributions {
            val hostOs = System.getProperty("os.name").orEmpty()
            when {
                hostOs.contains("Windows", ignoreCase = true) ->
                    targetFormats(TargetFormat.Exe, TargetFormat.Msi)
                hostOs.contains("Linux", ignoreCase = true) ->
                    targetFormats(TargetFormat.Deb, TargetFormat.AppImage)
                else ->
                    targetFormats(TargetFormat.Dmg)
            }
            packageName = "HereList"
            packageVersion = "1.0.1"
            description = "HereList - YouTube Music Client"
            vendor = "HereIP"
            modules(
                "java.desktop",
                "java.net.http",
                "java.naming",
                "java.sql",
                "jdk.crypto.ec",
                "jdk.unsupported"
            )
            windows {
                iconFile.set(project.file("icons/HereList.ico"))
                menu = true
                shortcut = true
            }
            linux {
                shortcut = true
            }
        }
    }
}
