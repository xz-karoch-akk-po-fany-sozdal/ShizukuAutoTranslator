package com.example.shizukutranslator.shizuku

import android.content.Context
import android.content.pm.PackageManager
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuRemoteProcess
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
        if (!isShizukuAvailable()) return false
        return if (Shizuku.isPreV11()) {
            false
        } else {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }
    }

    fun requestPermission(requestCode: Int) {
        if (isShizukuAvailable() && !hasPermission()) {
            Shizuku.requestPermission(requestCode)
        }
    }

    fun runShellCommand(command: String): String {
        if (!hasPermission()) return "Ошибка: нет прав Shizuku"
        return try {
            val method = Shizuku::class.java.getDeclaredMethod(
                "newProcess",
                Array<String>::class.java,
                Array<String>::class.java,
                String::class.java
            )
            method.isAccessible = true
            val process = method.invoke(
                null,
                arrayOf("sh", "-c", command),
                null,
                null
            ) as ShizukuRemoteProcess

            val output = BufferedReader(InputStreamReader(process.inputStream)).use { it.readText() }
            val error = BufferedReader(InputStreamReader(process.errorStream)).use { it.readText() }
            process.waitFor()
            if (output.isNotEmpty()) output else error
        } catch (e: Exception) {
            "Ошибка выполнения: ${e.message}"
        }
    }

    fun enableAccessibilityService(context: Context, serviceClass: Class<*>): Boolean {
        return enableAccessibilityService(context.packageName, serviceClass.name)
    }

    fun enableAccessibilityService(packageName: String, serviceClassName: String): Boolean {
        val serviceName = "$packageName/$serviceClassName"
        val currentServices = runShellCommand("settings get secure enabled_accessibility_services").trim()

        val newServices = when {
            currentServices.isEmpty() || currentServices == "null" -> serviceName
            currentServices.contains(serviceName) -> currentServices
            else -> "$currentServices:$serviceName"
        }

        runShellCommand("settings put secure enabled_accessibility_services $newServices")
        runShellCommand("settings put secure accessibility_enabled 1")

        val check = runShellCommand("settings get secure enabled_accessibility_services")
        return check.contains(serviceName)
    }
}
