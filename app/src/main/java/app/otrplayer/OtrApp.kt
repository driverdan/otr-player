package app.otrplayer

import android.app.Application
import android.content.Context

class OtrApp : Application() {
    val container by lazy { createContainer(this) }

    companion object {
        /** Replaced by the instrumented tests, so they never touch real data. */
        var createContainer: (Context) -> AppContainer = { AppContainer(it) }
    }
}

val Context.container get() = (applicationContext as OtrApp).container
