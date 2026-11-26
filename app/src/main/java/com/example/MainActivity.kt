package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.data.PokerDatabase
import com.example.data.PokerRepository
import com.example.hedera.HederaWalletManager
import com.example.poker.audio.SoundManager
import com.example.poker.ui.SafethPokerApp
import com.example.ui.theme.SafethPokerTheme

class MainActivity : ComponentActivity() {

    private var soundManager: SoundManager? = null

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
        val hederaWalletManager = HederaWalletManager(transactionLogger = repository)
        val tableSoundManager = SoundManager(applicationContext).also { soundManager = it }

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

    override fun onDestroy() {
        soundManager?.release()
        soundManager = null
        super.onDestroy()
    }
}
