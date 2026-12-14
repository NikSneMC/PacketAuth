plugins {
    `java-library`
}

repositories {
    mavenCentral()
}

dependencies {
    api(project(":common:protocol"))

    implementation("org.jetbrains:annotations:24.0.0")
    implementation("com.moandjiezana.toml:toml4j:0.7.2")
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(17)
}
