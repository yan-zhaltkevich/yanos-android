package app.yanos.android.data

import android.app.Activity
import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import app.yanos.android.Config
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await

/**
 * Sign-in: the system's Google account sheet (Credential Manager) gives a Google ID token, Firebase Auth turns it into
 * a YanOS account (project yanos-app), and every API call carries the Firebase ID token. Firebase keeps the session
 * on the device and refreshes the token by itself.
 */
class Auth(private val context: Context) {
    private val firebase = FirebaseAuth.getInstance()
    private val _user = MutableStateFlow(firebase.currentUser)
    val user: StateFlow<FirebaseUser?> = _user.asStateFlow()

    init {
        firebase.addAuthStateListener { _user.value = it.currentUser }
    }

    /** Shows the Google account sheet. Returns false when the person closed it; throws when sign-in failed. */
    suspend fun signIn(activity: Activity): Boolean {
        val option = GetSignInWithGoogleOption.Builder(Config.GOOGLE_WEB_CLIENT_ID).build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        val result = try {
            CredentialManager.create(activity).getCredential(activity, request)
        } catch (e: GetCredentialCancellationException) {
            return false
        } catch (e: NoCredentialException) {
            throw SignInError("no_account")
        }
        val c = result.credential
        if (c !is CustomCredential || c.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) throw SignInError("bad_credential")
        val google = GoogleIdTokenCredential.createFrom(c.data)
        firebase.signInWithCredential(GoogleAuthProvider.getCredential(google.idToken, null)).await()
        return true
    }

    /** The Firebase ID token for the API, or null when nobody is signed in. Cached by Firebase until close to expiry. */
    suspend fun token(forceRefresh: Boolean = false): String? =
        firebase.currentUser?.getIdToken(forceRefresh)?.await()?.token

    suspend fun signOut() {
        firebase.signOut()
        runCatching { CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest()) }
    }
}

class SignInError(val code: String) : Exception(code)
