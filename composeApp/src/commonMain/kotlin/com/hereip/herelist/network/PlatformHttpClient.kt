package com.hereip.herelist.network

import io.ktor.client.HttpClient
import kotlinx.serialization.json.Json

expect fun createPlatformYouTubeHttpClient(json: Json): HttpClient
