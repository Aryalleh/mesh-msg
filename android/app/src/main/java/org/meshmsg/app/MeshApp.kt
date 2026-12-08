// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// Copyright (c) 2026 Aryalleh (https://github.com/Aryalleh)
// Required Notice: keep this header in all copies. Noncommercial use only; see LICENSE and NOTICE. [id: 2aefc1dc-32b4-4cd8-b686-cc0f162fb19c]
package org.meshmsg.app

import android.Manifest
import android.app.Application
import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.meshmsg.app.ble.BleMesh
import org.meshmsg.app.data.BatteryMode
import org.meshmsg.app.data.CoreBackend
import org.meshmsg.app.data.NetBinder
import org.meshmsg.app.data.Settings
import org.meshmsg.app.data.UpdateManager
import org.meshmsg.app.lora.BleLoRa
import org.meshmsg.app.lora.UsbLoRa
import org.meshmsg.app.service.MeshService
import org.meshmsg.meshcore.Meshcore
import java.io.File

/**
 * Owns the mesh: the Go core ([CoreBackend]) and the radios attached to it.
 * The UI observes [backend]; [MeshService] only keeps the process alive.
 */
class MeshApp : Application() {
    lateinit var settings: Settings
        private set

    /** Update check (roadmap B7). */
    lateinit var updates: UpdateManager
        private set
    private var updatesStarted = false

    private val _backend = MutableStateFlow<CoreBackend?>(null)
    val backend: StateFlow<CoreBackend?> = _backend

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private var ble: BleMesh? = null
    private var usb: UsbLoRa? = null
    private var boardBle: BleLoRa? = null
    private var restartJob: Job? = null

    private val meshDir: File get() = File(filesDir, "mesh")
    val meshDirPath: String get() = meshDir.absolutePath

