package com.zora.control

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.security.MessageDigest
import java.security.SecureRandom

private val Navy = Color(0xFF071321)
private val Panel = Color(0xFF102337)
private val PanelLight = Color(0xFF18334A)
private val Cyan = Color(0xFF42DDF5)
private val Muted = Color(0xFF91A5B8)
private val White = Color(0xFFF4FAFF)
private val Red = Color(0xFFFF647C)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { ZoraControlApp(this) }
    }
}

@Composable
private fun ZoraControlApp(context: Context) {
    val prefs = remember { context.getSharedPreferences("zora_control_secure_prefs", Context.MODE_PRIVATE) }
    var pinConfigured by remember { mutableStateOf(prefs.getString("pin_hash", null) != null) }
    var isLocked by remember { mutableStateOf(false) }
    var pinEntry by remember { mutableStateOf("") }
    var setupPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf("") }
    var selectedTab by remember { mutableStateOf(0) }
    var soundChoice by remember { mutableStateOf("Alarm lembut") }
    var flashOn by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf("Siap digunakan") }
    var showPinSettings by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val cameraManager = remember { context.getSystemService(Context.CAMERA_SERVICE) as CameraManager }
    val cameraId = remember { runCatching { cameraManager.cameraIdList.firstOrNull { id ->
        cameraManager.getCameraCharacteristics(id).get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
    } }.getOrNull() }
    var cameraPermissionGranted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        cameraPermissionGranted = granted
        if (!granted) statusMessage = "Izin kamera diperlukan untuk memakai flash"
    }

    fun setTorch(enabled: Boolean) {
        if (cameraId == null) {
            statusMessage = "Flash tidak tersedia di perangkat ini"
            return
        }
        if (!cameraPermissionGranted) {
            cameraPermission.launch(Manifest.permission.CAMERA)
            return
        }
        runCatching { cameraManager.setTorchMode(cameraId, enabled); flashOn = enabled }
            .onFailure { statusMessage = "Flash tidak dapat diaktifkan" }
    }

    fun playSelectedSound() {
        val tone = when (soundChoice) {
            "Nada peringatan" -> ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD
            "Nada notifikasi" -> ToneGenerator.TONE_PROP_ACK
            else -> ToneGenerator.TONE_CDMA_NETWORK_BUSY
        }
        runCatching {
            val generator = ToneGenerator(AudioManager.STREAM_ALARM, 85)
            generator.startTone(tone, 3500)
            scope.launch { delay(3700); generator.release() }
            statusMessage = "Suara diputar di perangkat ini"
        }.onFailure { statusMessage = "Audio tidak dapat diputar" }
    }

    fun savePin(pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = pinHash(pin, salt)
        prefs.edit().putString("pin_salt", salt.joinToString("") { "%02x".format(it) })
            .putString("pin_hash", hash).apply()
        pinConfigured = true
        setupPin = ""
        confirmPin = ""
        showPinSettings = false
        statusMessage = "PIN berhasil disimpan"
    }

    fun verifyPin(pin: String): Boolean {
        val saltHex = prefs.getString("pin_salt", null) ?: return false
        val savedHash = prefs.getString("pin_hash", null) ?: return false
        val salt = saltHex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        return MessageDigest.isEqual(pinHash(pin, salt).toByteArray(), savedHash.toByteArray())
    }

    BackHandler(enabled = isLocked) {
        // Keep the in-app lock screen visible while it is active.
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Cyan,
            onPrimary = Navy,
            background = Navy,
            surface = Panel,
            onSurface = White,
            secondary = Muted,
            error = Red
        )
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = Navy) {
            if (!pinConfigured) {
                PinSetupScreen(
                    title = "Buat PIN ZORA CONTROL",
                    subtitle = "Buat PIN 6 digit untuk mengamankan sesi kontrol aplikasi ini.",
                    pin = setupPin,
                    onPinChange = { setupPin = it.filter(Char::isDigit).take(6); pinError = "" },
                    confirmPin = confirmPin,
                    onConfirmChange = { confirmPin = it.filter(Char::isDigit).take(6); pinError = "" },
                    error = pinError,
                    onSave = {
                        when {
                            setupPin.length != 6 -> pinError = "PIN harus terdiri dari 6 digit"
                            setupPin != confirmPin -> pinError = "Konfirmasi PIN tidak sama"
                            else -> savePin(setupPin)
                        }
                    }
                )
            } else if (isLocked) {
                LockScreen(
                    pin = pinEntry,
                    onPinChange = { pinEntry = it.filter(Char::isDigit).take(6); pinError = "" },
                    error = pinError,
                    onUnlock = {
                        if (verifyPin(pinEntry)) {
                            isLocked = false
                            pinEntry = ""
                            pinError = ""
                            statusMessage = "Sesi kunci aplikasi dibuka"
                        } else {
                            pinEntry = ""
                            pinError = "PIN salah. Coba lagi."
                        }
                    }
                )
            } else {
                Dashboard(
                    selectedTab = selectedTab,
                    onTabChange = { selectedTab = it },
                    soundChoice = soundChoice,
                    onSoundChange = { soundChoice = it },
                    statusMessage = statusMessage,
                    flashOn = flashOn,
                    onLock = {
                        isLocked = true
                        pinEntry = ""
                        pinError = ""
                        statusMessage = "Sesi kunci aplikasi aktif"
                    },
                    onPlaySound = ::playSelectedSound,
                    onLockWithSound = {
                        isLocked = true
                        pinEntry = ""
                        pinError = ""
                        playSelectedSound()
                        statusMessage = "Sesi kunci aplikasi aktif · audio diputar"
                    },
                    onFlash = { setTorch(!flashOn) },
                    onBlink = {
                        if (!cameraPermissionGranted) cameraPermission.launch(Manifest.permission.CAMERA)
                        else scope.launch {
                            repeat(6) {
                                setTorch(true)
                                delay(250)
                                setTorch(false)
                                delay(250)
                            }
                            statusMessage = "Flash berkedip selesai"
                        }
                    },
                    onPinSettings = { showPinSettings = true }
                )
            }

            if (showPinSettings) {
                AlertDialog(
                    onDismissRequest = { showPinSettings = false; setupPin = ""; confirmPin = ""; pinError = "" },
                    containerColor = Panel,
                    title = { Text("Ganti PIN", color = White, fontWeight = FontWeight.Bold) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Verifikasi PIN lama sebelum membuat PIN baru.", color = Muted, fontSize = 13.sp)
                            var oldPin by remember { mutableStateOf("") }
                            OutlinedTextField(
                                value = oldPin, onValueChange = { oldPin = it.filter(Char::isDigit).take(6) },
                                label = { Text("PIN lama") }, visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                singleLine = true
                            )
                            OutlinedTextField(
                                value = setupPin, onValueChange = { setupPin = it.filter(Char::isDigit).take(6) },
                                label = { Text("PIN baru (6 digit)") }, visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                singleLine = true
                            )
                            OutlinedTextField(
                                value = confirmPin, onValueChange = { confirmPin = it.filter(Char::isDigit).take(6) },
                                label = { Text("Ulangi PIN baru") }, visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                singleLine = true
                            )
                            if (pinError.isNotBlank()) Text(pinError, color = Red, fontSize = 12.sp)
                            Button(onClick = {
                                when {
                                    !verifyPin(oldPin) -> pinError = "PIN lama salah"
                                    setupPin.length != 6 -> pinError = "PIN baru harus 6 digit"
                                    setupPin != confirmPin -> pinError = "Konfirmasi PIN tidak sama"
                                    else -> savePin(setupPin)
                                }
                            }, modifier = Modifier.fillMaxWidth()) { Text("Simpan PIN baru") }
                        }
                    },
                    confirmButton = {},
                    dismissButton = { TextButton(onClick = { showPinSettings = false }) { Text("Tutup") } }
                )
            }
        }
    }
}

