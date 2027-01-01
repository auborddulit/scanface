pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "scanface"
include(":app")
include(":page")

// Kit graphisme commun aux apps d'auborddulit (sous-module Git, voir kit-graphisme-app/BRANCHER-LE-KIT.md).
for (brique in listOf("kit-base", "kit-code", "kit-compose", "kit-nextcloud")) {
    include(":$brique")
    project(":$brique").projectDir = file("kit-graphisme-app/$brique")
}
