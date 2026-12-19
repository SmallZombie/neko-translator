pluginManagement {
	repositories {
		maven {
			name = "Fabric"
			url = uri("https://maven.fabricmc.net/")
		}
		mavenCentral()
		gradlePluginPortal()
	}

	plugins {
		id("net.fabricmc.fabric-loom") version providers.gradleProperty("loom_version")
		id("net.fabricmc.fabric-loom-remap") version providers.gradleProperty("loom_version")
	}
}

rootProject.name = "neko-translator"

include("common")
include("fabric-26.4.1")
include("fabric-26.4")
include("fabric-26.3")
include("fabric-26.2")
include("fabric-26.1.2")
include("fabric-1.21.11")
include("fabric-1.21")
include("fabric-1.20.4")
include("fabric-1.20.1")
