package com.example.campusregistration.data

object ApiConfig {
    // Hosted HTTPS subdomain exposing the PHP + MySQL API
    const val BASE_URL = "https://prominority-ronny-contrasty.ngrok-free.dev/campus_print_api"

    fun endpoint(path: String): String = "$BASE_URL/$path"
}
