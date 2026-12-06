package com.example.shizukutranslator.shizuku

import android.content.pm.PackageManager
import rikka.shizuku.Shizuku
import java.io.BufferedReader
import java.io.InputStreamReader

object ShizukuHelper {

    fun isShizukuAvailable(): Boolean {
        return try {
            Shizuku.pingBinder()
        } catch (e: Exception) {
            false
        }
    }

    fun hasPermission(): Boolean {
        return try {
            if (!isShizukuAvailable()) return false
            if (Shizuku.isPreV11()) false
            else Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        } catch (e: Exception) {
            false
        }
    }

    fun requestPermission(requestCode: Int) {
        if (isShizukuAvailable() && !hasPermission()) {
            Shizuku.requestPermission(requestCode)
        }
    }

    /**
     * Выполняет shell-команду с правами Shizuku (ADB / Root)
     */
    fun executeShellCommand(command: String): Pair<Int, String> {
        if (!hasPermission()) return Pair(-1, "Нет прав Shizuku")
        return try {
            val process = Shizuku.newProcess(arrayOf("sh", "-c", command), null, null)
            val reader = BufferedReader(InputStreamReader(process.inputStream))
            val errorReader = BufferedReader(InputStreamReader(process.errorStream))
            val output = StringBuilder()
            var line: String?
            while (reader.readLine().also { line = it } != null) {
                output.append(line).append("\n")
            }
            while (errorReader.readLine().also { line = it } != null) {
                output.append(line).append("\n")
            }
            val exitCode = process.waitFor()
            Pair(exitCode, output.toString().trim())
        } catch (e: Exception) {
            Pair(-1, "Ошибка выполнения: ${e.message}")
        }
    }

    /**
     * Автоматически включает AccessibilityService через Shizuku без перехода в системные настройки
     */
    fun enableAccessibilityService(packageName: String, serviceClassName: String): Boolean {
        val fullServiceName = "$packageName/$serviceClassName"
        val (_, currentServices) = executeShellCommand("settings get secure enabled_accessibility_services")
        val cleaned = currentServices.replace("null", "").trim()

        val newServices = if (cleaned.isEmpty()) {
            fullServiceName
        } else if (!cleaned.contains(fullServiceName)) {
            "$cleaned:$fullServiceName"
        } else {
            cleaned
        }

        val (code1, _) = executeShellCommand("settings put secure enabled_accessibility_services \"$newServices\"")
        val (code2, _) = executeShellCommand("settings put secure accessibility_enabled 1")
        return code1 == 0 && code2 == 0
    }
}
