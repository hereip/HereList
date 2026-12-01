package com.hereip.herelist.network

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import java.net.Inet4Address
import java.net.InetAddress

actual fun createPlatformYouTubeHttpClient(json: Json): HttpClient {
    runCatching { System.setProperty("java.net.preferIPv4Stack", "true") }
    return HttpClient(OkHttp) {
        expectSuccess = false
        install(ContentNegotiation) {
            json(json)
        }
        engine {
            config {
                followRedirects(true)
                followSslRedirects(true)
                retryOnConnectionFailure(true)
                dns { hostname ->
                    val resolved = InetAddress.getAllByName(hostname)
                    val ipv4Only = resolved.filterIsInstance<Inet4Address>()
                    ipv4Only.ifEmpty { resolved.toList() }
                }
            }
        }
    }
}
