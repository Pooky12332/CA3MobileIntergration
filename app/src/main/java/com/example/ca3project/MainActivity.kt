package com.example.ca3project

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.random.Random
import kotlinx.coroutines.delay

data class Reading(val time: String, val temp: Float)

// mutableStateListOf means the screens update when a reading is added
val readings = mutableStateListOf(
    Reading("08:30", 5.0f),
    Reading("09:30", 5.3f),
    Reading("10:30", 6.2f),
    Reading("11:00", 9.6f),
    Reading("11:30", 12.4f),
    Reading("12:00", 9.1f),
    Reading("12:30", 7.1f),
    Reading("13:30", 5.8f),
    Reading("14:30", 5.2f)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Android 13+ needs the user to allow notifications
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 0)
        }

        setContent {
            var darkMode by rememberSaveable { mutableStateOf(false) }

            MaterialTheme(colorScheme = if (darkMode) darkColorScheme() else lightColorScheme()) {
                App(darkMode, { darkMode = it })
            }
        }
    }
}

fun inRange(temp: Float) = temp >= 2 && temp <= 8

// fake reading: the last temperature plus a small random change
fun newReading(): Reading {
    val change = Random.nextFloat() * 3f - 1.5f
    val temp = (readings.last().temp + change).coerceIn(0f, 14f)
    val time = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
    return Reading(time, Math.round(temp * 10) / 10f)
}

// returns false if the user has not allowed notifications
fun sendAlert(context: Context, title: String, text: String): Boolean {
    if (Build.VERSION.SDK_INT >= 33 &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
        != PackageManager.PERMISSION_GRANTED
    ) {
        return false
    }

    val manager = context.getSystemService(NotificationManager::class.java)

    // Android 8+ needs a channel to put notifications in
    if (Build.VERSION.SDK_INT >= 26) {
        val channel = NotificationChannel(
            "temp_alerts", "Temperature alerts", NotificationManager.IMPORTANCE_HIGH
        )
        manager.createNotificationChannel(channel)
    }

    val notification = NotificationCompat.Builder(context, "temp_alerts")
        .setSmallIcon(android.R.drawable.ic_dialog_alert)
        .setContentTitle(title)
        .setContentText(text)
        .setAutoCancel(true)
        .build()

    // a different id each time so alerts stack up instead of replacing each other
    manager.notify(System.currentTimeMillis().toInt(), notification)
    return true
}

@OptIn(ExperimentalMaterial3Api::class)
@Preview
@Composable
fun App(darkMode: Boolean = false, onDarkModeChange: (Boolean) -> Unit = {}) {
    var page by rememberSaveable { mutableStateOf("dashboard") }
    var loggedIn by rememberSaveable { mutableStateOf(true) }

    val context = LocalContext.current

    // add a new reading every 30 seconds
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            val reading = newReading()
            val wasInRange = inRange(readings.last().temp)
            readings.add(reading)

            // notify when the temperature first goes out of range
            if (wasInRange && !inRange(reading.temp)) {
                val side = if (reading.temp > 8) "above 8°C" else "below 2°C"
                sendAlert(context, "Temperature alert", "Insulin is ${reading.temp}°C, $side")
            }
        }
    }

    if (!loggedIn) {
        Login(onLogin = {
            loggedIn = true
            page = "dashboard"
        })
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("SmartMed") },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary
                )
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = page == "dashboard",
                    onClick = { page = "dashboard" },
                    icon = { Text("🌡️") },
                    label = { Text("Dashboard") }
                )
                NavigationBarItem(
                    selected = page == "history",
                    onClick = { page = "history" },
                    icon = { Text("📋") },
                    label = { Text("History") }
                )
                NavigationBarItem(
                    selected = page == "alerts",
                    onClick = { page = "alerts" },
                    icon = { Text("🔔") },
                    label = { Text("Alerts") }
                )
                NavigationBarItem(
                    selected = page == "settings",
                    onClick = { page = "settings" },
                    icon = { Text("⚙️") },
                    label = { Text("Settings") }
                )
            }
        }
    ) { padding ->
        val modifier = Modifier.padding(padding)

        if (page == "dashboard") {
            Dashboard(modifier)
        } else if (page == "history") {
            History(modifier)
        } else if (page == "alerts") {
            Alerts(modifier)
        } else {
            Settings(darkMode, onDarkModeChange, { loggedIn = false }, modifier)
        }
    }
}

