plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.ktor)
}

group = "com.solyakov.runion"
version = "1.0.0"
application {
    mainClass = "com.solyakov.runion.ApplicationKt"
}

dependencies {
    api(project(":protocol"))
    implementation(libs.logback)
    implementation(libs.ktor.serverCore)
    implementation(libs.ktor.serverNetty)
    testImplementation(libs.ktor.serverTestHost)
    testImplementation(libs.kotlin.testJunit)
}
