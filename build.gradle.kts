import net.fabricmc.loom.api.LoomGradleExtensionAPI
import net.fabricmc.loom.api.fabricapi.FabricApiExtension
import java.util.Properties

plugins {
    id("net.fabricmc.fabric-loom-remap") apply false
    id("net.fabricmc.fabric-loom") apply false
}

val fabricLoaderVersion = "0.16.14"
extra["fabricLoaderVersion"] = fabricLoaderVersion

val adapterProjects = project(":fabric-adapters").childProjects.values.sortedBy { it.name }
val adapterPackages = linkedMapOf<String, String>()
val adapterPackagePrefix = "ru.niksne.packetauth.fabric.adapters"

configure(adapterProjects) {
    val adapter = Properties().apply {
        file("adapter.properties").inputStream().use(::load)
    }
    val versions = adapter.getProperty("versions").split(',')

    val obfuscated = adapter
        .getProperty("obfuscated", "true")
        .toBoolean()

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
        if (obfuscated)
            "net.fabricmc.fabric-loom-remap"
        else
            "net.fabricmc.fabric-loom"
    )
    logger.lifecycle(
        "$path: obfuscated=$obfuscated, " +
                "remap=${pluginManager.hasPlugin("net.fabricmc.fabric-loom-remap")}, " +
                "noRemap=${pluginManager.hasPlugin("net.fabricmc.fabric-loom")}"
    )
    pluginManager.apply("java")

    extensions.configure<LoomGradleExtensionAPI> {
        mixin.useLegacyMixinAp.set(false)
    }

    val fabricApi = extensions.getByType<FabricApiExtension>()

    val modConfiguration = if (obfuscated)
        "modImplementation"
    else
        "implementation"

    dependencies {
        add("implementation", project(":common:server"))
        add("compileOnly", "org.jetbrains:annotations:24.0.0")
        add("minecraft", "com.mojang:minecraft:$minecraftVersion")

        if (obfuscated) {
            add("mappings", "net.fabricmc:yarn:${adapter.getProperty("yarn")}:v2")
        }

        add(modConfiguration, "net.fabricmc:fabric-loader:$fabricLoaderVersion")

        add(
            modConfiguration,
            fabricApi.module(
                "fabric-networking-api-v1",
                adapter.getProperty("fabricApi")
            )
        )
    }

    val sharedSources = buildList {
        add("adapter-raw" to "mc1_20_3")
        if (usesPayloads) {
            add(if (obfuscated) "adapter-payload-yarn" to "mc1_20_5" else "adapter-payload-mojang" to "mc26_1")
        }
    }
    val (directSources, copiedSources) = sharedSources.partition { (_, owner) -> owner == name }
    val reusedAdapterFiles = mapOf(
        "mixinFrom" to "client/mixin/AddServerScreenMixin.java",
        "latencyFrom" to "server/PlayerLatency.java"
    ).mapNotNull { (property, path) ->
        adapter.getProperty(property)?.let { owner -> owner to path }
    }
    val sourceSets = extensions.getByType<SourceSetContainer>()
    sourceSets.named("main") {
        for ((folder, _) in directSources) {
            java.srcDir(rootProject.file("mod/src/$folder/java"))
        }
    }
    if (copiedSources.isNotEmpty() || reusedAdapterFiles.isNotEmpty()) {
        val generateSources by tasks.registering(Sync::class) {
            inputs.file("adapter.properties")
            into(layout.buildDirectory.dir("generated/adapter/java"))
            includeEmptyDirs = false
            fun copySources(folder: File, owner: String, select: CopySpec.(String) -> Unit) {
                val sourcePackage = "$adapterPackagePrefix.$owner"
                val sourcePath = sourcePackage.replace('.', '/')
                from(folder) {
                    select(sourcePath)
                    eachFile { path = path.replace(sourcePath, adapterPath) }
                    filter { line: String -> line.replace(sourcePackage, adapterPackage) }
                }
            }
            for ((folder, owner) in copiedSources) {
                copySources(rootProject.file("mod/src/$folder/java"), owner) { sourcePath ->
                    if (usesPayloads && folder == "adapter-raw") {
                        exclude("$sourcePath/client/Handler.java", "$sourcePath/server/Handler.java")
                    }
                }
            }
            for ((owner, path) in reusedAdapterFiles) {
                val folder = rootProject.file("fabric-adapters/$owner/src/main/java")
                copySources(folder, owner) { sourcePath ->
                    val file = "$sourcePath/$path"
                    check(folder.resolve(file).isFile) { "Adapter $name references missing source $owner/$path" }
                    include(file)
                }
            }
        }
        sourceSets.named("main") {
            java.srcDir(generateSources)
        }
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

    val remappedAdapter by configurations.creating {
        isCanBeConsumed = true
        isCanBeResolved = false
    }

    artifacts.add(
        remappedAdapter.name,
        tasks.named(
            if (obfuscated) "remapJar" else "jar",
            AbstractArchiveTask::class
        )
    )
}

extra["fabricAdapterPaths"] = adapterProjects.map { it.path }
extra["fabricAdapterPackages"] = adapterPackages.toMap()
