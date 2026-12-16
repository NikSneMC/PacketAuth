import groovy.json.JsonOutput

plugins {
    java
}

apply(plugin = "net.fabricmc.fabric-loom-companion")

version = property("mod_version")!!
val fabricLoaderVersion: String by rootProject.extra
val fabricAdapterPaths: List<String> by rootProject.extra
val fabricAdapterPackages: Map<String, String> by rootProject.extra
val fabricAdapterMixins: Map<String, String> by rootProject.extra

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

val mixinConfigs = fabricAdapterMixins.keys.associateBy { packageName ->
    "PacketAuth.${packageName.removePrefix("ru.niksne.packetauth.").removeSuffix(".mixin")}.mixins.json"
}
val adapterResources = layout.buildDirectory.dir("generated/adapter/resources")
val generateAdapterResources by tasks.registering {
    inputs.properties(fabricAdapterPackages)
    inputs.property("mixins", fabricAdapterMixins)
    outputs.dir(adapterResources)
    doLast {
        val output = adapterResources.get().asFile
        output.deleteRecursively()
        output.mkdirs()
        output.resolve("packetauth-adapters.properties").writeText(
            fabricAdapterPackages.entries.joinToString("\n", postfix = "\n") { (version, pkg) -> "$version=$pkg" }
        )
        output.resolve("packetauth-mixins.properties").writeText(
            fabricAdapterMixins.entries.joinToString("\n", postfix = "\n") { (pkg, mixins) -> "$pkg=$mixins" }
        )
        for ((filename, packageName) in mixinConfigs) {
            output.resolve(filename).writeText(JsonOutput.toJson(mapOf(
                "required" to true,
                "minVersion" to "0.8",
                "package" to packageName,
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
        "adapter_mixins" to JsonOutput.toJson(mixinConfigs.entries.map { (file, mixinPackage) ->
            mapOf("config" to file, "environment" to if (mixinPackage.endsWith(".client.mixin")) "client" else "server")
        })
    )
    inputs.properties(metadata)
    from(generateAdapterResources)
    from(rootProject.layout.projectDirectory.dir("common/server/src/main/lang")) {
        into("assets/packetauth/lang")
    }
    filesMatching("fabric.mod.json") {
        expand(metadata)
    }
}

tasks.jar {
    archiveBaseName.set("PacketAuth-Fabric")
    from(rootProject.layout.projectDirectory.file("LICENSE")) {
        into("META-INF")
        rename { "LICENSE.packetauth" }
    }
    duplicatesStrategy = DuplicatesStrategy.FAIL
    dependsOn(remappedAdapters, shaded)
    inputs.files(remappedAdapters, shaded)
    from({ shaded.map(::zipTree) }) {
        duplicatesStrategy = DuplicatesStrategy.EXCLUDE
        exclude("META-INF/MANIFEST.MF", "module-info.class", "META-INF/versions/*/module-info.class", "META-INF/services/java.sql.Driver")
    }
    from({ remappedAdapters.map(::zipTree) }) {
        exclude("fabric.mod.json", "PacketAuth.mixins.json", "META-INF/MANIFEST.MF")
    }
}
