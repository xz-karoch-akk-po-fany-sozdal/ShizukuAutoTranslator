package com.example.shizukutranslator.translator

import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.tasks.await
import java.util.concurrent.ConcurrentHashMap

object TranslationManager {
    private val cache = ConcurrentHashMap<String, String>()
    private val translators = ConcurrentHashMap<String, Translator>()
    private val languageIdentifier = LanguageIdentification.getClient()

    private val technicalRegex = Regex("^(https?://.*|[0-9\\s.,:;!?@#\$%^&*()_+=\\-/\\\\]+|.*%[sdfl].*)$")

       suspend fun ensureModelDownloaded(): Result<Unit> = runCatching {
        val enRu = getOrCreateTranslator(TranslateLanguage.ENGLISH)
        val conditions = DownloadConditions.Builder().build()
        enRu.downloadModelIfNeeded(conditions).await()
    }


    fun shouldTranslate(text: String): Boolean {
        val cleanText = text.trim()
        if (cleanText.length < 2) return false
        if (technicalRegex.matches(cleanText)) return false
        return cleanText.any { it.isLetter() }
    }

    suspend fun translateToRussian(text: String): String {
        val cleanText = text.trim()
        if (!shouldTranslate(cleanText)) return text

        cache[cleanText]?.let { return it }

        return try {
            val langCode = languageIdentifier.identifyLanguage(cleanText).await()
            if (langCode == "und" || langCode == "ru") {
                return text
            }

            val mlKitLang = TranslateLanguage.fromLanguageTag(langCode) ?: TranslateLanguage.ENGLISH
            val translator = getOrCreateTranslator(mlKitLang)
            translator.downloadModelIfNeeded(DownloadConditions.Builder().build()).await()

            val result = translator.translate(cleanText).await()
            cache[cleanText] = result
            result
        } catch (e: Exception) {
            text
        }
    }

    private fun getOrCreateTranslator(sourceLang: String): Translator {
        return translators.getOrPut(sourceLang) {
            val options = TranslatorOptions.Builder()
                .setSourceLanguage(sourceLang)
                .setTargetLanguage(TranslateLanguage.RUSSIAN)
                .build()
            Translation.getClient(options)
        }
    }
}
