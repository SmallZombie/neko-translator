import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
	`java-library`
	id("org.jetbrains.kotlin.jvm")
}

repositories {
	mavenCentral()
}

dependencies {
	// provided at runtime, not bundled
	compileOnly("com.google.code.gson:gson:2.14.0")
	compileOnly("org.slf4j:slf4j-api:2.0.17")
}

// lowest target: 1.20.x
tasks.withType<JavaCompile>().configureEach {
	options.release = 17
}

kotlin {
	jvmToolchain(17)
	compilerOptions {
		jvmTarget = JvmTarget.JVM_17
	}
}

java {
	sourceCompatibility = JavaVersion.VERSION_17
	targetCompatibility = JavaVersion.VERSION_17
}
