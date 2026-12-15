rootProject.name = "PacketAuth"

pluginManagement {
    repositories {
        maven("https://maven.fabricmc.net/") {
            name = "Fabric"
        }
        mavenCentral()
        gradlePluginPortal()
    }

    val loomVersion = "1.19-SNAPSHOT"
    plugins {
        id("net.fabricmc.fabric-loom-remap") version loomVersion
        id("net.fabricmc.fabric-loom") version loomVersion
    }
}

include("common:protocol", "common:server", "plugin", "mod")

check(gradle.startParameter.taskNames.none {
    it in listOf("runServer", ":runServer", "fabric-adapters:runServer", ":fabric-adapters:runServer")
}) {
    "Select a Fabric adapter, for example :fabric-adapters:mc26_1:runServer."
}

file("fabric-adapters").listFiles().orEmpty()
    .filter { it.resolve("adapter.properties").isFile }
    .sortedBy { it.name }
    .forEach { include("fabric-adapters:${it.name}") }
