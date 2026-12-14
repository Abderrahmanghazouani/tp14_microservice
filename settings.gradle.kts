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
        // ksoap2-android n'est PAS sur Maven Central : dépôt Sonatype dédié
        maven { url = uri("https://oss.sonatype.org/content/repositories/ksoap2-android-releases/") }
    }
}
rootProject.name = "SOAPCompteApp"
include(":app")
