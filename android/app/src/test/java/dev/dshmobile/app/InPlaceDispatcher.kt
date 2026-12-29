package dev.dshmobile.app

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Runnable
import kotlin.coroutines.CoroutineContext

/**
 * Runs a collector inside the publishing call, as Main.immediate does for a state set on the main thread.
 * A state that lives only between two consecutive updates is therefore observed every time, not by luck.
 */
internal object InPlaceDispatcher : CoroutineDispatcher() {
    override fun dispatch(context: CoroutineContext, block: Runnable) = block.run()
}
