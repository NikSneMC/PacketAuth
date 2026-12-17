import java.util.Properties
import net.fabricmc.loom.api.LoomGradleExtensionAPI
import net.fabricmc.loom.api.fabricapi.FabricApiExtension

plugins {
    id("net.fabricmc.fabric-loom-remap") apply false
    id("net.fabricmc.fabric-loom") apply false
}

val fabricLoaderVersion = "0.20.1"

extra["fabricLoaderVersion"] = fabricLoaderVersion

val adapterProjects = project(":fabric-adapters").childProjects.values.sortedBy { it.name }
val modProject = project(":mod")
val adapterPackages = linkedMapOf<String, String>()
val adapterMixins = linkedMapOf<String, String>()
val adapterPackagePrefix = "ru.niksne.packetauth.fabric.adapters"
val adaptersByName = adapterProjects.associateBy { it.name }
val adapterSettings =
        adaptersByName.mapValues { (_, adapterProject) ->
            Properties().apply {
                adapterProject.file("adapter.properties").inputStream().use(::load)
            }
        }

data class AdapterSource(val file: File, val owner: String)

val snapshots = mutableMapOf<String, Map<String, AdapterSource>>()

fun sourcesFor(name: String, ancestors: List<String> = emptyList()): Map<String, AdapterSource> {
    snapshots[name]?.let {
        return it
    }
    check(name !in ancestors) {
        "Adapter inheritance cycle: ${(ancestors + name).joinToString(" -> ")}"
    }
    val adapterProject =
            adaptersByName[name]
                    ?: error("Adapter ${ancestors.last()} inherits unknown adapter $name")
    val settings = adapterSettings.getValue(name)
    val sources =
            settings.getProperty("inherits")?.let { parent ->
                sourcesFor(parent, ancestors + name).toMutableMap()
            }
                    ?: mutableMapOf()

    val packagePath = "$adapterPackagePrefix.$name".replace('.', '/')
    val sourceRoot = adapterProject.file("src/main/java/$packagePath")
    val localSources =
            sourceRoot.walkTopDown().filter { it.isFile && it.extension == "java" }.associateBy {
                it.relativeTo(sourceRoot).invariantSeparatorsPath
            }
    for (path in
            settings.getProperty("delete", "")
                    .split(',')
                    .map(String::trim)
                    .filter(String::isNotEmpty)) {
        check(path !in localSources && sources.remove(path) != null) {
            "Adapter $name can only delete an inherited file without a local override: $path"
        }
    }
    for ((path, file) in localSources) {
        sources[path] = AdapterSource(file, name)
    }
    snapshots[name] = sources
    return sources
}

configure(adapterProjects) {
    val adapter = adapterSettings.getValue(name)
    val versions = adapter.getProperty("versions").split(',')

    val obfuscated = adapter.getProperty("obfuscated", "true").toBoolean()

    val minecraftVersion = adapter.getProperty("minecraft", versions.first())
    val usesPayloads = adapter.getProperty("network") == "payload"
    val adapterPackage = "$adapterPackagePrefix.$name"
    for (version in versions) {
        check(adapterPackages.put(version, adapterPackage) == null) {
            "Duplicate Fabric adapter for Minecraft $version"
        }
    }
    val adapterPath = adapterPackage.replace('.', '/')

    pluginManager.apply(
            if (obfuscated) "net.fabricmc.fabric-loom-remap" else "net.fabricmc.fabric-loom"
    )
    logger.lifecycle(
            "$path: obfuscated=$obfuscated, " +
                    "remap=${pluginManager.hasPlugin("net.fabricmc.fabric-loom-remap")}, " +
                    "noRemap=${pluginManager.hasPlugin("net.fabricmc.fabric-loom")}"
    )
    pluginManager.apply("java")

    extensions.configure<LoomGradleExtensionAPI> {
        mixin.useLegacyMixinAp.set(false)
        mods.register("packetauth") {
            sourceSet("main")
            sourceSet("main", modProject.path)
        }
    }

    modProject.pluginManager.withPlugin("java") {
        val modMain = modProject.extensions.getByType<SourceSetContainer>().named("main")
        dependencies.add("runtimeOnly", files(modMain.map { it.output }))
    }

    val fabricApi = extensions.getByType<FabricApiExtension>()

    val modConfiguration = if (obfuscated) "modImplementation" else "implementation"

    dependencies {
        add("implementation", project(":common:server"))
        add("compileOnly", "org.jetbrains:annotations:26.1.0")
        add("minecraft", "com.mojang:minecraft:$minecraftVersion")

        if (obfuscated) {
            add("mappings", "net.fabricmc:yarn:${adapter.getProperty("yarn")}:v2")
        }

        add(modConfiguration, "net.fabricmc:fabric-loader:$fabricLoaderVersion")

        add(
                modConfiguration,
                fabricApi.module("fabric-networking-api-v1", adapter.getProperty("fabricApi"))
        )
    }

    val sources = sourcesFor(name)
    for (side in listOf("client", "server")) {
        val mixinDirectory = "$side/mixin/"
        val mixins =
                sources.keys
                        .filter { it.startsWith(mixinDirectory) }
                        .map {
                            it.removePrefix(mixinDirectory).removeSuffix(".java").replace('/', '.')
                        }
                        .sorted()
        if (mixins.isNotEmpty()) {
            adapterMixins["$adapterPackage.$side.mixin"] = mixins.joinToString(",")
        }
    }

    val inheritedSources = sources.filterValues { it.owner != name }
    if (inheritedSources.isNotEmpty()) {
        val generateSources by
                tasks.registering(Sync::class) {
                    inputs.file("adapter.properties")
                    into(layout.buildDirectory.dir("generated/adapter/java"))
                    includeEmptyDirs = false
                    for ((relativePath, source) in inheritedSources) {
                        val sourcePackage = "$adapterPackagePrefix.${source.owner}"
                        from(source.file) {
                            eachFile { path = "$adapterPath/$relativePath" }
                            filter { line: String -> line.replace(sourcePackage, adapterPackage) }
                        }
                    }
                }
        extensions.getByType<SourceSetContainer>().named("main") { java.srcDir(generateSources) }
    }

    tasks.withType<JavaCompile>().configureEach {
        options.release.set(
                when {
                    !obfuscated -> 25
                    usesPayloads -> 21
                    else -> 17
                }
        )
    }

    val remappedAdapter by
            configurations.creating {
                isCanBeConsumed = true
                isCanBeResolved = false
            }

    artifacts.add(
            remappedAdapter.name,
            tasks.named(if (obfuscated) "remapJar" else "jar", AbstractArchiveTask::class)
    )
}

extra["fabricAdapterPaths"] = adapterProjects.map { it.path }

extra["fabricAdapterPackages"] = adapterPackages.toMap()

extra["fabricAdapterMixins"] = adapterMixins.toMap()
