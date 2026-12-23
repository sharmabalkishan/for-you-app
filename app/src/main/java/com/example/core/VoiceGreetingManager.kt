package com.example.core

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import android.util.Log
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class VoiceGreetingManager(context: Context) {
    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null
    private var isReady = false
    private var pendingSpeech: Pair<String, String>? = null
    private var hasPlayedAppOpen = false
    private var hasCheckedScheduledSlot = false
    private var lastPostTapAt = 0L

    private val femaleHints = listOf("end", "sfg", "female", "woman", "inf", "ene", "hia", "f")
    private val maleHints = listOf("enc", "eng", "male", "man", "inm", "hib", "d", "m")

    init {
        try {
            tts = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    isReady = true
                    tts?.language = Locale.forLanguageTag("hi-IN")
                    pendingSpeech?.let { (text, gender) ->
                        pendingSpeech = null
                        speakRaw(text, gender)
                    }
                } else {
                    Log.w(TAG, "TextToSpeech init status: $status")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Unable to initialize TextToSpeech", e)
        }
    }

    fun playAppOpenGreetingIfNeeded(name: String, gender: String, enabled: Boolean) {
        // Personalized "Love you, <name>" voice greeting intentionally removed.
    }

    /**
     * Checks Asia/Kolkata morning (9:00 AM+) / night (9:00 PM+) slot and plays AT MOST ONCE per user per date & slot.
     * Persists slot key in Firestore `/users/{uid}/greetingHistory/{slotKey}` so app restarts never replay.
     */
    suspend fun playScheduledGreetingIfUnplayed(
        db: FirebaseFirestore,
        uid: String,
        gender: String,
        scheduleEnabled: Boolean,
        muted: Boolean
    ): String? {
        if (!scheduleEnabled || muted || hasCheckedScheduledSlot || uid.isBlank()) return null
        hasCheckedScheduledSlot = true

        val slotInfo = currentIstSlot() ?: return null
        val (slotKey, slotType, dateKey) = slotInfo
        val ref = db.collection("users").document(uid).collection("greetingHistory").document(slotKey)
        return try {
            if (ref.get().await().exists()) return null
            val phrase = scheduledGreetingText(gender = gender, slotType = slotType)
            ref.set(
                mapOf(
                    "slotKey" to slotKey,
                    "slotType" to slotType,
                    "dateKey" to dateKey,
                    "phrase" to phrase,
                    "playedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            speakText(phrase, gender)
            phrase
        } catch (e: Exception) {
            Log.w(TAG, "Scheduled greeting check skipped: ${e.message}")
            null
        }
    }

    fun playPostTapGreeting(viewerName: String, viewerGender: String, enabled: Boolean) {
        // Personalized "Love you, <name>" post-tap voice greeting intentionally removed.
    }

    fun speakText(phrase: String, userGender: String) {
        val clean = phrase.trim().ifBlank { return }
        if (!isReady) {
            pendingSpeech = clean to userGender
            return
        }
        speakRaw(clean, userGender)
    }

    private fun speakRaw(phrase: String, userGender: String) {
        val engine = tts ?: return
        try {
            val wantFemale = userGender.equals("Boy", ignoreCase = true)
            val useHindi = phrase.contains("jaan", ignoreCase = true) || phrase.contains("khoobsurat", ignoreCase = true)
            val chosenVoice = pickIndianVoice(engine, wantFemale, preferHindi = useHindi)
            if (chosenVoice != null) {
                engine.voice = chosenVoice
                engine.setPitch(if (wantFemale) 1.05f else 0.94f)
            } else {
                engine.language = Locale.forLanguageTag(if (useHindi) "hi-IN" else "en-IN")
                engine.setPitch(if (wantFemale) 1.18f else 0.84f)
            }
            engine.setSpeechRate(0.9f)
            val spokenText = phrase.replace("❤️", "").trim()
            engine.speak(spokenText, TextToSpeech.QUEUE_FLUSH, null, "foryou_${System.currentTimeMillis()}")
        } catch (e: Exception) {
            Log.e(TAG, "Error playing voice greeting", e)
        }
    }

    private fun pickIndianVoice(engine: TextToSpeech, wantFemale: Boolean, preferHindi: Boolean): Voice? {
        val voices = engine.voices ?: return null
        val indianVoices = voices.filter { voice ->
            val loc = voice.locale
            loc.country.equals("IN", ignoreCase = true) &&
                (loc.language.equals("en", ignoreCase = true) || loc.language.equals("hi", ignoreCase = true))
        }.ifEmpty {
            voices.filter { it.locale.language.equals("en", ignoreCase = true) }
        }
        if (indianVoices.isEmpty()) return null

        val preferred = if (preferHindi) {
            indianVoices.filter { it.locale.language.equals("hi", ignoreCase = true) }
                .ifEmpty { indianVoices }
        } else {
            indianVoices.filter { it.locale.language.equals("en", ignoreCase = true) }
                .ifEmpty { indianVoices }
        }

        val targetHints = if (wantFemale) femaleHints else maleHints
        val match = preferred.firstOrNull { voice ->
            val lower = voice.name.lowercase(Locale.ROOT)
            targetHints.any { hint ->
                if (hint.length == 1) lower.endsWith("-$hint") || lower.contains("-$hint-")
                else lower.contains(hint)
            }
        }
        return match ?: preferred.firstOrNull()
    }

    fun resetSessionFlag() {
        hasPlayedAppOpen = false
        hasCheckedScheduledSlot = false
    }

    fun shutdown() {
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {
        }
        tts = null
        isReady = false
    }

    companion object {
        private const val TAG = "VoiceGreeting"

        fun scheduledGreetingText(gender: String, slotType: String): String {
            val isGirl = gender.equals("Girl", ignoreCase = true)
            return if (slotType == "morning") {
                if (isGirl) "Good morning jaan! ❤️ Uth gayi meri princess? Tumhara din bahut khoobsurat ho."
                else "Good morning jaan! ❤️ Uth gaye mere hero? Tumhara din bahut khoobsurat ho."
            } else {
                if (isGirl) "Good night jaan! ❤️ Apna khayal rakhna, sweet dreams meri princess."
                else "Good night jaan! ❤️ Apna khayal rakhna, sweet dreams mere hero."
            }
        }

        /**
         * Morning: 09:00–20:59 IST -> YYYY_MM_DD_morning
         * Night:   21:00–08:59 IST -> YYYY_MM_DD_night (uses previous date if before 09:00)
         */
        fun currentIstSlot(): Triple<String, String, String>? {
            val tz = TimeZone.getTimeZone("Asia/Kolkata")
            val cal = Calendar.getInstance(tz)
            val hour = cal.get(Calendar.HOUR_OF_DAY)
            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = tz }
            return if (hour in 9..20) {
                val dateKey = fmt.format(cal.time)
                Triple("${dateKey.replace("-", "_")}_morning", "morning", dateKey)
            } else {
                if (hour < 9) cal.add(Calendar.DAY_OF_MONTH, -1)
                val dateKey = fmt.format(cal.time)
                Triple("${dateKey.replace("-", "_")}_night", "night", dateKey)
            }
        }

        fun formatSlotBadge(): String {
            val slot = currentIstSlot() ?: return "Morning / Night"
            return if (slot.second == "morning") "Morning (9:00 AM IST)" else "Night (9:00 PM IST)"
        }
    }
}
