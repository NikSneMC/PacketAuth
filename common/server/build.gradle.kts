import groovy.json.JsonSlurper
import java.io.StringWriter
import java.util.Properties

plugins {
    `java-library`
}

repositories {
    mavenCentral()
}

dependencies {
    api(project(":common:protocol"))

    implementation("org.jetbrains:annotations:24.0.0")
    implementation("com.sshtools:jini-lib:0.6.7")
    runtimeOnly("org.mariadb.jdbc:mariadb-java-client:3.5.11")
    runtimeOnly("org.postgresql:postgresql:42.7.15")
    testImplementation("org.junit.jupiter:junit-jupiter:5.13.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:1.13.4")
}

tasks.test {
    useJUnitPlatform()
    inputs.property("mariadbTestPort", providers.environmentVariable("PACKETAUTH_TEST_MARIADB_PORT").orElse(""))
    inputs.property("postgresqlTestPort", providers.environmentVariable("PACKETAUTH_TEST_POSTGRESQL_PORT").orElse(""))
    inputs.property("mysqlTestPort", providers.environmentVariable("PACKETAUTH_TEST_MYSQL_PORT").orElse(""))
    inputs.file(providers.environmentVariable("PACKETAUTH_TEST_MYSQL_CA").map { file(it) }).optional()
}

val languageFiles = layout.projectDirectory.dir("src/main/lang")
val kickTranslations = layout.buildDirectory.file("generated/translations/packetauth-kick-translations.properties")
val generateKickTranslations by tasks.registering {
    val sources = languageFiles.asFileTree.matching { include("*.json") }
    inputs.files(sources).withPathSensitivity(PathSensitivity.RELATIVE)
    outputs.file(kickTranslations)
    doLast {
        val translations = Properties()
        val prefix = "packetauth.kick."
        for (file in sources) {
            val entries = JsonSlurper().parse(file, "UTF-8") as Map<*, *>
            for ((key, value) in entries) {
                if (key !is String || !key.startsWith(prefix)) continue
                val setting = key.removePrefix(prefix)
                val text = (value as String).replace('§', '&')
                val template = when (setting) {
                    "disabled_reason" -> text.replace("%s", "%reason%")
                    "protocol_required" -> text.replace("%s", "%mod_version%")
                    else -> text
                }
                translations.setProperty("${file.nameWithoutExtension}.$setting", template)
            }
        }
        val serialized = StringWriter().apply { translations.store(this, null) }.toString()
        kickTranslations.get().asFile.writeText(serialized.lineSequence().drop(1)
            .filter(String::isNotEmpty).sorted().joinToString("\n", postfix = "\n"))
    }
}

tasks.processResources {
    from(generateKickTranslations)
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(17)
}
