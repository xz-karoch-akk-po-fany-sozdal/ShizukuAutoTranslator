package com.example.shizukutranslator

import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.example.shizukutranslator.model.AppInfo
import com.example.shizukutranslator.service.TranslationAccessibilityService
import com.example.shizukutranslator.shizuku.ShizukuHelper
import com.example.shizukutranslator.translator.TranslationManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku

class MainActivity : ComponentActivity() {

    private val shizukuPermissionCode = 1001
    private var shizukuGrantedState = mutableStateOf(false)

    private val permissionListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        if (requestCode == shizukuPermissionCode) {
            shizukuGrantedState.value = grantResult == PackageManager.PERMISSION_GRANTED
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Shizuku.addRequestPermissionResultListener(permissionListener)
        shizukuGrantedState.value = ShizukuHelper.hasPermission()

        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    MainScreen(
                        isShizukuGranted = shizukuGrantedState.value,
                        onRequestShizuku = {
                            if (ShizukuHelper.isShizukuAvailable()) {
                                ShizukuHelper.requestPermission(shizukuPermissionCode)
                            } else {
                                Toast.makeText(
                                    this,
                                    "Служба Shizuku не запущена! Запустите Shizuku и повторите.",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        },
                        onRefreshShizuku = {
                            shizukuGrantedState.value = ShizukuHelper.hasPermission()
                        }
                    )
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        Shizuku.removeRequestPermissionResultListener(permissionListener)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    isShizukuGranted: Boolean,
    onRequestShizuku: () -> Unit,
    onRefreshShizuku: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var appsList by remember { mutableStateOf<List<AppInfo>>(emptyList()) }
    var searchQuery by remember { mutableStateOf("") }
    var showSystemApps by remember { mutableStateOf(false) }
    var isModelReady by remember { mutableStateOf(false) }
    var isDownloadingModel by remember { mutableStateOf(false) }
    var isServiceActive by remember { mutableStateOf(TranslationAccessibilityService.isTranslationActive) }
    var statusLog by remember { mutableStateOf("Готов к работе") }

    // Загрузка списка установленных приложений
    LaunchedEffect(showSystemApps) {
        withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val installed = pm.getInstalledApplications(PackageManager.GET_META_DATA)
            val mapped = installed.mapNotNull { appInfo ->
                val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                if (!showSystemApps && isSystem) return@mapNotNull null
                if (appInfo.packageName == context.packageName) return@mapNotNull null

                AppInfo(
                    name = pm.getApplicationLabel(appInfo).toString(),
                    packageName = appInfo.packageName,
                    icon = pm.getApplicationIcon(appInfo),
                    isSystem = isSystem,
                    isSelected = TranslationAccessibilityService.targetPackages.contains(appInfo.packageName)
                )
            }.sortedBy { it.name.lowercase() }
            appsList = mapped
        }
    }

    // Проверка и загрузка модели ML Kit
    LaunchedEffect(Unit) {
        isDownloadingModel = true
        statusLog = "Загрузка офлайн-словаря (EN -> RU)..."
        val res = TranslationManager.ensureModelDownloaded()
        isDownloadingModel = false
        if (res.isSuccess) {
            isModelReady = true
            statusLog = "Языковая модель ML Kit готова"
        } else {
            statusLog = "Ошибка загрузки словаря: ${res.exceptionOrNull()?.message}"
        }
    }

    val filteredApps = appsList.filter {
        it.name.contains(searchQuery, ignoreCase = true) ||
                it.packageName.contains(searchQuery, ignoreCase = true)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Shizuku АвтоПереводчик") },
                actions = {
                    IconButton(onClick = onRefreshShizuku) {
                        Icon(Icons.Default.Refresh, contentDescription = "Обновить статус")
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 16.dp)
        ) {
            // Карточка статуса Shizuku
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (isShizukuGranted)
                        MaterialTheme.colorScheme.primaryContainer
                    else
                        MaterialTheme.colorScheme.errorContainer
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .padding(12.dp)
                        .fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = if (isShizukuGranted) Icons.Default.CheckCircle else Icons.Default.Warning,
                            contentDescription = null
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = if (isShizukuGranted) "Shizuku подключен" else "Нет доступа к Shizuku",
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = statusLog,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                    if (!isShizukuGranted) {
                        Button(onClick = onRequestShizuku) {
                            Text("Выдать права")
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Кнопка запуска автоперевода через Shizuku
            Button(
                onClick = {
                    val selectedPkgs = appsList.filter { it.isSelected }.map { it.packageName }.toSet()
                    if (selectedPkgs.isEmpty()) {
                        Toast.makeText(context, "Выберите хотя бы одно приложение!", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    if (!isShizukuGranted) {
                        Toast.makeText(context, "Сначала выдайте права Shizuku!", Toast.LENGTH_SHORT).show()
                        return@Button
                    }

                    scope.launch(Dispatchers.IO) {
                        val success = ShizukuHelper.enableAccessibilityService(
                            context.packageName,
                            "com.example.shizukutranslator.service.TranslationAccessibilityService"
                        )
                        withContext(Dispatchers.Main) {
                            if (success) {
                                TranslationAccessibilityService.targetPackages = selectedPkgs
                                isServiceActive = !isServiceActive
                                TranslationAccessibilityService.isTranslationActive = isServiceActive
                                statusLog = if (isServiceActive) {
                                    "Перевод активен для ${selectedPkgs.size} прил."
                                } else {
                                    "Перевод приостановлен"
                                }
                            } else {
                                statusLog = "Не удалось активировать службу через Shizuku"
                            }
                        }
                    }
                },
                enabled = isModelReady && !isDownloadingModel,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    if (isServiceActive) "Остановить автоперевод"
                    else "Русифицировать выбранные (${appsList.count { it.isSelected }})"
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Поиск и фильтр системных приложений
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("Поиск приложения...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Checkbox(
                    checked = showSystemApps,
                    onCheckedChange = { showSystemApps = it }
                )
                Text("Показывать системные приложения")
            }

            // Список приложений
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(filteredApps, key = { it.packageName }) { app ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                appsList = appsList.map {
                                    if (it.packageName == app.packageName) it.copy(isSelected = !it.isSelected)
                                    else it
                                }
                            }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        app.icon?.let { drawable ->
                            Image(
                                bitmap = drawable.toBitmap(48, 48).asImageBitmap(),
                                contentDescription = null,
                                modifier = Modifier.size(40.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = app.name, fontWeight = FontWeight.Medium)
                            Text(
                                text = app.packageName,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Checkbox(
                            checked = app.isSelected,
                            onCheckedChange = { checked ->
                                appsList = appsList.map {
                                    if (it.packageName == app.packageName) it.copy(isSelected = checked)
                                    else it
                                }
                            }
                        )
                    }
                    HorizontalDivider()
                }
            }
        }
    }
}
