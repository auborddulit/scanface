package io.github.auborddulit.scanface

import android.app.Application

class Scanface : Application() {
    /** Ce qui vit aussi longtemps que l'app. L'écran et l'envoi de fond emploient le même. */
    val atelier: Atelier by lazy { Atelier(this) }
}
