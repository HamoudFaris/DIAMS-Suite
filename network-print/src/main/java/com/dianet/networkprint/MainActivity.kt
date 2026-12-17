package com.dianet.networkprint

import android.content.*
import android.os.Bundle
import android.os.IBinder
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.*
import com.dianet.core.mikrotik.MikroTikV6SessionService
import com.dianet.core.mikrotik.RouterOsV6Repository
import com.dianet.networkprint.ui.navigation.DiaNavGraph
import com.dianet.networkprint.ui.theme.DiaUmsTheme

class MainActivity : ComponentActivity() {
    private var sessionService by mutableStateOf<MikroTikV6SessionService?>(null)
    private var bound = false

    private val conn = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val binder = service as MikroTikV6SessionService.LocalBinder
            sessionService = binder.getService()
            bound = true
        }
        override fun onServiceDisconnected(name: ComponentName?) {
            sessionService = null
            bound = false
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val svcIntent = Intent(this, MikroTikV6SessionService::class.java)
        startService(svcIntent)
        bindService(svcIntent, conn, Context.BIND_AUTO_CREATE)

        val coreRepo = (application as DiaUmsApp).coreRepository
        setContent {
            DiaUmsTheme {
                val svc = sessionService
                if (svc != null) {
                    DiaNavGraph(
                        sessionService = svc,
                        routerRepo = remember(svc) { RouterOsV6Repository(svc.client) },
                        coreRepo = coreRepo
                    )
                }
            }
        }
    }

    override fun onDestroy() {
        if (bound) unbindService(conn)
        super.onDestroy()
    }
}