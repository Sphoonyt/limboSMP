plugins {
    java
}

group = "me.limbo"
version = "0.1.0"

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:26.4.build.+")
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(25))
}

tasks.withType<JavaCompile> {
    options.encoding = "UTF-8"
    options.release.set(25)
}

tasks.processResources {
    filesMatching("plugin.yml") {
        expand("version" to project.version)
    }
}

// Paper assumes plugins.yml-based plugins are Spigot-mapped and remaps them at startup. TickRatePackets uses
// reflection with Mojang names, so mark the jar as Mojang-mapped (see docs.papermc.io -> userdev -> Mojang mappings).
tasks.jar {
    manifest {
        attributes["paperweight-mappings-namespace"] = "mojang"
    }
}

// Replaced techniques. Uploading over a repo doesn't delete old files, so skip any that are left behind.
sourceSets {
    main {
        java {
            exclude(
                "me/limbo/smp/darkness/chimera/**",
                "me/limbo/smp/darkness/ignition/**",
                "me/limbo/smp/darkness/reflection/**",
                "me/limbo/smp/darkness/ChimeraDarkness.java",
                "me/limbo/smp/darkness/IgnitionDarkness.java",
                "me/limbo/smp/darkness/ReflectionDarkness.java"
            )
        }
    }
}
