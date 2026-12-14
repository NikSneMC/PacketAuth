import net.fabricmc.loom.api.LoomGradleExtensionAPI
import net.fabricmc.loom.api.fabricapi.FabricApiExtension
import java.util.Properties

plugins {
    id("fabric-loom") apply false
}

subprojects {
    if (!path.startsWith(":fabric-adapters:")) return@subprojects

    val adapter = Properties().apply {
        file("adapter.properties").inputStream().use(::load)
    }
    val minecraftVersion = adapter.getProperty("minecraft", adapter.getProperty("versions").substringBefore(','))
    val usesPayloads = adapter.getProperty("network") == "payload"
    val basePackage = "ru.niksne.packetauth.fabric.shared"
    val adapterPackage = "ru.niksne.packetauth.fabric.adapters.$name"
    val adapterPath = adapterPackage.replace('.', '/')
    val basePath = basePackage.replace('.', '/')

    apply(plugin = "fabric-loom")
    apply(plugin = "java")
    extensions.configure<LoomGradleExtensionAPI> {
        mixin.useLegacyMixinAp.set(false)
    }

    val fabricApi = extensions.getByType<FabricApiExtension>()
    dependencies {
        add("implementation", project(":common:server"))
        add("compileOnly", "org.jetbrains:annotations:24.0.0")
        add("minecraft", "com.mojang:minecraft:$minecraftVersion")
        add("mappings", "net.fabricmc:yarn:${adapter.getProperty("yarn")}:v2")
        add("modImplementation", "net.fabricmc:fabric-loader:${property("loader_version")}")
        add("modImplementation", fabricApi.module("fabric-networking-api-v1", adapter.getProperty("fabricApi")))
    }

    val generateSources by tasks.registering(Sync::class) {
        inputs.file("adapter.properties")
        from(rootProject.file("mod/src/adapter-common/java"))
        if (!usesPayloads) {
            from(rootProject.file("mod/src/adapter-raw/java"))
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
        options.release.set(if (usesPayloads) 21 else 17)
    }

    val remappedAdapter by configurations.creating {
        isCanBeConsumed = true
        isCanBeResolved = false
    }
    artifacts.add(remappedAdapter.name, tasks.named("remapJar", AbstractArchiveTask::class))
}
