package com.eczadolabi

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.eczadolabi.drug.DrugRepository
import com.eczadolabi.sync.SyncEngine
import com.eczadolabi.ui.App
import com.eczadolabi.ui.CabinetViewModel
import com.eczadolabi.ui.EczaTheme
import com.eczadolabi.ui.PairingViewModel

class MainActivity : ComponentActivity() {
    private val viewModel: PairingViewModel by viewModels()

    private val cabinet: CabinetViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Eşleştirme sırasında ekran kapanıp bağlantıyı kesmesin.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent { EczaTheme { App(viewModel, cabinet) } }
    }

    // Arka planda eşitleme kapalıysa yalnız uygulama ekrandayken çalışır.
    override fun onStart() {
        super.onStart()
        SyncEngine.get(this).onVisible()
        DrugRepository.get(this).checkIfDue()
    }

    // İzin penceresinden dönünce Bluetooth hemen devreye girsin.
    override fun onResume() {
        super.onResume()
        SyncEngine.get(this).onResume()
    }

    override fun onStop() {
        SyncEngine.get(this).onHidden()
        super.onStop()
    }
}
