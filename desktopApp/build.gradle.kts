import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.kotlinCompose)
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(project(":composeApp"))
    implementation(compose.desktop.currentOs)
}

compose.desktop {
    application {
        mainClass = "com.hereip.herelist.desktop.MainKt"
        jvmArgs("-Djava.net.preferIPv4Stack=true")

        buildTypes.release.proguard {
            isEnabled.set(false)
        }

        nativeDistributions {
            targetFormats(TargetFormat.Exe, TargetFormat.Msi)
            packageName = "HereList"
            packageVersion = "1.0.0"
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
        }
    }
}
