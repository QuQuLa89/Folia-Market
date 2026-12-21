import org.gradle.api.file.DuplicatesStrategy

plugins {
    kotlin("jvm") version "2.4.21"
    id("com.gradleup.shadow") version "9.6.1"
    id("org.jlleitschuh.gradle.ktlint") version "15.0.1"
}

group = "com.ququla89"
version = "1.0.2"

val pluginVersion = version.toString()

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://jitpack.io")
}

dependencies {
    // Paper API (compileOnly)
    compileOnly("io.papermc.paper:paper-api:1.21.4-R0.1-SNAPSHOT")

    // Vault API (compileOnly)
    compileOnly("com.github.MilkBowl:VaultAPI:1.7") {
        exclude(group = "org.bukkit", module = "bukkit")
    }

    // Kotlin & Coroutines
    implementation(kotlin("stdlib"))
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")

    // Database: HikariCP & SQLite JDBC
    implementation("com.zaxxer:HikariCP:7.1.0")
    implementation("org.xerial:sqlite-jdbc:3.54.1.0")

    // Testing
    testImplementation(kotlin("test-junit5"))
    testImplementation("org.mockito:mockito-core:5.25.0")
    testImplementation("com.github.MilkBowl:VaultAPI:1.7") {
        exclude(group = "org.bukkit", module = "bukkit")
    }
    testImplementation("io.papermc.paper:paper-api:1.21.4-R0.1-SNAPSHOT")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

kotlin {
    jvmToolchain(21)
}

ktlint {
    version.set("1.8.0")
    verbose.set(true)
}

tasks {
    jar {
        enabled = false
    }

    shadowJar {
        archiveBaseName.set("folia-market")
        archiveClassifier.set("")
        duplicatesStrategy = DuplicatesStrategy.INCLUDE

        // Relocate libraries to avoid classpath conflicts (except sqlite-jdbc due to JNI)
        relocate("kotlin", "com.ququla89.foliamarket.lib.kotlin")
        relocate("kotlinx", "com.ququla89.foliamarket.lib.kotlinx")
        relocate("com.zaxxer.hikari", "com.ququla89.foliamarket.lib.hikari")
    }

    build {
        dependsOn(shadowJar)
    }

    processResources {
        inputs.property("version", pluginVersion)
        filesMatching("paper-plugin.yml") {
            expand("version" to pluginVersion)
        }
    }

    test {
        useJUnitPlatform()
    }
}
