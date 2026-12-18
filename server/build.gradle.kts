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
    implementation(project(":protocol"))
    runtimeOnly(libs.postgresql)
    implementation(libs.ktor.serverWebsockets)
    implementation(libs.ktor.serverStatusPages)
    implementation(libs.rabbitmq)
    implementation(libs.logback)
    implementation(libs.ktor.serverCore)
    implementation(libs.ktor.serverNetty)
    testImplementation(libs.ktor.serverTestHost)
    testImplementation(libs.kotlin.testJunit)
    implementation(libs.ktor.serverContentNegotiation)
    implementation(libs.ktor.serializationJson)
}