private fun pinHash(pin: String, salt: ByteArray): String {
    val digest = MessageDigest.getInstance("SHA-256")
    digest.update(salt)
    return digest.digest(pin.toByteArray()).joinToString("") { "%02x".format(it) }
}

@Composable
private fun PinSetupScreen(
    title: String, subtitle: String, pin: String, onPinChange: (String) -> Unit,
    confirmPin: String, onConfirmChange: (String) -> Unit, error: String, onSave: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Panel, Navy))).padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Rounded.Shield, null, tint = Cyan, modifier = Modifier.size(58.dp))
        Spacer(Modifier.height(18.dp))
        Text(title, color = White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(subtitle, color = Muted, fontSize = 13.sp)
        Spacer(Modifier.height(24.dp))
        PinField("PIN 6 digit", pin, onPinChange)
        Spacer(Modifier.height(12.dp))
        PinField("Ulangi PIN", confirmPin, onConfirmChange)
        if (error.isNotBlank()) Text(error, color = Red, modifier = Modifier.padding(top = 8.dp))
        Spacer(Modifier.height(20.dp))
        Button(onClick = onSave, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("SIMPAN PIN") }
    }
}

@Composable
private fun LockScreen(pin: String, onPinChange: (String) -> Unit, error: String, onUnlock: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF10263B), Navy))).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(Icons.Rounded.Lock, null, tint = Cyan, modifier = Modifier.size(58.dp))
        Spacer(Modifier.height(22.dp))
        Text("HP ANDA TELAH DIKUNCI !", color = White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(8.dp))
        Text("MASUKAN PIN", color = Muted, letterSpacing = 2.sp, fontSize = 13.sp)
        Spacer(Modifier.height(22.dp))
        PinField("Masukkan PIN 6 digit", pin, onPinChange)
        if (error.isNotBlank()) Text(error, color = Red, modifier = Modifier.padding(top = 10.dp))
        Spacer(Modifier.height(18.dp))
        Button(onClick = onUnlock, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("BUKA SESI") }
        Spacer(Modifier.height(16.dp))
        Text("Mode kunci aplikasi · bukan penguncian sistem Android", color = Muted, fontSize = 11.sp)
    }
}

