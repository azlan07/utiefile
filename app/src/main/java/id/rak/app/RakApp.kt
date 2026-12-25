package id.rak.app

import android.app.Application

class RakApp : Application() {
    val container by lazy { AppContainer(this) }
}
