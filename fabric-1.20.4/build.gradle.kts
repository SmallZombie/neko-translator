import org.gradle.api.tasks.SourceSetContainer
import org.gradle.jvm.toolchain.JavaLanguageVersion
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
	id("net.fabricmc.fabric-loom-remap")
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

fun prop(key: String): String =
	providers.gradleProperty("${project.name}.$key").orElse(providers.gradleProperty(key)).get()

version = "${rootProject.version}+mc${prop("minecraft_version")}"

base {
	archivesName.set("${rootProject.name}-fabric")
}

dependencies {
	minecraft("com.mojang:minecraft:${prop("minecraft_version")}")
	// still obfuscated: official mappings
	mappings(loom.officialMojangMappings())

	modImplementation("net.fabricmc:fabric-loader:${prop("loader_version")}")
	modImplementation("net.fabricmc.fabric-api:fabric-api:${prop("fabric_api_version")}")
	modImplementation("net.fabricmc:fabric-language-kotlin:${prop("fabric_kotlin_version")}")

	implementation(project(":common"))

	modImplementation("com.terraformersmc:modmenu:${prop("modmenu_version")}") {
		// ModMenu 9.2.0 redeclares the placeholder-api it already bundles as a jar-in-jar.
		exclude(group = "eu.pb4", module = "placeholder-api")
	}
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

java {
	toolchain {
		languageVersion = JavaLanguageVersion.of(17)
	}

	withSourcesJar()
}

tasks.withType<JavaCompile>().configureEach {
	options.release = 17
}

kotlin {
	compilerOptions {
		jvmTarget = JvmTarget.JVM_17
	}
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
