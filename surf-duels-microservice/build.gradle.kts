import dev.slne.surf.microservice.gradle.plugin.rabbit.RabbitModule

plugins {
    id("dev.slne.surf.api.gradle.standalone")
    id("dev.slne.surf.microservice")
}

dependencies {
    api(projects.surfDuelsCore.surfDuelsCoreCommon)
}

surfStandaloneApi {
    withSurfDatabaseR2dbc("2.3.5", "dev.slne.surf.duels.libs.database")
}

surfMicroservice {
    withMicroserviceApi()
    withRabbitModule(RabbitModule.SERVER_API, true)
}
