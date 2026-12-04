package com.realmguardians

import com.badlogic.gdx.Application
import com.badlogic.gdx.Game
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.Screen
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.realmguardians.core.map.LevelRepository
import com.realmguardians.core.map.LevelValidator
import com.realmguardians.screens.LoadingScreen
import com.realmguardians.screens.MapPreviewScreen
import com.realmguardians.services.Assets
import com.realmguardians.services.GameLog

/**
 * Application root. Owns the long-lived services and switches screens.
 *
 * Layers (see README): core.* = engine-agnostic rules and data (unit tested on plain JVM),
 * services = save/audio/assets/localization, gfx = rendering helpers, screens = UI.
 */
class RealmGuardiansGame(
    val debug: Boolean = false,
    private val startLevelId: String? = null,
) : Game() {

    lateinit var batch: SpriteBatch
        private set
    lateinit var assets: Assets
        private set
    lateinit var levels: LevelRepository
        private set

    private var errorStreak = 0

    override fun create() {
        Gdx.app.logLevel = if (debug) Application.LOG_DEBUG else Application.LOG_ERROR
        GameLog.info("Starting Realm Guardians (debug=$debug)")
        Gdx.input.setCatchKey(Input.Keys.BACK, true)

        batch = SpriteBatch()
        assets = Assets()
        levels = LevelRepository { path -> Gdx.files.internal(path).readString("UTF-8") }

        if (debug) {
            levels.index.entries.forEach { e ->
                LevelValidator.validate(levels.level(e.id), levels.regions).forEach { GameLog.error("Level check: $it") }
            }
        }
        setScreen(LoadingScreen(this) { openLevel(startLevelId?.let { levels.index.indexOf(it) }?.takeIf { it >= 0 } ?: 0) })
    }

    /** Milestone (a): opens the map viewer. Later milestones route through the campaign map. */
    fun openLevel(index: Int) {
        val count = levels.index.entries.size
        val i = ((index % count) + count) % count
        switchScreen(MapPreviewScreen(this, i))
    }

    /** Like setScreen, but also disposes the screen being replaced. */
    fun switchScreen(next: Screen) {
        val old = screen
        setScreen(next)
        old?.dispose()
    }

    /** Crash-safe loop: a bad frame is logged and skipped instead of killing the app. */
    override fun render() {
        try {
            super.render()
            errorStreak = 0
        } catch (e: Exception) {
            errorStreak++
            GameLog.error("Frame failed ($errorStreak in a row)", e)
            if (errorStreak > 60) throw e // persistent failure: let the platform report it
        }
    }

    override fun pause() {
        GameLog.debug("pause")
        super.pause()
    }

    override fun resume() {
        GameLog.debug("resume")
        super.resume()
    }

    override fun dispose() {
        screen?.dispose()
        batch.dispose()
        assets.dispose()
    }

    companion object {
        /** Virtual resolution all layouts are designed for. */
        const val VIRTUAL_WIDTH = 800f
        const val VIRTUAL_HEIGHT = 480f
        /** Longest frame step the simulation will take (avoids huge jumps after a stall). */
        const val MAX_DELTA = 1f / 20f
    }
}
