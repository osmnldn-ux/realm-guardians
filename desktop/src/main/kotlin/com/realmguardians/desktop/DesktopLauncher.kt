package com.realmguardians.desktop

import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration
import com.realmguardians.RealmGuardiansGame

/** PC launcher for fast testing. Run with: ./gradlew desktop:run */
fun main(args: Array<String>) {
    val config = Lwjgl3ApplicationConfiguration().apply {
        setTitle("Realm Guardians")
        setWindowedMode(1280, 768)
        useVsync(true)
        setForegroundFPS(60)
        setIdleFPS(30)
    }
    val startLevel = args.firstOrNull { it.startsWith("--level=") }?.substringAfter('=')
    Lwjgl3Application(RealmGuardiansGame(debug = true, startLevelId = startLevel), config)
}
