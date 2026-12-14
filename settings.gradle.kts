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

file("fabric-adapters").listFiles().orEmpty()
    .filter { it.resolve("adapter.properties").isFile }
    .sortedBy { it.name }
    .forEach { include("fabric-adapters:${it.name}") }
