rootProject.name = "PacketAuth"

pluginManagement {
    repositories {
        maven("https://maven.fabricmc.net/") {
            name = "Fabric"
        }
        mavenCentral()
        gradlePluginPortal()
    }

    val loom_version: String by settings
    plugins {
        id("net.fabricmc.fabric-loom-remap") version loom_version
        id("net.fabricmc.fabric-loom") version loom_version
    }
}

include("common:protocol", "common:server", "plugin", "mod")

file("fabric-adapters").listFiles().orEmpty()
    .filter { it.resolve("adapter.properties").isFile }
    .sortedBy { it.name }
    .forEach { include("fabric-adapters:${it.name}") }
