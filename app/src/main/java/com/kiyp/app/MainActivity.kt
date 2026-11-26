package com.kiyp.app

import android.app.Activity
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.Scope
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.kiyp.app.theme.ThemeManager
import com.kiyp.app.ui.settings.ThemeEditorScreen
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private lateinit var auth: FirebaseAuth

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        
        auth = FirebaseAuth.getInstance()
        val themeManager = ThemeManager(applicationContext)

        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    var currentUser by remember { mutableStateOf(auth.currentUser) }
                    
                    val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                        .requestScopes(Scope("https://www.googleapis.com/auth/drive.file"))
                        .requestIdToken(getString(R.string.default_web_client_id))
                        .requestEmail()
                        .build()
                        
                    val googleSignInClient = remember { GoogleSignIn.getClient(this, gso) }

                    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
                        if (result.resultCode == Activity.RESULT_OK) {
                            val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)
                            try {
                                val account = task.getResult(com.google.android.gms.common.api.ApiException::class.java)!!
                                val credential = GoogleAuthProvider.getCredential(account.idToken, null)
                                auth.signInWithCredential(credential).addOnCompleteListener(this) { authTask ->
                                    if (authTask.isSuccessful) {
                                        currentUser = auth.currentUser
                                        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                                            com.kiyp.app.data.sync.DriveSyncManager.syncStickers(applicationContext)
                                        }
                                    } else {
                                        android.widget.Toast.makeText(this, "Authentication Failed: ${authTask.exception?.message}", android.widget.Toast.LENGTH_LONG).show()
                                    }
                                }
                            } catch (e: com.google.android.gms.common.api.ApiException) {
                                android.widget.Toast.makeText(this, "Sign In Error: ${e.statusCode} - ${e.message}", android.widget.Toast.LENGTH_LONG).show()
                                e.printStackTrace()
                            } catch (e: Exception) {
                                android.widget.Toast.makeText(this, "Unexpected Error: ${e.message}", android.widget.Toast.LENGTH_LONG).show()
                                e.printStackTrace()
                            }
                        }
                    }

                    val context = androidx.compose.ui.platform.LocalContext.current
                    
                    var isEnabled by remember { mutableStateOf(false) }
                    var isDefault by remember { mutableStateOf(false) }

                    // Lifecycle-aware check
                    androidx.compose.runtime.DisposableEffect(Unit) {
                        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                                val imm = context.getSystemService(android.content.Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager
                                isEnabled = imm.enabledInputMethodList.any { it.packageName == context.packageName }
                                val defaultIme = android.provider.Settings.Secure.getString(context.contentResolver, android.provider.Settings.Secure.DEFAULT_INPUT_METHOD)
                                isDefault = defaultIme?.contains(context.packageName) == true
                            }
                        }
                        (context as androidx.lifecycle.LifecycleOwner).lifecycle.addObserver(observer)
                        onDispose {
                            (context as androidx.lifecycle.LifecycleOwner).lifecycle.removeObserver(observer)
                        }
                    }

                    if (!isEnabled || !isDefault) {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text("Welcome to Kiyp Keyboard", fontWeight = FontWeight.Bold, fontSize = 24.sp, color = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.height(32.dp))
                            
                            if (!isEnabled) {
                                Text("Step 1: Enable Keyboard", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                                Spacer(modifier = Modifier.height(16.dp))
                                Button(onClick = {
                                    android.widget.Toast.makeText(context, "Please enable Kiyp Keyboard", android.widget.Toast.LENGTH_LONG).show()
                                    val intent = android.content.Intent(android.provider.Settings.ACTION_INPUT_METHOD_SETTINGS)
                                    context.startActivity(intent)
                                }) {
                                    Text("Enable in Settings")
                                }
                            } else if (!isDefault) {
                                Text("Step 2: Set as Default", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                                Spacer(modifier = Modifier.height(16.dp))
                                Button(onClick = {
                                    val imm = context.getSystemService(android.content.Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager
                                    imm.showInputMethodPicker()
                                    
                                    // The input method picker is a system dialog and may not trigger onResume when closed.
                                    // Poll the setting every second for 15 seconds to detect the change.
                                    kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).launch {
                                        for (i in 1..15) {
                                            kotlinx.coroutines.delay(1000)
                                            val defaultIme = android.provider.Settings.Secure.getString(context.contentResolver, android.provider.Settings.Secure.DEFAULT_INPUT_METHOD)
                                            if (defaultIme?.contains(context.packageName) == true) {
                                                isDefault = true
                                                break
                                            }
                                        }
                                    }
                                }) {
                                    Text("Select Kiyp")
                                }
                            }
                        }
                    } else {
                        val openTabExtra = intent?.getIntExtra("open_tab", -1)?.takeIf { it >= 0 }
                        ThemeEditorScreen(
                            themeManager = themeManager,
                            currentUser = currentUser,
                            initialSubScreen = openTabExtra,
                            onSignIn = { launcher.launch(googleSignInClient.signInIntent) },
                            onSignOut = {
                                auth.signOut()
                                googleSignInClient.signOut()
                                currentUser = null
                            }
                        )
                    }
                }
            }
        }
    }
}
