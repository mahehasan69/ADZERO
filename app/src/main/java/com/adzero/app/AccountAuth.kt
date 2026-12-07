package com.adzero.app

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val ADZERO_API = "https://adzero-auth.mahehassan69.workers.dev"
private val AuthNight = Color(0xFF080B12)
private val AuthPanel = Color(0xFF111824)
private val AuthCyan = Color(0xFF54E5D2)
private val AuthMuted = Color(0xFF91A0B4)

private object SessionVault {
    private const val ALIAS = "adzero_session_aes"
    private const val PREFS = "adzero_secure_session"
    private const val KEY = "token"
    private fun secretKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true).build())
        return generator.generateKey()
    }
    fun save(context: Context, token: String) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val packed = cipher.iv + cipher.doFinal(token.toByteArray(Charsets.UTF_8))
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, Base64.encodeToString(packed, Base64.NO_WRAP)).apply()
    }
    fun read(context: Context): String? = try {
        val packed = Base64.decode(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null), Base64.NO_WRAP)
        require(packed.size > 12)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, packed.copyOfRange(0, 12)))
        String(cipher.doFinal(packed.copyOfRange(12, packed.size)), Charsets.UTF_8)
    } catch (_: Exception) { null }
    fun clear(context: Context) { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply() }
}

private object AuthApi {
    private fun request(path: String, method: String = "GET", body: JSONObject? = null, token: String? = null): JSONObject {
        val connection = URL(ADZERO_API + path).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = 12000
            connection.readTimeout = 15000
            connection.setRequestProperty("Accept", "application/json")
            if (token != null) connection.setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val result = JSONObject(stream?.bufferedReader()?.use { it.readText() } ?: "{}")
            if (status !in 200..299) throw IllegalStateException(result.optString("error", "Request failed ($status)"))
            return result
        } finally { connection.disconnect() }
    }
    suspend fun config() = withContext(Dispatchers.IO) { request("/v1/config") }
    suspend fun emailAuth(register: Boolean, email: String, password: String, name: String) = withContext(Dispatchers.IO) {
        request(if (register) "/v1/auth/register" else "/v1/auth/login", "POST",
            JSONObject().put("email", email).put("password", password).put("displayName", name))
    }
    suspend fun requestPasswordReset(email: String) = withContext(Dispatchers.IO) {
        request("/v1/auth/password/forgot", "POST", JSONObject().put("email", email.trim().lowercase()))
    }
    suspend fun googleAuth(idToken: String) = withContext(Dispatchers.IO) {
        request("/v1/auth/google", "POST", JSONObject().put("idToken", idToken))
    }
    suspend fun validate(token: String) = withContext(Dispatchers.IO) { request("/v1/auth/me", token = token) }
    suspend fun logout(token: String) = withContext(Dispatchers.IO) { request("/v1/auth/logout", "POST", JSONObject(), token) }
}

@Composable
fun AccountGate(content: @Composable (onLogout: () -> Unit) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var token by remember { mutableStateOf(SessionVault.read(context)) }
    var checking by remember { mutableStateOf(token != null) }
    LaunchedEffect(Unit) {
        val saved = token
        if (saved != null) {
            try { AuthApi.validate(saved) } catch (_: Exception) { SessionVault.clear(context); token = null }
        }
        checking = false
    }
    when {
        checking -> Surface(Modifier.fillMaxSize(), color = AuthNight) {
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                CircularProgressIndicator(color = AuthCyan)
                Text("Checking your ADZERO account…", color = AuthMuted, modifier = Modifier.padding(top = 12.dp))
            }
        }
        token == null -> AuthScreen(
            onAuthenticated = { newToken -> SessionVault.save(context, newToken); token = newToken }
        )
        else -> content {
            val current = token
            if (current != null) scope.launch {
                try { AuthApi.logout(current) } catch (_: Exception) {}
                SessionVault.clear(context)
                token = null
            }
        }
    }
}

