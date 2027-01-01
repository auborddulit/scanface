// Cherche la page dans une photo, la redresse et en fait un PDF. À part de l'app, parce que ses essais
// emploient la version d'OpenCV pour ordinateur : le vrai traitement d'image est donc essayé à chaque fabrication.
plugins {
    id("com.android.library")
}

android {
    namespace = "io.github.auborddulit.scanface.page"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }
    defaultConfig {
        minSdk = 29
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    // OpenCV (Apache 2.0) : la version pour Android est apportée par l'app, celle pour ordinateur par les essais.
    compileOnly("org.openpnp:opencv:4.9.0-0")
    testImplementation("org.openpnp:opencv:4.9.0-0")
    testImplementation("junit:junit:4.13.2")
}
