package br.com.setrem.forum

import android.app.Application
import br.com.setrem.forum.data.ServiceLocator

class ForumApp : Application() {
    override fun onCreate() {
        super.onCreate()
        ServiceLocator.init(this)
    }
}
