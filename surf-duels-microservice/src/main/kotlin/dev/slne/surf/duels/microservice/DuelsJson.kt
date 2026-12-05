package dev.slne.surf.duels.microservice

import kotlinx.serialization.json.Json

val duelsJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}
