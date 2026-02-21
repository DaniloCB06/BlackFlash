plugins {
    id("java")
}

group = "com.blackflash"
version = "1.0.0"

repositories {
    mavenCentral()
    flatDir {
        dirs("libs")
    }
}

dependencies {
    // Hytale Server API
    compileOnly(files("libs/HytaleServer.jar"))

    // Gson for JSON configuration/data
    implementation("com.google.code.gson:gson:2.10.1")

    testImplementation(platform("org.junit:junit-bom:5.10.0"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
}

tasks.jar {
    archiveBaseName.set("BlackFlash")
    archiveVersion.set(project.version.toString())
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE

    from(sourceSets.main.get().output)
    from(sourceSets.main.get().resources)

    // Include runtime dependencies (e.g., Gson) inside the jar.
    from(configurations.runtimeClasspath.get().map { if (it.isDirectory) it else zipTree(it) })

    // Placeholder: configs can be generated on first run.
    doLast {
        val outputDir = File(buildDir, "config")
        outputDir.mkdirs()
        println("JAR built successfully. Default config files will be generated on first run.")
    }
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}
