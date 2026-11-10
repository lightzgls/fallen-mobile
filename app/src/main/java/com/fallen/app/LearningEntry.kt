package com.fallen.app

import com.fallen.BuildConfig
import com.fallen.app.di.LearningGraph
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.fallen.presentation.navigation.ConnectedFeature
import com.fallen.presentation.navigation.LearningApp
import com.fallen.platform.tts.TtsSpeechPlayer
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class LearningHostState(context: android.content.Context) : ViewModel() {
    val speech = TtsSpeechPlayer(context.applicationContext)
    private var ownerKey: String? = null
    private var featureOwner: ViewModelStoreOwner? = null
    fun scope(key: String): ViewModelStoreOwner {
        if (ownerKey != key) {
            featureOwner?.viewModelStore?.clear()
            speech.stop()
            featureOwner = object : ViewModelStoreOwner { override val viewModelStore = ViewModelStore() }
            ownerKey = key
        }
        return checkNotNull(featureOwner)
    }
    override fun onCleared() { featureOwner?.viewModelStore?.clear(); speech.close() }
}

@Composable
fun LearningEntry(initialQuery: String? = null, quick: Boolean = false, onClose: () -> Unit = {}) {
    val context = LocalContext.current
    val graph = remember { LearningGraph.get(context) }
    var mode by rememberSaveable { mutableStateOf(if (BuildConfig.DEBUG && !quick) "choose" else "firebase") }
    var authDialog by rememberSaveable { mutableStateOf(false) }
    var pendingFeature by rememberSaveable { mutableStateOf<ConnectedFeature?>(null) }
    fun dismissSignIn() {
        authDialog = false
        pendingFeature = null
    }
    var authRevision by remember { mutableIntStateOf(0) }
    var guestClaimRevision by remember { mutableIntStateOf(0) }
    val coroutineScope = rememberCoroutineScope()
    val hostState: LearningHostState = viewModel(factory = object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = LearningHostState(context.applicationContext) as T
    })
    val speech = hostState.speech
    DisposableEffect(speech) { onDispose { speech.stop() } }

    if (mode == "choose") {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().padding(24.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                Text("fallEN", style = MaterialTheme.typography.headlineLarge)
                Text("Từ vựng, từng ngày", style = MaterialTheme.typography.titleLarge)
                Text("Chọn môi trường để kiểm tra tra cứu và học từ.")
                Button({ mode = "demo" }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Dùng dữ liệu mẫu") }
                OutlinedButton({ mode = "firebase" }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Kết nối Firebase Emulator") }
                Text("Dữ liệu mẫu chỉ phục vụ xem thử, không đồng bộ tài khoản.", style = MaterialTheme.typography.bodySmall)
            }
        }
        return
    }
    val storeResult = remember(mode) { runCatching { if (mode == "demo") graph.demoStore else graph.firebase() } }
    val store = storeResult.getOrNull()
    if (store == null) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("Chưa thể kết nối", style = MaterialTheme.typography.titleLarge)
                Text(storeResult.exceptionOrNull()?.message ?: "Hãy kiểm tra cấu hình ứng dụng.")
                if (BuildConfig.DEBUG) Button({ pendingFeature = null; mode = "choose" }) { Text("Chọn môi trường") }
                if (quick) TextButton(onClose) { Text("Đóng") }
            }
        }
        return
    }
    val auth = remember(mode) { if (mode == "firebase") graph.auth() else null }
    DisposableEffect(auth) {
        val listener = com.google.firebase.auth.FirebaseAuth.AuthStateListener { authRevision++ }
        auth?.addAuthStateListener(listener)
        onDispose { auth?.removeAuthStateListener(listener) }
    }
    val owner = if (mode == "demo") "demo" else remember(authRevision) { auth?.currentUser?.uid ?: "guest" }
    LaunchedEffect(pendingFeature, owner) {
        if (pendingFeature != null && owner == "guest") authDialog = true
    }
    val featureOwner = remember(mode, owner, guestClaimRevision) { hostState.scope("$mode:$owner:$guestClaimRevision") }
    key(mode, owner, guestClaimRevision) {
        CompositionLocalProvider(LocalViewModelStoreOwner provides featureOwner) {
            LearningApp(store, graph.history, speech, owner, initialQuery, quick, onClose, { authDialog = true },
                localDictionary = if (mode == "demo") graph.demoDictionary else null,
                localLearningStore = graph.localLearning(owner),
                offlineSync = if (mode == "firebase") graph.offlineSync(owner) else null,
                onConnectForFeature = { target ->
                    pendingFeature = target
                    mode = "firebase"
                },
                pendingFeature = pendingFeature.takeUnless { authDialog },
                onFeatureOpened = { pendingFeature = null },
            )
        }
    }
    if (authDialog && auth != null) {
        var email by rememberSaveable { mutableStateOf(if (BuildConfig.USE_FIREBASE_EMULATORS) "learner@fallen.local" else "") }
        // Password stays in composition memory and is never persisted in saved state.
        var password by remember { mutableStateOf("") }
        var busy by remember { mutableStateOf(false) }
        var error by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { if (!busy) dismissSignIn() },
            title = { Text("Đăng nhập") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(email, { email = it }, label = { Text("Email") }, singleLine = true)
                    OutlinedTextField(password, { password = it }, label = { Text("Mật khẩu") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                TextButton(enabled = !busy && email.isNotBlank() && password.isNotEmpty(), onClick = {
                    busy = true
                    error = null
                    auth.signInWithEmailAndPassword(email.trim(), password).addOnCompleteListener { result ->
                        val uid = if (result.isSuccessful) result.result.user?.uid else null
                        if (uid == null) {
                            busy = false
                            error = "Chưa đăng nhập được. Kiểm tra tài khoản và kết nối rồi thử lại."
                        } else coroutineScope.launch {
                            try {
                                graph.localLearning(uid).adoptGuestVocabulary()
                                guestClaimRevision++
                                password = ""
                                authDialog = false
                            } catch (e: CancellationException) { throw e }
                            catch (_: Exception) { error = "Chưa thể mở kho từ. Vui lòng thử lại." }
                            finally { busy = false }
                        }
                    }
                }) { Text("Đăng nhập") }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = ::dismissSignIn) { Text("Để sau") } },
        )
    }
}
