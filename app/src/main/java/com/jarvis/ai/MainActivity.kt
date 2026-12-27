package com.jarvis.ai

import android.Manifest
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
    private lateinit var subtitleText: TextView
    private lateinit var jarvisOrb: View
    private lateinit var orbAnimator: ObjectAnimator
    private val client = OkHttpClient()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), 1)

        val prefs = getSharedPreferences("JarvisProPrefs", Context.MODE_PRIVATE)
        val userName = prefs.getString("user_name", "") ?: ""
        val userEmail = prefs.getString("user_email", "") ?: ""
        val apiKey = prefs.getString("api_key", "") ?: ""

        when {
            userName.isEmpty() -> showNameScreen()
            userEmail.isEmpty() -> showEmailScreen()
            apiKey.isEmpty() -> showProviderSetupScreen()
            else -> showJarvisMainOrbScreen()
        }
    }

    private fun showNameScreen() {
        val root = createDarkContainer()
        val title = createTitle("J.A.R.V.I.S")
        val sub = createSubtitle("Welcome. Apna naam darj karein:")
        val input = createStyledInput("Apka Naam (e.g. Ali)")
        val btn = createStyledButton("Aage Barhein") {
            val name = input.text.toString().trim()
            if (name.isNotEmpty()) {
                getSharedPreferences("JarvisProPrefs", Context.MODE_PRIVATE)
                    .edit().putString("user_name", name).apply()
                showEmailScreen()
            } else {
                Toast.makeText(this, "Naam likhna zaroori hai", Toast.LENGTH_SHORT).show()
            }
        }
        root.addView(title)
        root.addView(sub)
        root.addView(input)
        root.addView(btn)
        setContentView(root)
    }

    private fun showEmailScreen() {
        val prefs = getSharedPreferences("JarvisProPrefs", Context.MODE_PRIVATE)
        val name = prefs.getString("user_name", "Boss")
        val root = createDarkContainer()
        val title = createTitle("Hello, $name")
        val sub = createSubtitle("System access ke liye apna Email likhein:")
        val input = createStyledInput("example@gmail.com")
        val btn = createStyledButton("Login Karein") {
            val email = input.text.toString().trim()
            if (email.contains("@")) {
                prefs.edit().putString("user_email", email).apply()
                showProviderSetupScreen()
            } else {
                Toast.makeText(this, "Sahi email darj karein", Toast.LENGTH_SHORT).show()
            }
        }
        root.addView(title)
        root.addView(sub)
        root.addView(input)
        root.addView(btn)
        setContentView(root)
    }
        private fun showProviderSetupScreen() {
        val prefs = getSharedPreferences("JarvisProPrefs", Context.MODE_PRIVATE)
        val root = createDarkContainer()
        val title = createTitle("AI Core Setup")
        val sub = createSubtitle("Apna pasandeeda AI engine select karein aur API key dein:")

        val radioGroup = RadioGroup(this).apply {
            orientation = RadioGroup.VERTICAL
            setPadding(0, 20, 0, 30)
        }

        val providers = listOf("Gemini (Google)", "Grok (xAI)", "OpenAI (ChatGPT)")
        providers.forEachIndexed { index, label ->
            val rb = RadioButton(this).apply {
                text = label
                id = 100 + index
                setTextColor(Color.WHITE)
                textSize = 18f
                setPadding(20, 20, 20, 20)
            }
            radioGroup.addView(rb)
        }
        radioGroup.check(100)

        val keyInput = createStyledInput("API Key yahan paste karein").apply {
            setText(prefs.getString("api_key", ""))
        }

        val btnActivate = createStyledButton("JARVIS ACTIVATE KAREIN") {
            val key = keyInput.text.toString().trim()
            val selectedProvider = when (radioGroup.checkedRadioButtonId) {
                101 -> "GROK"
                102 -> "OPENAI"
                else -> "GEMINI"
            }
            if (key.isNotEmpty()) {
                prefs.edit()
                    .putString("ai_provider", selectedProvider)
                    .putString("api_key", key)
                    .apply()
                showJarvisMainOrbScreen()
            } else {
                Toast.makeText(this, "API Key paste karein", Toast.LENGTH_SHORT).show()
            }
        }

        root.addView(title)
        root.addView(sub)
        root.addView(radioGroup)
        root.addView(keyInput)
        root.addView(btnActivate)
        setContentView(root)
    }

    private fun showJarvisMainOrbScreen() {
        val prefs = getSharedPreferences("JarvisProPrefs", Context.MODE_PRIVATE)
        val userName = prefs.getString("user_name", "Sir")
        val provider = prefs.getString("ai_provider", "GEMINI")

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#050A14"))
            setPadding(50, 60, 50, 60)
        }

        val topHeader = TextView(this).apply {
            text = "J.A.R.V.I.S  -  $provider"
            setTextColor(Color.parseColor("#00E5FF"))
            textSize = 14f
            letterSpacing = 0.2f
            gravity = Gravity.CENTER
        }

        val orbContainer = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(620, 620).apply {
                topMargin = 80
                bottomMargin = 60
            }
        }

        val outerRing = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#0D1F33"))
                setStroke(6, Color.parseColor("#00E5FF"))
            }
            layoutParams = FrameLayout.LayoutParams(600, 600, Gravity.CENTER)
        }

        jarvisOrb = View(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.parseColor("#00E5FF"), Color.parseColor("#0066FF"), Color.parseColor("#050A14"))
            ).apply {
                shape = GradientDrawable.OVAL
                setStroke(8, Color.parseColor("#80F5FF"))
            }
            layoutParams = FrameLayout.LayoutParams(420, 420, Gravity.CENTER)
            setOnClickListener { startListening() }
        }

        val orbLabel = TextView(this).apply {
            text = "TAP TO SPEAK"
            setTextColor(Color.WHITE)
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.15f
            gravity = Gravity.CENTER
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        }

        orbContainer.addView(outerRing)
        orbContainer.addView(jarvisOrb)
        orbContainer.addView(orbLabel)

        statusText = TextView(this).apply {
            text = "Online, $userName. Hukam kijiye."
            setTextColor(Color.WHITE)
            textSize = 20f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(20, 20, 20, 10)
        }

        subtitleText = TextView(this).apply {
            text = "Gol daire par click kar ke bolein..."
            setTextColor(Color.parseColor("#88AACC"))
            textSize = 15f
            gravity = Gravity.CENTER
            setPadding(20, 10, 20, 40)
        }

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        val btnAccess = Button(this).apply {
            text = "Phone Control Permission"
            setBackgroundColor(Color.parseColor("#112233"))
            setTextColor(Color.parseColor("#00E5FF"))
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }

        val btnSettings = Button(this).apply {
            text = "AI / API Change"
            setBackgroundColor(Color.parseColor("#112233"))
            setTextColor(Color.LTGRAY)
            setOnClickListener { showProviderSetupScreen() }
        }

        btnRow.addView(btnAccess)
        btnRow.addView(btnSettings)

        root.addView(topHeader)
        root.addView(orbContainer)
        root.addView(statusText)
        root.addView(subtitleText)
        root.addView(btnRow)
        setContentView(root)

        setupOrbAnimation()
        tts = TextToSpeech(this, this)
        setupSpeechRecognizer()
    }
        private fun setupOrbAnimation() {
        val scaleX = PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.18f)
        val scaleY = PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.18f)
        orbAnimator = ObjectAnimator.ofPropertyValuesHolder(jarvisOrb, scaleX, scaleY).apply {
            duration = 500
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
        }
    }

    private fun animateOrb(active: Boolean) {
        if (!::orbAnimator.isInitialized) return
        runOnUiThread {
            if (active) {
                if (!orbAnimator.isRunning) orbAnimator.start()
            } else {
                orbAnimator.cancel()
                jarvisOrb.scaleX = 1f
                jarvisOrb.scaleY = 1f
            }
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val hiResult = tts.setLanguage(Locale("hi", "IN"))
            if (hiResult == TextToSpeech.LANG_MISSING_DATA || hiResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts.language = Locale.US
            }
            tts.setPitch(0.95f)
            tts.setSpeechRate(1.0f)

            tts.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) { animateOrb(true) }
                override fun onDone(utteranceId: String?) { animateOrb(false) }
                override fun onError(utteranceId: String?) { animateOrb(false) }
            })

            val name = getSharedPreferences("JarvisProPrefs", Context.MODE_PRIVATE).getString("user_name", "Boss")
            speak("Khush aamdeed $name! Main Jarvis hoon, aapka personal AI assistant. Bataiye aaj main aapki kya madad kar sakta hoon?")
        } else {
            Toast.makeText(this, "Phone ki TTS Awaaz engine on karein", Toast.LENGTH_LONG).show()
        }
    }

    private fun setupSpeechRecognizer() {
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)
        speechRecognizer.setRecognitionListener(object : RecognitionListener {
            override fun onResults(results: Bundle?) {
                animateOrb(false)
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.get(0) ?: return
                subtitleText.text = "Aap: $text"
                processCommand(text)
            }
            override fun onReadyForSpeech(params: Bundle?) {
                animateOrb(true)
                statusText.text = "Sun raha hoon..."
            }
            override fun onError(error: Int) {
                animateOrb(false)
                statusText.text = "Dobara tap kar ke bolein"
            }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { animateOrb(false) }
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
    }

    private fun startListening() {
        if (::tts.isInitialized && tts.isSpeaking) {
            tts.stop()
            animateOrb(false)
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ur-PK")
        }
        speechRecognizer.startListening(intent)
    }

    private fun speak(text: String) {
        statusText.text = text
        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f)
        }
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, params, "JARVIS_SPEECH")
    }

    private fun processCommand(userQuery: String) {
        val prefs = getSharedPreferences("JarvisProPrefs", Context.MODE_PRIVATE)
        val provider = prefs.getString("ai_provider", "GEMINI") ?: "GEMINI"
        val apiKey = prefs.getString("api_key", "") ?: ""
        val userName = prefs.getString("user_name", "Boss") ?: "Boss"

        statusText.text = "Soch raha hoon..."
        CoroutineScope(Dispatchers.IO).launch {
            val response = askSelectedAI(userQuery, provider, apiKey, userName)
            withContext(Dispatchers.Main) {
                executeAction(response)
            }
        }
    }


    private fun askSelectedAI(prompt: String, provider: String, apiKey: String, userName: String): String {
                val systemInstruction = "Tum Jarvis ho, $userName ka personal AI assistant. User Urdu/Hindi/English mein baat karega. Tumhe apna reply HAMESHA Roman Urdu (English alphabets) mein dena hai taake voice engine saaf bol sake, Urdu script use mat karna. SIRF valid JSON return karo: " +
                "- Koi bhi mobile app kholne ke liye: {\"action\":\"open_app\",\"target\":\"App Name\",\"reply\":\"Jee $userName, khol raha hoon\"} " +
                "- Screen par kisi button ya text par click karne ke liye: {\"action\":\"click\",\"target\":\"Button Text\",\"reply\":\"Click kar diya\"} " +
                "- Screen ke search box ya chat mein kuch likhne ke liye: {\"action\":\"type\",\"target\":\"Likha jane wala text\",\"reply\":\"Likh diya hai\"} " +
                "- Back jane ke liye: {\"action\":\"back\",\"reply\":\"Peeche ja raha hoon\"} " +
                "- Home screen par jane ke liye: {\"action\":\"home\",\"reply\":\"Home screen par aa gaye\"} " +
                "- Neeche scroll karne ke liye: {\"action\":\"scroll\",\"reply\":\"Scroll kar raha hoon\"} " +
                "- Notification panel kholne ke liye: {\"action\":\"notifications\",\"reply\":\"Notifications khol diye\"} " +
                "- Agar koi bhi sawal ho ya aam baat ho toh: {\"action\":\"chat\",\"reply\":\"Tumhara mukammal jawab Roman Urdu mein\"}"

        return try {
            when (provider) {
                "GROK" -> callOpenAICompatible(
                    url = "https://x.ai",
                    model = "grok-2-latest",
                    apiKey = apiKey,
                    system = systemInstruction,
                    user = prompt
                )
                "OPENAI" -> callOpenAICompatible(
                    url = "https://openai.com",
                    model = "gpt-4o-mini",
                    apiKey = apiKey,
                    system = systemInstruction,
                    user = prompt
                )
                else -> callGemini(apiKey, "$systemInstruction\nUser: $prompt")
            }
        } catch (e: Exception) {
            "{\"action\":\"chat\",\"reply\":\"$provider se rabta nahi ho saka, apni API key aur internet check karein.\"}"
        }
    }

    private fun callGemini(apiKey: String, fullPrompt: String): String {
        val jsonBody = JSONObject().apply {
            put("contents", JSONArray().put(JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", fullPrompt)))
            }))
        }
        val apiUrl = "https://googleapis.com"
        val request = Request.Builder()
            .url(apiUrl)
            .post(jsonBody.toString().toRequestBody("application/json".toMediaType()))
            .build()

        val res = client.newCall(request).execute().body?.string() ?: ""
        val text = JSONObject(res).getJSONArray("candidates").getJSONObject(0)
            .getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text")
        return cleanJson(text)
    }

    private fun callOpenAICompatible(url: String, model: String, apiKey: String, system: String, user: String): String {
        val messages = JSONArray().apply {
            put(JSONObject().put("role", "system").put("content", system))
            put(JSONObject().put("role", "user").put("content", user))
        }
        val jsonBody = JSONObject().apply {
            put("model", model)
            put("messages", messages)
        }
        val request = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $apiKey")
            .post(jsonBody.toString().toRequestBody("application/json".toMediaType()))
            .build()

        val res = client.newCall(request).execute().body?.string() ?: ""
        val text = JSONObject(res).getJSONArray("choices").getJSONObject(0)
            .getJSONObject("message").getString("content")
        return cleanJson(text)
    }

    private fun cleanJson(raw: String): String {
        val start = raw.indexOf("{")
        val end = raw.lastIndexOf("}")
        return if (start != -1 && end != -1 && end > start) {
            raw.substring(start, end + 1)
        } else {
            raw.trim()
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
                "type" -> JarvisService.instance?.typeText(obj.getString("target"))
                "back" -> JarvisService.instance?.goBack()
                "home" -> JarvisService.instance?.goHome()
                "scroll" -> JarvisService.instance?.scrollDown()
                "notifications" -> JarvisService.instance?.openNotifications()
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
        speak("$appName mobile mein nahi mili")
    }

    private fun createDarkContainer() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_VERTICAL
        setBackgroundColor(Color.parseColor("#050A14"))
        setPadding(60, 60, 60, 60)
    }

    private fun createTitle(text: String) = TextView(this).apply {
        this.text = text
        setTextColor(Color.parseColor("#00E5FF"))
        textSize = 32f
        typeface = Typeface.DEFAULT_BOLD
        setPadding(0, 0, 0, 16)
    }

    private fun createSubtitle(text: String) = TextView(this).apply {
        this.text = text
        setTextColor(Color.parseColor("#B0C4DE"))
        textSize = 16f
        setPadding(0, 0, 0, 40)
    }

    private fun createStyledInput(hintText: String) = EditText(this).apply {
        hint = hintText
        setHintTextColor(Color.GRAY)
        setTextColor(Color.WHITE)
        setBackgroundColor(Color.parseColor("#112233"))
        setPadding(40, 35, 40, 35)
    }

    private fun createStyledButton(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label
        setBackgroundColor(Color.parseColor("#00E5FF"))
        setTextColor(Color.BLACK)
        typeface = Typeface.DEFAULT_BOLD
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = 40 }
        setOnClickListener { onClick() }
    }
}

