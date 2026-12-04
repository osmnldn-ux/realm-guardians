package com.realmguardians.services

import com.badlogic.gdx.Gdx

/** Thin logging facade; verbosity follows Gdx.app.logLevel (debug builds log everything). */
object GameLog {
    private const val TAG = "RealmGuardians"

    fun debug(msg: String) = Gdx.app?.debug(TAG, msg) ?: Unit
    fun info(msg: String) = Gdx.app?.log(TAG, msg) ?: Unit
    fun error(msg: String, t: Throwable? = null) {
        val app = Gdx.app ?: return
        if (t != null) app.error(TAG, msg, t) else app.error(TAG, msg)
    }
}
