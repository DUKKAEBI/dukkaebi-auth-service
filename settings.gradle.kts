pluginManagement {
    val springBootVersion = providers.gradleProperty("springBootVersion").get()
    val dependencyManagementVersion = providers.gradleProperty("dependencyManagementVersion").get()
    val spotlessVersion = providers.gradleProperty("spotlessVersion").get()
    plugins {
        id("org.springframework.boot") version springBootVersion
        id("io.spring.dependency-management") version dependencyManagementVersion
        id("com.diffplug.spotless") version spotlessVersion
    }
}

rootProject.name = "dukkaebi-auth-service"

val commonBuild = providers.environmentVariable("DUKKAEBI_COMMON_DIR")
    .map { file(it) }
    .getOrElse(file("../dukkaebi-common"))

if (commonBuild.resolve("settings.gradle.kts").isFile) {
    includeBuild(commonBuild)
}
