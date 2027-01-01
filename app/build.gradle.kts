plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Du kit : version, signature, journal « Quoi de neuf », contrôle des traductions ; puis le faux téléphone des essais.
apply(from = rootProject.file("kit-graphisme-app/gradle/commun/app.gradle"))
apply(from = rootProject.file("kit-graphisme-app/gradle/commun/faux-telephone.gradle"))

android {
    namespace = "io.github.auborddulit.scanface"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }
    defaultConfig {
        applicationId = "io.github.auborddulit.scanface"
        minSdk = 29
        // 36 et non 37 : dès 37, Android bloque les serveurs du réseau local (un Nextcloud à la maison,
        // par exemple) sans une autorisation de plus. Même choix que Magnum P.A.
        targetSdk = 36
        versionName = "0.1" // X.Y décidé ici ; le numéro de fabrication s'ajoute tout seul
    }
}

dependencies {
    // La connexion au Nextcloud du kit ; elle apporte ses écrans (kit-compose) et kit-code.
    implementation(project(":kit-nextcloud"))

    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")

    // Ranger un fichier dans Nextcloud (WebDAV), ce que le client HTTP du kit ne sait pas faire (Apache 2.0).
    implementation("com.squareup.okhttp3:okhttp:5.5.1")
    // L'envoi dès que le réseau revient, confié à Android (Apache 2.0). Aucun service Google.
    implementation("androidx.work:work-runtime:2.12.0")

    // Essais des écrans sur un faux téléphone : rien de tout cela n'est dans l'APK.
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
    testImplementation("com.squareup.okhttp3:okhttp-tls:5.5.1") // faux certificats
    testImplementation("com.squareup.okhttp3:mockwebserver3:5.5.1") // faux Nextcloud
    testImplementation("androidx.work:work-testing:2.12.0") // faux planificateur
}
