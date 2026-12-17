plugins { java }

group = "ru.niksne"

version = property("mod_version")!!

configurations {
    create("shade")
    compileClasspath.get().extendsFrom(getByName("shade"))
    implementation.get().extendsFrom(getByName("shade"))
}

repositories {
    mavenCentral()
    maven("https://hub.spigotmc.org/nexus/content/repositories/snapshots/") {
        content { includeGroup("org.spigotmc") }
    }
    maven("https://oss.sonatype.org/content/groups/public/") { name = "sonatype" }
    maven("https://repo.papermc.io/repository/maven-public/") { name = "papermc-repo" }
}

dependencies {
    "shade"(project(":common:protocol"))
    "shade"(project(":common:server"))
    compileOnly("org.spigotmc:spigot-api:1.18-R0.1-SNAPSHOT")
    compileOnly("io.netty:netty-transport:4.1.142.Final")
    compileOnly("net.md-5:bungeecord-api:1.21-R0.3")
    compileOnly("com.velocitypowered:velocity-api:3.3.0-SNAPSHOT")
    annotationProcessor("com.velocitypowered:velocity-api:3.3.0-SNAPSHOT")
}

tasks {
    processResources {
        inputs.property("version", version)
        filesMatching(listOf("plugin.yml", "bungee.yml", "velocity-plugin.json")) {
            expand(mutableMapOf("version" to version))
        }
    }

    withType<JavaCompile>().configureEach { options.release.set(17) }

    jar {
        val shade = configurations.getByName("shade")

        from(rootProject.layout.projectDirectory.file("LICENSE")) {
            into("META-INF")
            rename { "LICENSE.packetauth" }
        }

        dependsOn(shade)
        inputs.files(shade)

        duplicatesStrategy = DuplicatesStrategy.WARN

        from({ shade.map { zipTree(it) } }) {
            exclude("META-INF/MANIFEST.MF", "module-info.class", "META-INF/versions/*/module-info.class",
                "META-INF/services/java.sql.Driver")
        }

        archiveBaseName.set("PacketAuth")
        archiveClassifier.set("")
        archiveAppendix.set("BukkitBungeeVelocity")
        archiveVersion.set(version.toString())
    }
}
