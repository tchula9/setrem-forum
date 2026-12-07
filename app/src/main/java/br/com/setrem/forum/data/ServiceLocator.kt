package br.com.setrem.forum.data

import android.content.Context
import android.util.Log
import br.com.setrem.forum.BuildConfig
import br.com.setrem.forum.data.demo.DemoAuthRepository
import br.com.setrem.forum.data.demo.DemoDatabase
import br.com.setrem.forum.data.demo.DemoForumRepository
import br.com.setrem.forum.data.demo.DemoSeed
import br.com.setrem.forum.data.firebase.FirebaseAuthRepository
import br.com.setrem.forum.data.firebase.FirebaseForumRepository
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Ponto único de acesso às implementações. [init] é chamado em ForumApp.onCreate:
 * usa Firebase quando o app foi compilado com google-services.json; senão, o modo demonstração.
 */
object ServiceLocator {
    lateinit var auth: AuthRepository
        private set
    lateinit var forum: ForumRepository
        private set

    /** true quando o app roda com dados locais de exemplo (sem Firebase). */
    var isDemoMode: Boolean = true
        private set

    /** Escopo da aplicação para os StateFlows dos repositórios (vive enquanto o processo viver). */
    private val appScope = CoroutineScope(
        SupervisorJob() + Dispatchers.Main.immediate +
            CoroutineExceptionHandler { _, e -> Log.e("SetremForum", "Erro não tratado em segundo plano", e) }
    )

    @Synchronized
    fun init(context: Context) {
        if (::auth.isInitialized) return
        val app = context.applicationContext
        val saved = SavedPostsStore(app)

        if (BuildConfig.HAS_FIREBASE_CONFIG && firebaseAvailable(app)) {
            val firebaseAuth = FirebaseAuth.getInstance()
            val firestore = FirebaseFirestore.getInstance()
            val authRepo = FirebaseAuthRepository(firebaseAuth, firestore, appScope)
            auth = authRepo
            forum = FirebaseForumRepository(firestore, authRepo, saved, appScope)
            isDemoMode = false
        } else {
            val db = DemoDatabase().also { DemoSeed.populate(it) }
            val authRepo = DemoAuthRepository(db)
            auth = authRepo
            forum = DemoForumRepository(db, authRepo, saved, appScope)
            isDemoMode = true
        }
    }

    private fun firebaseAvailable(context: Context): Boolean = try {
        FirebaseApp.initializeApp(context) != null
    } catch (e: Exception) {
        Log.w("SetremForum", "Firebase indisponível; usando modo demonstração", e)
        false
    }
}
