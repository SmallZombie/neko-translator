import org.gradle.api.tasks.SourceSetContainer
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
	id("net.fabricmc.fabric-loom")
	`maven-publish`
	id("org.jetbrains.kotlin.jvm")
}

repositories {
	maven {
		name = "Terraformers"
		url = uri("https://maven.terraformersmc.com/")
	}
}

loom {
	splitEnvironmentSourceSets()

	mods {
		register("neko-translator") {
			sourceSet(sourceSets.main.get())
			sourceSet(sourceSets.getByName("client"))
		}
	}
}

// 26.4.1 is source-compatible with 26.4: compile the canonical 26.4 sources in their own Loom project.
val sharedSources = rootProject.file("fabric-26.4/src")

sourceSets {
	main {
		java.setSrcDirs(listOf(sharedSources.resolve("main/java")))
		// Mixed Kotlin/Java compilation also needs Java roots on the Kotlin source set.
		kotlin.setSrcDirs(listOf(sharedSources.resolve("main/kotlin"), sharedSources.resolve("main/java")))
	}
	named("client") {
		java.setSrcDirs(listOf(sharedSources.resolve("client/java")))
		kotlin.setSrcDirs(listOf(sharedSources.resolve("client/kotlin"), sharedSources.resolve("client/java")))
	}
}

fun prop(key: String): String =
	providers.gradleProperty("${project.name}.$key").orElse(providers.gradleProperty(key)).get()

version = "${rootProject.version}+mc${prop("minecraft_version")}"

base {
	archivesName.set("${rootProject.name}-fabric")
}

dependencies {
	minecraft("com.mojang:minecraft:${prop("minecraft_version")}")
	implementation("net.fabricmc:fabric-loader:${prop("loader_version")}")

	implementation("net.fabricmc.fabric-api:fabric-api:${prop("fabric_api_version")}")
	implementation("net.fabricmc:fabric-language-kotlin:${prop("fabric_kotlin_version")}")

	implementation(project(":common"))

	implementation("com.terraformersmc:modmenu:${prop("modmenu_version")}")
}

tasks.processResources {
	val version = version
	val description = prop("description")

	inputs.property("version", version)
	inputs.property("description", description)

	filesMatching("fabric.mod.json") {
		expand(
			mapOf(
				"version" to version,
				"description" to description,
			)
		)
	}

	// shared assets from :common; the dev client loads them from here
	from(project(":common").file("src/main/resources"))
}

tasks.withType<JavaCompile>().configureEach {
	options.release = 25
}

kotlin {
	compilerOptions {
		jvmTarget = JvmTarget.JVM_25
	}
}

java {
	withSourcesJar()

	sourceCompatibility = JavaVersion.VERSION_25
	targetCompatibility = JavaVersion.VERSION_25
}

val commonMain = project(":common").extensions.getByType<SourceSetContainer>()["main"]

tasks.jar {
	val projectName = rootProject.name
	inputs.property("projectName", projectName)

	// classes merged in; assets already copied by processResources
	from(commonMain.output) {
		exclude("assets/**")
	}

	from(rootProject.file("LICENSE")) {
		rename { "${it}_$projectName" }
	}
}

tasks.named<Jar>("sourcesJar") {
	from(commonMain.allSource)
}

publishing {
	publications {
		register<MavenPublication>("mavenJava") {
			from(components["java"])
		}
	}

	repositories {
		}
}
