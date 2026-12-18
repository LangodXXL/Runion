plugins {
    id("runion.kmp.library")
    alias(libs.plugins.kotlinSerialization)
}

kotlin {
    android {
        namespace = "com.solyakov.runion.core.network"
    }

    sourceSets {
        commonMain.dependencies {
            api(project(":protocol"))
            implementation(project(":app:core:crypto"))
            implementation(libs.ktor.clientWebsockets)
            implementation(libs.sqlite.bundled)
            implementation(libs.kotlinx.coroutinesCore)
            api(libs.ktor.clientCore)
            implementation(libs.ktor.clientContentNegotiation)
            implementation(libs.ktor.serializationJson)
            implementation(libs.ktor.clientLogging)
            implementation(libs.koin.core)

        }

        androidMain.dependencies {
            implementation(libs.ktor.clientOkhttp)
            implementation(libs.koin.android)
        }

        iosMain.dependencies {
            implementation(libs.ktor.clientDarwin)
        }
    }
}
