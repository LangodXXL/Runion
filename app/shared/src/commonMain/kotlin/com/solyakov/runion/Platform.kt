package com.solyakov.runion

interface Platform {
    val name: String
}

expect fun getPlatform(): Platform