    override fun onCreate() {
        super.onCreate()
        settings = Settings(this)
        updates = UpdateManager(this, scope)
        registerReceiver(
            object : BroadcastReceiver() {
                override fun onReceive(c: Context, i: Intent) {
                    // Bluetooth was switched on or off: rebuild the BLE transport.
                    scope.launch { lock.withLock { restartBle() } }
                }
            },
            IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED),
        )
        if (settings.onboarded) start()
    }

    /** Opens the core (creating the identity on first run) and the radios. */
    fun start() {
        scope.launch {
            lock.withLock {
                if (_backend.value == null) {
                    _backend.value = CoreBackend(meshDir.absolutePath, settings.coreConfig(), NetBinder(this@MeshApp)).also(::watchCalls).also(::watchTrips)
                    restartBle()
                    usb = UsbLoRa(this@MeshApp).also { it.attachIfPresent(_backend.value!!.core) }
                    attachBoardBle()
                }
                if (!updatesStarted) {
                    updatesStarted = true
                    updates.run({ _backend.value?.core }, scope)
                }
            }
            if (settings.batteryMode != BatteryMode.Off) MeshService.start(this@MeshApp)
        }
    }

    /**
     * Rings for incoming calls and runs [org.meshmsg.app.service.CallService]
     * (the audio) while a call is active.
     */
    private fun watchCalls(b: CoreBackend) {
        scope.launch {
            var ringing: String? = null
            var active: String? = null
            b.call.collect { c ->
                if (c != null && c.incoming && c.state == "ringing") {
                    if (ringing != c.id) {
                        ringing = c.id
                        val name = b.chats.value.firstOrNull { it.contact.hash == c.peer }?.contact?.displayName ?: c.peer.take(8)
                        org.meshmsg.app.service.CallService.ring(this@MeshApp, c.id, name, c.videoCall)
                    }
                } else if (ringing != null) {
                    ringing = null
                    org.meshmsg.app.service.CallService.stopRinging(this@MeshApp)
                }
                if (c != null && c.state == "active" && active != c.id) {
                    active = c.id
                    val name = b.chats.value.firstOrNull { it.contact.hash == c.peer }?.contact?.displayName ?: c.peer.take(8)
                    org.meshmsg.app.service.CallService.start(this@MeshApp, c.id, c.codec, name)
                } else if (active != null && (c == null || c.ended || c.id != active)) {
                    active = null
                    org.meshmsg.app.service.CallService.stop(this@MeshApp)
                }
            }
        }
    }

    /**
     * Trips (docs/trip.md): keeps [org.meshmsg.app.service.TripService] running
     * while a trip is shared, and alerts leaders when a member taps "I'm lost".
     */
    private fun watchTrips(b: CoreBackend) {
        scope.launch {
            org.meshmsg.app.service.TripService.sync(this@MeshApp, b.trips.trips().any { it.sharing })
            b.tripChanges.collect {
                org.meshmsg.app.service.TripService.sync(this@MeshApp, b.trips.trips().any { it.sharing })
            }
        }
        scope.launch {
            for (info in b.tripAlerts) org.meshmsg.app.service.TripAlerts.show(this@MeshApp, info)
        }
    }

    /** Applies changed settings (relays, gateway, name, battery): reopens the core. */
    fun restartSoon() {
        restartJob?.cancel()
        restartJob = scope.launch {
            delay(1_500) // the user may still be typing
            lock.withLock {
                stopLocked()
                _backend.value = CoreBackend(meshDir.absolutePath, settings.coreConfig(), NetBinder(this@MeshApp)).also(::watchCalls).also(::watchTrips)
                restartBle()
                usb = UsbLoRa(this@MeshApp).also { it.attachIfPresent(_backend.value!!.core) }
                attachBoardBle()
            }
            if (settings.batteryMode != BatteryMode.Off) MeshService.start(this@MeshApp) else MeshService.stop(this@MeshApp)
        }
    }

    /**
     * Replaces the running account with a backed-up one (Hamyar: the account Hamyar keeps for this login) and
     * reopens the core. The replaced key is kept beside it (identity.replaced-<time>), not deleted.
     */
    suspend fun switchIdentity(backup: String, passphrase: String): Result<Unit> {
        restartJob?.cancel()
        val r = lock.withLock {
            stopLocked()
            val r = withContext(Dispatchers.IO) { runCatching { Meshcore.restoreIdentity(meshDir.absolutePath, backup, passphrase, true); Unit } }
            _backend.value = CoreBackend(meshDir.absolutePath, settings.coreConfig(), NetBinder(this@MeshApp)).also(::watchCalls).also(::watchTrips)
            restartBle()
            usb = UsbLoRa(this@MeshApp).also { it.attachIfPresent(_backend.value!!.core) }
            attachBoardBle()
            r
        }
        if (settings.batteryMode != BatteryMode.Off) MeshService.start(this@MeshApp)
        return r
    }

    private fun stopLocked() {
        ble?.stop()
        ble = null
        usb = null
        boardBle = null
        _backend.value?.stop()
        _backend.value = null
    }

    fun bluetoothAllowed(): Boolean = BLE_PERMISSIONS.all {
        ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
    }

    /** Called when the Bluetooth permission was just granted. */
    fun onBluetoothPermission() {
        scope.launch {
            lock.withLock {
                restartBle()
                attachBoardBle()
            }
        }
    }

    /** The remembered Mava board over Bluetooth: the core keeps it connected. */
    private fun attachBoardBle() {
        val core = _backend.value?.core ?: return
        val addr = settings.boardAddress ?: return
        if (!bluetoothAllowed() || boardBle != null) return
        boardBle = BleLoRa(this, addr) { settings.boardAddress = it }.also { it.attach(core, addr) }
    }

    /**
     * Looks for a Mava board nearby over Bluetooth (about 12 s) and attaches
     * the nearest one; done(true) if one was found. No pairing: the board
     * takes packets and status requests over Bluetooth.
     */
    /** Why the last Bluetooth mesh peer went away, for the Network screen. */
    val bleLastDrop: String? get() = ble?.lastDrop

    fun connectBoardBle(done: (Boolean) -> Unit) {
        scope.launch {
            val core = _backend.value?.core
            if (core == null || !bluetoothAllowed()) return@launch done(false)
            val b = boardBle ?: BleLoRa(this@MeshApp, settings.boardAddress) { settings.boardAddress = it }
            val addr = runCatching { b.scan() }.getOrNull() ?: return@launch done(false)
            settings.boardAddress = addr
            lock.withLock {
                b.attach(core, addr)
                boardBle = b
            }
            done(true)
        }
    }

    private fun restartBle() {
        ble?.stop()
        ble = null
        val core = _backend.value?.core ?: return
        if (!bluetoothAllowed()) return
        ble = BleMesh(this, core, saver = settings.batteryMode == BatteryMode.Saver).takeIf { it.start() }
    }

    /** Looks for a LoRa node on USB; returns false if there is none. */
    fun connectUsb(): Boolean {
        val core = _backend.value?.core ?: return false
        return (usb ?: UsbLoRa(this).also { usb = it }).attachOrRequest(core)
    }

    /** Panic wipe: identity, contacts, messages, stored packets, settings. */
    fun wipe(done: () -> Unit) {
        scope.launch {
            lock.withLock {
                ble?.stop()
                ble = null
                usb = null
                boardBle = null
                val b = _backend.value
                _backend.value = null
                runCatching { b?.wipe() }
                meshDir.deleteRecursively()
                settings.clear()
            }
            MeshService.stop(this@MeshApp)
            launch(Dispatchers.Main) { done() }
        }
    }

    companion object {
        val BLE_PERMISSIONS: Array<String> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_ADVERTISE)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }
}
