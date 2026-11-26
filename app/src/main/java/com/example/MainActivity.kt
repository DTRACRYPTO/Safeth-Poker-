package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import com.example.data.PokerDatabase
import com.example.data.PokerRepository
import com.example.hedera.HederaWalletManager
import com.example.poker.audio.SoundManager
import com.example.poker.ui.SafethPokerApp
import com.example.ui.theme.SafethPokerTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private var soundManager: SoundManager? = null
    private var walletManager: HederaWalletManager? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        val database = PokerDatabase.getInstance(applicationContext)
        val repository = PokerRepository(
            dao = database.pokerDao(),
            transactionDao = database.hbarSafethTransactionDao(),
        )
        val hederaWalletManager = HederaWalletManager(transactionLogger = repository).also {
            walletManager = it
        }
        val tableSoundManager = SoundManager(applicationContext).also { soundManager = it }

        handleIncomingWalletIntent(intent)

        setContent {
            SafethPokerTheme {
                SafethPokerApp(
                    repository = repository,
                    hederaWalletManager = hederaWalletManager,
                    soundManager = tableSoundManager,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingWalletIntent(intent)
    }

    private fun handleIncomingWalletIntent(intent: Intent?) {
        val rawUri = intent?.dataString ?: return
        val manager = walletManager ?: return
        lifecycleScope.launch {
            manager.processHashPackCallback(rawUri)
        }
    }

    override fun onDestroy() {
        soundManager?.release()
        soundManager = null
        walletManager = null
        super.onDestroy()
    }
}
