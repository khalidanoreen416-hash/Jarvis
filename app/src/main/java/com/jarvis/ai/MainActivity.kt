package com.jarvis.ai

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import kotlinx.coroutines.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private lateinit var tts: TextToSpeech
    private lateinit var speechRecognizer: SpeechRecognizer
    private lateinit var statusText: TextView
    private lateinit var apiKeyInput: EditText
    private val client = OkHttpClient()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences("JarvisPrefs", Context.MODE_PRIVATE)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(50, 80, 50, 50)
        }

        apiKeyInput = EditText(this).apply {
            hint = "Yahan Gemini API Key paste karein"
            setText(prefs.getString("api_key", ""))
        }

        val btnSaveKey = Button(this).apply {
            text = "API Key Save Karein"
            setOnClickListener {
                val key = apiKeyInput.text.toString().trim()
                prefs.edit().putString("api_key", key).apply()
                Toast.makeText(this@MainActivity, "API Key Save Ho Gayi!", Toast.LENGTH_SHORT).show()
            }
        }

        statusText = TextView(this).apply {
            text = "\nJarvis Tayyar Hai..."
            textSize = 20f
        }

        val btnListen = Button(this).apply {
            text = "Jarvis Se Baat Karein"
            setOnClickListener { startListening() }
        }

        val btnAccess = Button(this).apply {
            text = "Phone Control (Accessibility) On Karein"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }

        layout.addView(apiKeyInput)
        layout.addView(btnSaveKey)
        layout.addView(statusText)
        layout.addView(btnListen)
        layout.addView(btnAccess)
        setContentView(layout)

        ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), 1)
        tts = TextToSpeech(this, this)
        setupSpeechRecognizer()
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts.language = Locale.US
        }
    }

    private fun setupSpeechRecognizer() {
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)
        speechRecognizer.setRecognitionListener(object : RecognitionListener {
            override fun onResults(results: Bundle?) {
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.get(0) ?: return
                statusText.text = "Aap: $text"
                processCommand(text)
            }
            override fun onReadyForSpeech(params: Bundle?) { statusText.text = "Sun raha hoon..." }
            override fun onError(error: Int) { statusText.text = "Dobara koshish karein" }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
    }

    private fun startListening() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ur-PK")
        }
        speechRecognizer.startListening(intent)
    }

    private fun speak(text: String) {
        statusText.text = "Jarvis: $text"
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, null)
    }

    private fun processCommand(userQuery: String) {
        val savedKey = getSharedPreferences("JarvisPrefs", Context.MODE_PRIVATE).getString("api_key", "") ?: ""
        if (savedKey.isEmpty()) {
            speak("Pehle apni Gemini API key save karein.")
            return
        }

        CoroutineScope(Dispatchers.IO).launch {
            val response = askGemini(userQuery, savedKey)
            withContext(Dispatchers.Main) {
                executeAction(response)
            }
        }
    }

    private fun askGemini(prompt: String, apiKey: String): String {
        val systemInstruction = """
            Tum Jarvis ho, ek smart AI phone assistant. User Urdu/English mein baat karega.
            Agar user phone control karne ko kahe toh SIRF JSON return karo:
            - App kholne ke liye: {"action":"open_app","target":"App Name","reply":"Khol raha hoon"}
            - Screen par kisi text par click karne ke liye: {"action":"click","target":"Button Text","reply":"Click kar diya"}
            - Back jane ke liye: {"action":"back","reply":"Peeche ja raha hoon"}
            - Home screen par jane ke liye: {"action":"home","reply":"Home screen par aa gaye"}
            - Scroll down ke liye: {"action":"scroll","reply":"Neeche scroll kar raha hoon"}
            Agar aam sawal ho toh JSON do: {"action":"chat","reply":"Tumhara jawab yahan"}
        """.trimIndent()

        val jsonBody = JSONObject().apply {
            put("contents", JSONArray().put(JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", "$systemInstruction\nUser: $prompt")))
            }))
        }

        val apiUrl = "https://googleapis.com"

        val request = Request.Builder()
            .url(apiUrl)
            .post(jsonBody.toString().toRequestBody("application/json".toMediaType()))
            .build()

        return try {
            val res = client.newCall(request).execute().body?.string() ?: ""
            val text = JSONObject(res).getJSONArray("candidates").getJSONObject(0)
                .getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text")
            text.replace("```json", "").replace("```", "").trim()
        } catch (e: Exception) {
            """{"action":"chat","reply":"Internet ya API key check karein."}"""
        }
    }

    private fun executeAction(jsonStr: String) {
        try {
            val obj = JSONObject(jsonStr)
            val action = obj.getString("action")
            val reply = obj.getString("reply")
            speak(reply)

            when (action) {
                "open_app" -> openAppByName(obj.getString("target"))
                "click" -> JarvisService.instance?.clickText(obj.getString("target"))
                "back" -> JarvisService.instance?.goBack()
                "home" -> JarvisService.instance?.goHome()
                "scroll" -> JarvisService.instance?.scrollDown()
            }
        } catch (e: Exception) {
            speak(jsonStr)
        }
    }
 
    private fun openAppByName(appName: String) {
        val pm = packageManager
        val packages = pm.getInstalledApplications(PackageManager.GET_META_DATA)
        for (pkg in packages) {
            val label = pm.getApplicationLabel(pkg).toString()
            if (label.contains(appName, ignoreCase = true)) {
                val launchIntent = pm.getLaunchIntentForPackage(pkg.packageName)
                if (launchIntent != null) {
                    startActivity(launchIntent)
                    return
                }
            }
        }
        speak("$appName nahi mili")
    }
}
