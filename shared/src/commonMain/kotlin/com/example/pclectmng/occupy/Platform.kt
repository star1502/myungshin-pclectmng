package com.example.pclectmng.occupy

interface Platform {
    val name: String
}

expect fun getPlatform(): Platform
