plugins {
    id("runion.kmp.library")
}

kotlin {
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