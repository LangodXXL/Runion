plugins {
    id("runion.kmp.compose")
}

kotlin {
    android {
        namespace = "com.solyakov.runion.core.designsystem"

        androidResources {
            enable = true
        }
    }
}