@Composable
private fun PinField(label: String, value: String, onValueChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = White, unfocusedTextColor = White,
            focusedBorderColor = Cyan, unfocusedBorderColor = PanelLight,
            focusedLabelColor = Cyan, unfocusedLabelColor = Muted
        )
    )
}

@Composable
private fun Dashboard(
    selectedTab: Int, onTabChange: (Int) -> Unit,
    soundChoice: String, onSoundChange: (String) -> Unit, statusMessage: String,
    flashOn: Boolean, onLock: () -> Unit, onPlaySound: () -> Unit,
    onLockWithSound: () -> Unit, onFlash: () -> Unit, onBlink: () -> Unit, onPinSettings: () -> Unit
) {
    Scaffold(
        containerColor = Navy,
        bottomBar = {
            NavigationBar(containerColor = Panel) {
                NavigationBarItem(selected = selectedTab == 0, onClick = { onTabChange(0) },
                    icon = { Icon(Icons.Rounded.Dashboard, null) }, label = { Text("Beranda") })
                NavigationBarItem(selected = selectedTab == 1, onClick = { onTabChange(1) },
                    icon = { Icon(Icons.Rounded.Devices, null) }, label = { Text("Perangkat") })
                NavigationBarItem(selected = selectedTab == 2, onClick = { onTabChange(2) },
                    icon = { Icon(Icons.Rounded.Settings, null) }, label = { Text("Pengaturan") })
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Column {
                        Text("ZORA CONTROL", color = White, fontSize = 23.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
                        Text("PUSAT KENDALI PERANGKAT", color = Muted, fontSize = 10.sp, letterSpacing = 1.5.sp)
                    }
                    Box(Modifier.size(42.dp).background(PanelLight, CircleShape), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Shield, null, tint = Cyan)
                    }
                }
            }
            if (selectedTab == 0 || selectedTab == 1) {
                item {
                    DeviceCard()
                }
            }
            if (selectedTab == 0) {
                item { SectionTitle("KONTROL CEPAT", "Aksi lokal pada perangkat ini") }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            ActionCard("Kunci aplikasi", Icons.Rounded.Lock, Modifier.weight(1f), onLock)
                            ActionCard("Ganti PIN", Icons.Rounded.Key, Modifier.weight(1f), onPinSettings)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            ActionCard("Putar suara", Icons.Rounded.VolumeUp, Modifier.weight(1f), onPlaySound)
                            ActionCard(if (flashOn) "Matikan flash" else "Flash", Icons.Rounded.FlashlightOn, Modifier.weight(1f), onFlash)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            ActionCard("Kunci + suara", Icons.Rounded.LockClock, Modifier.weight(1f), onLockWithSound)
                            ActionCard("Flash berkedip", Icons.Rounded.Bolt, Modifier.weight(1f), onBlink)
                        }
                    }
                }
                item {
                    Column(modifier = Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(18.dp)).padding(16.dp)) {
                        Text("PILIH SUARA", color = White, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        listOf("Alarm lembut", "Nada peringatan", "Nada notifikasi").forEach { choice ->
                            Row(Modifier.fillMaxWidth().clickable { onSoundChange(choice) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(selected = soundChoice == choice, onClick = { onSoundChange(choice) }, colors = RadioButtonDefaults.colors(selectedColor = Cyan))
                                Text(choice, color = White, fontSize = 14.sp)
                            }
                        }
                    }
                }
                item { StatusPanel(statusMessage) }
                item {
                    Text("Fitur jarak jauh seperti pairing, lokasi, dan kendali perangkat lain akan aktif setelah backend serta ZORA AGENT disiapkan.", color = Muted, fontSize = 12.sp)
                }
            } else if (selectedTab == 1) {
                item { SectionTitle("PERANGKAT TERHUBUNG", "Daftar perangkat akan muncul setelah pairing") }
                item { EmptyDevicePanel() }
            } else {
                item { SectionTitle("PENGATURAN KEAMANAN", "Kelola keamanan aplikasi") }
                item { ActionCard("Ganti PIN keamanan", Icons.Rounded.Password, Modifier.fillMaxWidth(), onPinSettings) }
                item { StatusPanel("PIN disimpan sebagai hash + salt di penyimpanan lokal aplikasi.") }
                item { Text("Untuk penguncian perangkat secara penuh, Android memerlukan enrollment resmi Device Owner dan mekanisme pemulihan oleh pemilik perangkat.", color = Muted, fontSize = 12.sp) }
            }
        }
    }
}

