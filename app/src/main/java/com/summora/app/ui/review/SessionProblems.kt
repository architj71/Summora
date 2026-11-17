package com.summora.app.ui.review

import javax.inject.Inject
import javax.inject.Singleton

/**
 * Remembers whether something went wrong for the reader in this app session (an AI answer
 * failed, a summary didn't load). The rating prompt is skipped for the rest of the session
 * so we never ask right after a bad moment. Lives in memory only; a fresh app start resets it.
 */
@Singleton
class SessionProblems @Inject constructor() {
    @Volatile
    var hadProblem: Boolean = false
        private set

    fun report() {
        hadProblem = true
    }
}