@Composable
private fun AuthScreen(onAuthenticated: (String) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var register by remember { mutableStateOf(false) }
    var recovering by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var googleClientId by remember { mutableStateOf("") }
    var googleEnabled by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        try {
            val config = AuthApi.config()
            googleClientId = config.optString("googleWebClientId")
            googleEnabled = config.optBoolean("googleSignInEnabled") && googleClientId.isNotBlank()
        } catch (e: Exception) {
            error = "Account service connection failed: ${e.javaClass.simpleName}. Check your connection and try again."
        }
    }
    Surface(Modifier.fillMaxSize(), color = AuthNight) {
        Column(Modifier.fillMaxSize().padding(horizontal = 26.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text("ADZERO", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Black, letterSpacing = 3.sp)
            Text("YOUR SPACE. YOUR CONTROL.", color = AuthMuted, fontSize = 10.sp, letterSpacing = 1.6.sp)
            Spacer(Modifier.height(30.dp))
            Surface(color = AuthPanel, shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
                    Text(
                        when { recovering -> "Recover your account"; register -> "Create your account"; else -> "Welcome back" },
                        color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold
                    )
                    Text(
                        if (recovering) "Enter your account email and we'll send a secure password reset link."
                        else "Sign in to manage your ADZERO account. Settings sync is being prepared.",
                        color = AuthMuted, fontSize = 13.sp
                    )
                    if (register) OutlinedTextField(displayName, { displayName = it }, label = { Text("Display name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(email, { email = it }, label = { Text("Email address") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), modifier = Modifier.fillMaxWidth())
                    if (!recovering) OutlinedTextField(password, { password = it }, label = { Text("Password") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth())
                    if (register && !recovering) Text("Use at least 10 characters.", color = AuthMuted, fontSize = 11.sp)
                    if (error != null) Text(error!!, color = Color(0xFFFF8A8A), fontSize = 12.sp)
                    Button(onClick = {
                        error = null; busy = true
                        scope.launch {
                            try {
                                if (recovering) {
                                    AuthApi.requestPasswordReset(email)
                                    error = "If an account supports password recovery, a reset link will be sent to your email."
                                } else {
                                    onAuthenticated(AuthApi.emailAuth(register, email, password, displayName).getString("token"))
                                }
                            } catch (e: Exception) { error = e.message ?: if (recovering) "Could not request a reset link." else "Sign-in failed." }
                            finally { busy = false }
                        }
                    }, enabled = !busy && email.isNotBlank() && (recovering || password.isNotBlank()), modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = AuthCyan, contentColor = AuthNight)) {
                        if (busy) CircularProgressIndicator(color = AuthNight, strokeWidth = 2.dp, modifier = Modifier.height(18.dp))
                        else Text(when { recovering -> "Send recovery link"; register -> "Create account"; else -> "Sign in" }, fontWeight = FontWeight.Bold)
                    }
                    if (recovering) {
                        TextButton(onClick = { recovering = false; error = null }, modifier = Modifier.fillMaxWidth()) {
                            Text("Back to sign in", color = AuthCyan)
                        }
                    } else {
                        if (!register) TextButton(onClick = { recovering = true; error = null }, modifier = Modifier.fillMaxWidth()) {
                            Text("Forgot password?", color = AuthCyan)
                        }
                        TextButton(onClick = { register = !register; error = null }, modifier = Modifier.fillMaxWidth()) {
                            Text(if (register) "Already have an account? Sign in" else "New to ADZERO? Create account", color = AuthCyan)
                        }
                    }
                    if (!recovering) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        HorizontalDivider(Modifier.weight(1f), color = Color(0xFF293647))
                        Text("  OR  ", color = AuthMuted, fontSize = 10.sp)
                        HorizontalDivider(Modifier.weight(1f), color = Color(0xFF293647))
                    }
                    if (!recovering) Button(onClick = {
                        error = null; busy = true
                        scope.launch {
                            try {
                                val manager = CredentialManager.create(context)
                                val credential = try {
                                    val option = GetGoogleIdOption.Builder()
                                        .setServerClientId(googleClientId)
                                        .setFilterByAuthorizedAccounts(false)
                                        .setAutoSelectEnabled(false)
                                        .build()
                                    val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
                                    manager.getCredential(context, request).credential
                                } catch (_: NoCredentialException) {
                                    // Fall back to the explicit Google button account chooser.
                                    val signInOption = GetSignInWithGoogleOption.Builder(googleClientId).build()
                                    val signInRequest = GetCredentialRequest.Builder().addCredentialOption(signInOption).build()
                                    manager.getCredential(context, signInRequest).credential
                                }
                                if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                                    val google = GoogleIdTokenCredential.createFrom(credential.data)
                                    val auth = AuthApi.googleAuth(google.idToken)
                                    onAuthenticated(auth.getString("token"))
                                } else {
                                    error = "Google sign-in returned an unsupported credential. Please try again."
                                }
                            } catch (e: Exception) {
                                error = when {
                                    e is androidx.credentials.exceptions.GetCredentialCancellationException -> "Google sign-in was cancelled."
                                    e is NoCredentialException -> "No Google account is available. Add a Google account to this phone and try again."
                                    else -> "Google sign-in failed (${e.javaClass.simpleName}): ${e.message?.take(140) ?: "Check Google Play services and try again."}"
                                }
                            }
                            finally { busy = false }
                        }
                    }, enabled = !busy && googleEnabled, modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF17202D),
                            disabledContainerColor = Color(0xFF29313D), disabledContentColor = AuthMuted)) {
                        Text(if (googleEnabled) "Continue with Google" else "Google sign-in setup required")
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Text("An ADZERO account is required to continue.", color = AuthMuted, fontSize = 11.sp)
        }
    }
}
