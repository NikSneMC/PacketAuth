import groovy.json.JsonOutput

plugins {
    java
}

version = property("mod_version")!!
val fabricLoaderVersion: String by rootProject.extra
val fabricAdapterPaths: List<String> by rootProject.extra
val fabricAdapterPackages: Map<String, String> by rootProject.extra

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

dependencies {
    shaded(project(":common:protocol"))
    shaded(project(":common:server"))
    for (adapterPath in fabricAdapterPaths) {
        remappedAdapters(project(path = adapterPath, configuration = "remappedAdapter"))
    }
    compileOnly("net.fabricmc:fabric-loader:$fabricLoaderVersion")
    compileOnly("net.fabricmc:sponge-mixin:0.15.5+mixin.0.8.7")
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(17)
}

val mixinConfigs = fabricAdapterPackages.values.distinct().associateBy { packageName ->
    "PacketAuth.${packageName.removePrefix("ru.niksne.packetauth.")}.mixins.json"
}
val adapterResources = layout.buildDirectory.dir("generated/adapter/resources")
val generateAdapterResources by tasks.registering {
    inputs.properties(fabricAdapterPackages)
    outputs.dir(adapterResources)
    doLast {
        val output = adapterResources.get().asFile
        output.deleteRecursively()
        output.mkdirs()
        output.resolve("packetauth-adapters.properties").writeText(
            fabricAdapterPackages.entries.joinToString("\n", postfix = "\n") { (version, pkg) -> "$version=$pkg" }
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
        "loader_version" to fabricLoaderVersion,
        "minecraft_versions" to JsonOutput.toJson(fabricAdapterPackages.keys),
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
