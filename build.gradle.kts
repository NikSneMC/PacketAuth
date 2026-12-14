import net.fabricmc.loom.api.LoomGradleExtensionAPI
import net.fabricmc.loom.api.fabricapi.FabricApiExtension
import java.util.Properties

plugins {
    id("net.fabricmc.fabric-loom-remap") apply false
    id("net.fabricmc.fabric-loom") apply false
}

subprojects {
    if (!path.startsWith(":fabric-adapters:")) return@subprojects

    val adapter = Properties().apply {
        file("adapter.properties").inputStream().use(::load)
    }

    val obfuscated = adapter
        .getProperty("obfuscated", "true")
        .toBoolean()

    val minecraftVersion = adapter.getProperty("minecraft", adapter.getProperty("versions").substringBefore(','))
    val usesPayloads = adapter.getProperty("network") == "payload"
    val basePackage = "ru.niksne.packetauth.fabric.shared"
    val adapterPackage = "ru.niksne.packetauth.fabric.adapters.$name"
    val adapterPath = adapterPackage.replace('.', '/')
    val basePath = basePackage.replace('.', '/')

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

        add(modConfiguration, "net.fabricmc:fabric-loader:${property("loader_version")}")

        add(
            modConfiguration,
            fabricApi.module(
                "fabric-networking-api-v1",
                adapter.getProperty("fabricApi")
            )
        )
    }

    val generateSources by tasks.registering(Sync::class) {
        inputs.file("adapter.properties")
        if (obfuscated) {
            from(rootProject.file("mod/src/adapter-obfuscated/java"))
            if (!usesPayloads) {
                from(rootProject.file("mod/src/adapter-raw/java"))
            }
        } else {
            from(rootProject.file("mod/src/adapter-common/java"))
        }
        into(layout.buildDirectory.dir("generated/adapter/java"))
        eachFile {
            path = path.replace(basePath, adapterPath)
        }
        includeEmptyDirs = false
        filter { line: String -> line.replace(basePackage, adapterPackage) }
    }

    val sourceSets = extensions.getByType<SourceSetContainer>()
    sourceSets.named("main") {
        java.srcDir(generateSources)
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