@Composable
private fun DeviceCard() {
    Column(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(PanelLight, Panel)), RoundedCornerShape(22.dp)).border(1.dp, Color.White.copy(alpha = .07f), RoundedCornerShape(22.dp)).padding(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).background(Navy.copy(alpha = .7f), RoundedCornerShape(15.dp)), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Smartphone, null, tint = Cyan, modifier = Modifier.size(26.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Perangkat ini", color = White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text("ZORA CONTROL · Lokal", color = Muted, fontSize = 12.sp)
            }
            Surface(color = Color(0xFF174B42), shape = CircleShape) {
                Text("AKTIF", color = Color(0xFF8AF0C5), fontSize = 10.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp), fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Metric("Mode", "Lokal")
            Metric("Koneksi", "Belum dipair")
            Metric("PIN", "Aktif")
        }
    }
}

@Composable
private fun Metric(label: String, value: String) {
    Column {
        Text(label, color = Muted, fontSize = 11.sp)
        Text(value, color = White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
    }
}

@Composable
private fun SectionTitle(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, color = White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Text(subtitle, color = Muted, fontSize = 12.sp)
    }
}

@Composable
private fun ActionCard(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        modifier = modifier.heightIn(min = 92.dp).clickable(onClick = onClick),
        color = Panel,
        shape = RoundedCornerShape(18.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = .06f))
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(icon, null, tint = Cyan, modifier = Modifier.size(23.dp))
            Text(title, color = White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun StatusPanel(message: String) {
    Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(16.dp)).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.Info, null, tint = Cyan)
        Spacer(Modifier.width(10.dp))
        Column {
            Text("STATUS AKTIVITAS", color = Muted, fontSize = 10.sp, letterSpacing = 1.sp)
            Text(message, color = White, fontSize = 12.sp)
        }
    }
}

@Composable
private fun EmptyDevicePanel() {
    Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(18.dp)).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Rounded.DevicesOther, null, tint = Cyan, modifier = Modifier.size(36.dp))
        Spacer(Modifier.height(10.dp))
        Text("Belum ada perangkat dipasangkan", color = White, fontWeight = FontWeight.Bold)
        Text("Pairing aman akan ditambahkan pada tahap integrasi ZORA AGENT.", color = Muted, fontSize = 12.sp)
    }
}
