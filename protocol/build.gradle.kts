plugins {
    id("runion.kmp.library")
    alias(libs.plugins.kotlinSerialization)
}

kotlin {

    sourceSets {

        commonMain.dependencies {
            implementation(libs.kotlinx.serializationCore)
        }
    }
    jvm()

    android {
        namespace = "com.solyakov.runion.protocol"

        androidResources {
            enable = true
        }

        withHostTest {
            isIncludeAndroidResources = true
        }
    }
}