package br.com.setrem.forum.data.firebase

import android.util.Log
import br.com.setrem.forum.BuildConfig
import br.com.setrem.forum.data.AuthRepository
import br.com.setrem.forum.data.AuthState
import br.com.setrem.forum.data.EmailPolicy
import br.com.setrem.forum.data.ForumErrors
import br.com.setrem.forum.data.ForumException
import br.com.setrem.forum.data.Validation
import br.com.setrem.forum.model.UserProfile
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.concurrent.ConcurrentHashMap

/**
 * Firebase Auth (e-mail/senha) + perfil em `users/{uid}`.
 * Estado: Loading → SignedOut | NeedsVerification | SignedIn (perfil em tempo real).
 * O e-mail NÃO fica no Firestore: o do próprio usuário vem do Firebase Auth.
 */
class FirebaseAuthRepository(
    private val auth: FirebaseAuth,
    private val db: FirebaseFirestore,
    private val scope: CoroutineScope,
    private val allowedDomain: String = BuildConfig.ALLOWED_EMAIL_DOMAIN,
) : AuthRepository {

    private sealed interface Session {
        data object Unknown : Session
        data object None : Session
        data class Active(val uid: String, val email: String, val verified: Boolean) : Session
    }

    private data class PendingProfile(val name: String, val course: String)

    private val _state = MutableStateFlow<AuthState>(AuthState.Loading)
    override val state: StateFlow<AuthState> = _state.asStateFlow()

    private val session = MutableStateFlow<Session>(Session.Unknown)

    /** Dados do cadastro guardados caso a gravação do perfil falhe (recriado no 1º login verificado). */
    private val pendingProfiles = ConcurrentHashMap<String, PendingProfile>()
    private val profileCreationTried = ConcurrentHashMap.newKeySet<String>()

    init {
        auth.setLanguageCode("pt")
        auth.addAuthStateListener { fa -> session.value = fa.currentUser.toSession() }
        scope.launch {
            session.collectLatest { s ->
                when (s) {
                    Session.Unknown -> _state.value = AuthState.Loading
                    Session.None -> _state.value = AuthState.SignedOut
                    is Session.Active -> when {
                        // Conta criada por fora do app (ex.: API REST) com e-mail de outro domínio.
                        !EmailPolicy.isAllowed(s.email, allowedDomain) -> {
                            Log.w(TAG, "Sessão com e-mail fora do domínio permitido; saindo")
                            _state.value = AuthState.SignedOut
                            auth.signOut()
                        }
                        s.verified -> observeProfile(s)
                        else -> awaitVerification(s)
                    }
                }
            }
        }
    }

    private fun FirebaseUser?.toSession(): Session =
        if (this == null) Session.None
        else Session.Active(uid, EmailPolicy.normalize(email.orEmpty()), isEmailVerified)

    private suspend fun awaitVerification(s: Session.Active) {
        _state.value = AuthState.NeedsVerification(s.email)
        // Pode ter confirmado o e-mail em outro aparelho: recarrega uma vez em silêncio.
        val user = auth.currentUser ?: return
        try {
            user.reload().await()
            val fresh = auth.currentUser
            if (fresh != null && fresh.uid == s.uid && fresh.isEmailVerified) {
                fresh.getIdToken(true).await()
                session.value = fresh.toSession()
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.d(TAG, "Recarga silenciosa falhou", e)
        }
    }

    private suspend fun observeProfile(s: Session.Active) {
        if (_state.value !is AuthState.SignedIn) _state.value = AuthState.Loading
        ensureVerifiedToken()
        db.collection("users").document(s.uid).listen()
            .map<DocumentSnapshot, DocumentSnapshot?> { it }
            // Falha do listener: perfil provisório agora e nova tentativa com espera crescente.
            .withRetry(empty = null, label = "perfil")
            .collect { snap ->
                val profile = snap?.toUserProfile(email = s.email)
                if (profile != null) {
                    _state.value = AuthState.SignedIn(profile)
                    return@collect
                }
                _state.value = AuthState.SignedIn(fallbackProfile(s))
                if (snap != null && !snap.exists() && !snap.metadata.isFromCache &&
                    profileCreationTried.add(s.uid)
                ) {
                    scope.launch { createMissingProfile(s) }
                }
            }
    }

    /** As regras exigem `email_verified` no token; um token antigo pode ainda dizer false. */
    private suspend fun ensureVerifiedToken() {
        val user = auth.currentUser ?: return
        try {
            val token = user.getIdToken(false).await()
            if (token.claims["email_verified"] != true) user.getIdToken(true).await()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.d(TAG, "Não foi possível atualizar o token", e)
        }
    }

    private fun fallbackProfile(s: Session.Active): UserProfile {
        val pending = pendingProfiles[s.uid]
        val handle = EmailPolicy.handleFrom(s.email)
        val name = pending?.name
            ?: auth.currentUser?.displayName?.trim()?.takeIf { it.isNotEmpty() }
            ?: handle
        return UserProfile(
            uid = s.uid,
            name = name.take(Validation.MAX_NAME),
            handle = handle,
            email = s.email,
            course = pending?.course ?: Validation.DEFAULT_COURSE,
        )
    }

    private suspend fun createMissingProfile(s: Session.Active) {
        val p = fallbackProfile(s)
        try {
            db.collection("users").document(s.uid)
                .set(profileData(p.name, p.handle, p.course, bio = "")).awaitWrite()
            pendingProfiles.remove(s.uid)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.w(TAG, "Não foi possível criar o perfil", e)
        }
    }

    /** O handle precisa ser exatamente o derivado do e-mail do token (as regras conferem). */
    private fun profileData(name: String, handle: String, course: String, bio: String) = mapOf(
        "name" to name.take(Validation.MAX_NAME),
        "handle" to handle,
        "course" to course.take(Validation.MAX_COURSE),
        "bio" to bio,
        "createdAt" to FieldValue.serverTimestamp(),
    )

    override suspend fun signIn(email: String, password: String): Result<Unit> = firebaseResult {
        Validation.signInError(email, password, allowedDomain)?.let { throw ForumException(it) }
        auth.signInWithEmailAndPassword(EmailPolicy.normalize(email), password).await()
    }

    override suspend fun signUp(
        name: String,
        email: String,
        password: String,
        course: String,
    ): Result<Unit> = firebaseResult {
        Validation.signUpError(name, email, password, allowedDomain)?.let { throw ForumException(it) }
        val cleanName = name.trim()
        val cleanEmail = EmailPolicy.normalize(email)
        val cleanCourse = Validation.courseOrDefault(course)

        val user = auth.createUserWithEmailAndPassword(cleanEmail, password).await().user
            ?: throw ForumException(ForumErrors.GENERIC)
        pendingProfiles[user.uid] = PendingProfile(cleanName, cleanCourse)
        val handle = EmailPolicy.handleFrom(user.email ?: cleanEmail)

        try {
            user.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(cleanName).build()).await()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.d(TAG, "displayName não gravado", e)
        }
        try {
            db.collection("users").document(user.uid)
                .set(profileData(cleanName, handle, cleanCourse, bio = ""))
                .awaitWrite()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            // Será criado no primeiro login verificado (createMissingProfile).
            Log.w(TAG, "Perfil não gravado no cadastro", e)
        }
        try {
            user.sendEmailVerification().await()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            // A conta existe; a tela de verificação oferece "reenviar".
            Log.w(TAG, "E-mail de verificação não enviado", e)
        }
    }

    override suspend fun resendVerification(): Result<Unit> = firebaseResult {
        val user = auth.currentUser ?: throw ForumException(ForumErrors.NOT_SIGNED_IN)
        user.sendEmailVerification().await()
    }

    override suspend fun refreshVerification(): Result<Boolean> = firebaseResult {
        val user = auth.currentUser ?: throw ForumException(ForumErrors.NOT_SIGNED_IN)
        user.reload().await()
        val fresh = auth.currentUser ?: throw ForumException(ForumErrors.NOT_SIGNED_IN)
        if (fresh.isEmailVerified) {
            // Token novo para as regras do Firestore enxergarem email_verified = true.
            fresh.getIdToken(true).await()
        }
        session.value = fresh.toSession()
        fresh.isEmailVerified
    }

    override suspend fun sendPasswordReset(email: String): Result<Unit> = firebaseResult {
        if (!EmailPolicy.isAllowed(email, allowedDomain)) {
            throw ForumException(ForumErrors.domainNotAllowed(allowedDomain))
        }
        try {
            auth.sendPasswordResetEmail(EmailPolicy.normalize(email)).await()
        } catch (e: FirebaseAuthInvalidUserException) {
            // Conta inexistente: responde igual ao sucesso para não revelar quem tem conta.
            Log.d(TAG, "Reset para conta inexistente", e)
        }
    }

    override suspend fun updateProfile(name: String, course: String, bio: String): Result<Unit> =
        firebaseResult(notFound = ForumErrors.PROFILE_NOT_FOUND) {
            val user = auth.currentUser ?: throw ForumException(ForumErrors.NOT_SIGNED_IN)
            Validation.profileError(name, course, bio)?.let { throw ForumException(it) }
            val cleanName = name.trim()
            val cleanCourse = Validation.courseOrDefault(course)
            val cleanBio = bio.trim()
            val ref = db.collection("users").document(user.uid)
            try {
                ref.update(mapOf("name" to cleanName, "course" to cleanCourse, "bio" to cleanBio)).awaitWrite()
            } catch (e: FirebaseFirestoreException) {
                if (e.code != FirebaseFirestoreException.Code.NOT_FOUND) throw e
                // Perfil ausente no servidor: cria agora com os dados informados.
                val handle = EmailPolicy.handleFrom(user.email.orEmpty())
                ref.set(profileData(cleanName, handle, cleanCourse, cleanBio)).awaitWrite()
            }
            try {
                user.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(cleanName).build()).await()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Log.d(TAG, "displayName não atualizado", e)
            }
        }

    override fun signOut() {
        auth.signOut()
    }
}