@Composable
fun Login(onLogin: () -> Unit) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("SmartMed", fontSize = 32.sp)
            Spacer(Modifier.height(24.dp))

            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                label = { Text("Email") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Password") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(16.dp))

            // no real login yet, this just opens the app
            Button(onClick = onLogin, modifier = Modifier.fillMaxWidth()) {
                Text("Log in")
            }
        }
    }
}

@Composable
fun Dashboard(modifier: Modifier = Modifier) {
    Column(modifier
        .fillMaxSize()
        .verticalScroll(rememberScrollState())
        .padding(16.dp)
    ) {
        CurrentReading(readings.last())
        Spacer(Modifier.height(24.dp))
        Graph()
        Spacer(Modifier.height(24.dp))

        Text("Recent flags", fontSize = 20.sp)
        for (reading in readings.reversed()) {
            if (!inRange(reading.temp)) {
                ReadingCard(reading)
            }
        }
    }
}

@Composable
fun History(modifier: Modifier = Modifier) {
    Column(modifier
        .fillMaxSize()
        .verticalScroll(rememberScrollState())
        .padding(16.dp)
    ) {
        Text("Readings", fontSize = 20.sp)
        for (reading in readings.reversed()) {
            ReadingCard(reading)
        }
    }
}

@Composable
fun Alerts(modifier: Modifier = Modifier) {
    Column(modifier
        .fillMaxSize()
        .verticalScroll(rememberScrollState())
        .padding(16.dp)
    ) {
        Text("Alerts", fontSize = 20.sp)
        // an alert is any reading outside the safe range
        for (reading in readings.reversed()) {
            if (!inRange(reading.temp)) {
                AlertCard(reading)
            }
        }
    }
}

@Composable
fun Settings(
    darkMode: Boolean,
    onDarkModeChange: (Boolean) -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    Column(modifier
        .fillMaxSize()
        .verticalScroll(rememberScrollState())
        .padding(16.dp)
    ) {
        Text("Settings", fontSize = 20.sp)

        SettingRow("Dark mode") {
            Switch(checked = darkMode, onCheckedChange = onDarkModeChange)
        }
        SettingRow("Test alert") {
            Button(onClick = {
                val sent = sendAlert(context, "Test alert", "This is a test. Real alerts will look like this.")
                if (!sent) {
                    Toast.makeText(context, "Notifications are turned off for this app", Toast.LENGTH_LONG).show()
                }
            }) { Text("Send") }
        }
        SettingRow("Logged in") {
            Button(onClick = onLogout) { Text("Log out") }
        }
    }
}

@Composable
fun SettingRow(label: String, control: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label)
            control()
        }
    }
}

@Composable
fun CurrentReading(reading: Reading) {
    Card(Modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Insulin - ${reading.time}")
            Text("${reading.temp}°C", fontSize = 56.sp)
            Text(if (inRange(reading.temp)) "Within range (2-8°C)" else "Out of range!")
        }
    }
}

@Composable
fun Graph() {
    // only graph the 20 newest readings so it stays readable
    val shown = readings.takeLast(20)

    Text("Temperature history (0-14°C)")

    Canvas(Modifier.fillMaxWidth().height(180.dp).padding(8.dp)) {
        val gap = size.width / (shown.size - 1)

        fun getY(temp: Float) = size.height - (temp / 14f) * size.height

        // lines showing the safe range
        drawLine(Color.Gray, Offset(0f, getY(2f)), Offset(size.width, getY(2f)))
        drawLine(Color.Gray, Offset(0f, getY(8f)), Offset(size.width, getY(8f)))

        for (i in 0 until shown.size - 1) {
            drawLine(
                Color.Blue,
                Offset(i * gap, getY(shown[i].temp)),
                Offset((i + 1) * gap, getY(shown[i + 1].temp)),
                strokeWidth = 5f
            )
        }

        for (i in shown.indices) {
            val colour = if (inRange(shown[i].temp)) Color.Blue else Color.Red
            drawCircle(colour, 10f, Offset(i * gap, getY(shown[i].temp)))
        }
    }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(shown.first().time)
        Text(shown.last().time)
    }
}

@Composable
fun ReadingCard(reading: Reading) {
    Card(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(reading.time)
            val colour = if (inRange(reading.temp)) Color.Unspecified else Color.Red
            Text("${reading.temp}°C", color = colour)
        }
    }
}

@Composable
fun AlertCard(reading: Reading) {
    Card(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(reading.time)
            Text("${reading.temp}°C", color = Color.Red)
            Text("Resolved")
        }
    }
}