package com.example.audio

import android.content.Context
import android.speech.tts.TextToSpeech
import com.example.i18n.AppLanguage
import java.util.Locale

/**
 * Dynamic live match commentary powered by Android TextToSpeech with English and Arabic support.
 */
class CommentaryEngine(context: Context) : TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var isReady = false
    private var currentLanguage: AppLanguage = AppLanguage.EN

    @Volatile
    var enabled: Boolean = true

    private var lastLineTimeMs = 0L

    init {
        runCatching {
            tts = TextToSpeech(context.applicationContext, this)
        }
    }

    override fun onInit(status: Int) {
        isReady = (status == TextToSpeech.SUCCESS)
        if (isReady) {
            applyLanguage(currentLanguage)
            tts?.setSpeechRate(1.12f)
            tts?.setPitch(1.02f)
        }
    }

    fun setLanguage(language: AppLanguage) {
        currentLanguage = language
        if (isReady) {
            applyLanguage(language)
        }
    }

    private fun applyLanguage(language: AppLanguage) {
        val locale = if (language == AppLanguage.AR) Locale("ar") else Locale.US
        runCatching {
            tts?.language = locale
        }
    }

    fun announceKickoff(home: String, away: String) {
        val line = if (currentLanguage == AppLanguage.AR) {
            "أهلاً بكم في ملعب كراس أرينا! انطلاق المباراة بين $home و $away."
        } else {
            "Welcome to Kras Arena! We are underway between $home and $away."
        }
        speak(line, priority = true)
    }

    fun announceGoal(scorer: String, teamName: String) {
        val line = if (currentLanguage == AppLanguage.AR) {
            "جووول! هدف رائع يسجله $scorer لصالح $teamName!"
        } else {
            "Goal! What a clinical finish by $scorer for $teamName!"
        }
        speak(line, priority = true)
    }

    fun announceSave() {
        val line = if (currentLanguage == AppLanguage.AR) {
            "تصدي مذهل من حارس المرمى!"
        } else {
            "Brilliant save by the goalkeeper!"
        }
        speak(line, priority = false)
    }

    fun announceFoul(cardType: String?) {
        val line = when {
            cardType == "RED" && currentLanguage == AppLanguage.AR -> "بطاقة حمراء! طرد مباشر من الحكم!"
            cardType == "RED" -> "Red card! The referee sends him off!"
            cardType == "YELLOW" && currentLanguage == AppLanguage.AR -> "تدخل قوي وبطاقة صفراء من الحكم."
            cardType == "YELLOW" -> "Strong challenge and the referee shows a yellow card."
            currentLanguage == AppLanguage.AR -> "صافرة الحكم وخطأ لصالح الفريق."
            else -> "Whistle blown, free kick awarded."
        }
        speak(line, priority = cardType != null)
    }

    fun announceOffside() {
        val line = if (currentLanguage == AppLanguage.AR) {
            "راية مرفوعة، حالة تسلل."
        } else {
            "Flag is up, caught offside."
        }
        speak(line, priority = false)
    }

    fun announceHalftime(homeScore: Int, awayScore: Int) {
        val line = if (currentLanguage == AppLanguage.AR) {
            "نهاية الشوط الأول والنتيجة $homeScore مقابل $awayScore."
        } else {
            "Half time at Kras Arena, the score stands at $homeScore to $awayScore."
        }
        speak(line, priority = true)
    }

    fun announceFulltime(home: String, homeScore: Int, away: String, awayScore: Int) {
        val line = if (currentLanguage == AppLanguage.AR) {
            "صافرة النهاية! $home $homeScore، $away $awayScore."
        } else {
            "Full time! $home $homeScore, $away $awayScore."
        }
        speak(line, priority = true)
    }

    private fun speak(text: String, priority: Boolean) {
        if (!enabled || !isReady) return
        val now = System.currentTimeMillis()
        if (!priority && now - lastLineTimeMs < 3200L) return
        lastLineTimeMs = now
        val mode = if (priority) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
        runCatching {
            tts?.speak(text, mode, null, "kras_$now")
        }
    }

    fun shutdown() {
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
    }
}
