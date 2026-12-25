package com.example.cast

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Process-scoped holder for UnifiedCastCoordinator so active Chromecast and DLNA
 * casting sessions survive Activity recreation, destruction, and app switching.
 */
object CastSessionHolder {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Volatile
    private var instance: UnifiedCastCoordinator? = null

    fun get(context: Context): UnifiedCastCoordinator {
        return instance ?: synchronized(this) {
            instance ?: UnifiedCastCoordinator(context.applicationContext, appScope).also {
                instance = it
            }
        }
    }
}
