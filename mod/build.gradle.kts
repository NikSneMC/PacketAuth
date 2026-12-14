import groovy.json.JsonOutput
import java.util.Properties

plugins {
    java
}

version = property("mod_version")!!

repositories {
    maven("https://maven.fabricmc.net/")
    mavenCentral()
}

val remappedAdapters by configurations.creating {
    isCanBeConsumed = false
    isTransitive = false
}

val shaded by configurations.creating {
    isCanBeConsumed = false
}

val adapterProjects = rootProject.subprojects.filter { it.file("adapter.properties").isFile }
val adapterPackages = linkedMapOf<String, String>()
for (adapterProject in adapterProjects) {
    val adapter = Properties().apply {
        adapterProject.file("adapter.properties").inputStream().use(::load)
    }
    val packageName = adapter.getProperty("package", "ru.niksne.packetauth.fabric.adapters.${adapterProject.name}")
    for (version in adapter.getProperty("versions").split(',')) {
        check(adapterPackages.put(version, packageName) == null) { "Duplicate Fabric adapter for Minecraft $version" }
    }
}

dependencies {
    shaded(project(":common:protocol"))
    shaded(project(":common:server"))
    for (adapterProject in adapterProjects) {
        remappedAdapters(project(path = adapterProject.path, configuration = "remappedAdapter"))
    }
    compileOnly("net.fabricmc:fabric-loader:${property("loader_version")}")
    compileOnly("net.fabricmc:sponge-mixin:0.15.5+mixin.0.8.7")
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(17)
}

val mixinConfigs = adapterPackages.values.distinct().associateBy { packageName ->
    "PacketAuth.${packageName.removePrefix("ru.niksne.packetauth.")}.mixins.json"
}
val adapterResources = layout.buildDirectory.dir("generated/adapter/resources")
val generateAdapterResources by tasks.registering {
    inputs.properties(adapterPackages)
    outputs.dir(adapterResources)
    doLast {
        val output = adapterResources.get().asFile
        output.deleteRecursively()
        output.mkdirs()
        output.resolve("packetauth-adapters.properties").writeText(
            adapterPackages.entries.joinToString("\n", postfix = "\n") { (version, pkg) -> "$version=$pkg" }
        )
        for ((filename, packageName) in mixinConfigs) {
            output.resolve(filename).writeText(JsonOutput.toJson(mapOf(
                "required" to true,
                "minVersion" to "0.8",
                "package" to "$packageName.client.mixin",
                "plugin" to "ru.niksne.packetauth.fabric.bootstrap.VersionedMixins",
                "compatibilityLevel" to "JAVA_17",
                "injectors" to mapOf("defaultRequire" to 1)
            )))
        }
    }
}

tasks.processResources {
    val metadata = mapOf(
        "version" to project.version,
        "loader_version" to project.property("loader_version"),
        "minecraft_versions" to JsonOutput.toJson(adapterPackages.keys),
        "adapter_mixins" to JsonOutput.toJson(mixinConfigs.keys.map {
            mapOf("config" to it, "environment" to "client")
        })
    )
    inputs.properties(metadata)
    from(generateAdapterResources)
    filesMatching("fabric.mod.json") {
        expand(metadata)
    }
}

tasks.jar {
    archiveBaseName.set("PacketAuth-Fabric")
    duplicatesStrategy = DuplicatesStrategy.FAIL
    dependsOn(remappedAdapters, shaded)
    inputs.files(remappedAdapters, shaded)
    from({ shaded.map(::zipTree) }) {
        duplicatesStrategy = DuplicatesStrategy.EXCLUDE
        exclude("META-INF/MANIFEST.MF", "module-info.class")
    }
    from({ remappedAdapters.map(::zipTree) }) {
        exclude("fabric.mod.json", "PacketAuth.mixins.json", "META-INF/MANIFEST.MF")
    }
}
