import dev.slne.surf.api.gradle.util.registerRequired

plugins {
    id("dev.slne.surf.api.gradle.paper-plugin")
}

surfPaperPluginApi {
    mainClass("dev.slne.surf.duels.paper.PaperMain")
    bootstrapper("dev.slne.surf.duels.paper.PaperBootstrap")
    generateLibraryLoader(false)
    foliaSupported(false)

    authors.add("Ammo")

    bootstrapDependencies {
        registerRequired("surf-rabbitmq-paper")
    }

    serverDependencies {
        registerRequired("LuckPerms")
        registerRequired("surf-rabbitmq-paper")
        registerRequired("surf-polar-paper-runtime-paper")
        registerRequired("MiniPlaceholders")
        registerRequired("surf-npc-paper")
        registerRequired("surf-core-paper")
    }
}

val surfCoreVersion = "3.0.9"

dependencies {
    api(projects.surfDuelsCore.surfDuelsCoreClient)
    compileOnly("dev.slne.surf.core:surf-core-api-paper:$surfCoreVersion")
    testImplementation("dev.slne.surf.core:surf-core-i18n:$surfCoreVersion")
    testImplementation(kotlin("test"))
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    compileOnly("net.luckperms:api:5.4")
    compileOnly("dev.slne.surf.polarpaper:surf-polar-paper-api:1.3.0")
    compileOnly("io.github.miniplaceholders:miniplaceholders-api:3.2.0")
    compileOnly("dev.slne.surf.npc:surf-npc-api:1.6.11")
}

sourceSets.test {
    runtimeClasspath += sourceSets.main.get().compileClasspath
}

tasks.test {
    useJUnitPlatform()
}
