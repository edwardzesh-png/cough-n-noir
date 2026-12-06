package com.example.keyboard

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.MainActivity
import com.example.core.AutoPenGraph
import com.example.core.SpeechLanguage
import com.example.llm.LlmStreamEvent
import com.example.styles.BuiltInStyles
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class AutoPenImeService : InputMethodService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var activeJob: Job? = null

    private var isListening = false
    private var translateEnabled = false
    private var selectedLangIndex = 0
    private var selectedStyleIndex = 1
    private var lastCommittedLength = 0
    private var previewResultText = ""
    private var replaceSelectedMode = false

    private lateinit var statusLabel: TextView
    private lateinit var previewLabel: TextView
    private lateinit var previewActionBar: LinearLayout
    private lateinit var micButton: Button
    private lateinit var langButton: Button
    private lateinit var styleButton: Button
    private lateinit var translateButton: Button
    private var currentRootView: View? = null

    override fun onCreate() {
        super.onCreate()
        AutoPenGraph.init(this)
    }

    override fun onDestroy() {
        activeJob?.cancel()
        if (isListening) AutoPenGraph.liveSpeech.stop()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onConfigureWindow(win: Window, isFullscreen: Boolean, isCandidatesOnly: Boolean) {
        super.onConfigureWindow(win, isFullscreen, isCandidatesOnly)
        @Suppress("DEPRECATION")
        win.navigationBarColor = Color.parseColor("#0B1120")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            win.isNavigationBarContrastEnforced = false
        }
    }

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onComputeInsets(outInsets: Insets) {
        super.onComputeInsets(outInsets)
        if (!isFullscreenMode) {
            val root = currentRootView
            val inputHeight = root?.height ?: 0
            val decorHeight = window?.window?.decorView?.height ?: 0
            val top = if (decorHeight > inputHeight && inputHeight > 0) {
                decorHeight - inputHeight
            } else {
                outInsets.contentTopInsets
            }
            outInsets.contentTopInsets = top
            outInsets.visibleTopInsets = top
            outInsets.touchableInsets = Insets.TOUCHABLE_INSETS_CONTENT
            if (decorHeight > 0 && inputHeight > 0) {
                outInsets.touchableRegion.set(0, top, window?.window?.decorView?.width ?: 0, decorHeight)
            }
        }
    }

    override fun onCreateInputView(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0B1120"))
            setPadding(dp(8), dp(6), dp(8), dp(4))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        currentRootView = root
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val navInsets = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            view.setPadding(dp(8), dp(6), dp(8), dp(4) + navInsets.bottom)
            insets
        }

        // Top controls row: Lang | Style | Translate | Edit Selected | Settings
        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        langButton = chipButton("AUTO") {
            val langs = SpeechLanguage.entries
            selectedLangIndex = (selectedLangIndex + 1) % langs.size
            langButton.text = langs[selectedLangIndex].shortCode
        }
        styleButton = chipButton(BuiltInStyles.all[selectedStyleIndex].name.take(14)) {
            selectedStyleIndex = (selectedStyleIndex + 1) % BuiltInStyles.all.size
            styleButton.text = BuiltInStyles.all[selectedStyleIndex].name.take(14)
        }
        translateButton = chipButton("Перевод: ВЫКЛ") {
            translateEnabled = !translateEnabled
            translateButton.text = if (translateEnabled) "Перевод: ВКЛ" else "Перевод: ВЫКЛ"
        }
        val collapseBtn = chipButton("▼") {
            requestHideSelf(0)
        }
        val gboardBtn = chipButton("⌨ Gboard") {
            switchToStandardKeyboard()
        }
        val settingsBtn = chipButton("⚙") {
            val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
        }

        topRow.addView(collapseBtn, weightParams(0.55f))
        topRow.addView(langButton, weightParams(0.85f))
        topRow.addView(styleButton, weightParams(1.25f))
        topRow.addView(translateButton, weightParams(0.95f))
        topRow.addView(gboardBtn, weightParams(1.05f))
        topRow.addView(settingsBtn, weightParams(0.45f))
        root.addView(topRow)

        // Status & Live transcript bar
        statusLabel = TextView(this).apply {
            setTextColor(Color.parseColor("#94A3B8"))
            textSize = 12f
            setPadding(dp(4), dp(8), dp(4), dp(4))
            text = "Клавиатура Cough-n-Noir (Vnutryanka edition) — нажмите микрофон"
        }
        root.addView(statusLabel)

        previewLabel = TextView(this).apply {
            setTextColor(Color.parseColor("#F8FAFC"))
            textSize = 14f
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = roundedDrawable("#1E293B", 12)
            visibility = View.GONE
            maxLines = 4
        }
        root.addView(previewLabel)

        // Preview confirmation bar (never auto-sends without user confirmation)
        previewActionBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            visibility = View.GONE
            setPadding(0, dp(6), 0, 0)
        }
        val insertBtn = actionButton("Вставить", "#22D3EE", "#0F172A") {
            commitPreviewToField()
        }
        val copyBtn = actionButton("Копировать", "#1E293B", "#F8FAFC") {
            copyToClipboard(previewResultText)
            clearPreview()
        }
        val discardBtn = actionButton("Отмена", "#334155", "#F8FAFC") {
            clearPreview()
        }
        previewActionBar.addView(insertBtn, weightParams(1f))
        previewActionBar.addView(copyBtn, weightParams(1f))
        previewActionBar.addView(discardBtn, weightParams(0.8f))
        root.addView(previewActionBar)

        // Primary Mic button
        micButton = Button(this).apply {
            text = "🎤  НАЧАТЬ ДИКТОВКУ"
            setTextColor(Color.parseColor("#0F172A"))
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            background = roundedDrawable("#22D3EE", 18)
            minHeight = dp(52)
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(8)
                bottomMargin = dp(8)
            }
            layoutParams = lp
            setOnClickListener { toggleVoiceCapture() }
        }
        root.addView(micButton)

        // Bottom editing & navigation keys: Switch IME | Undo | Space | Enter | Backspace
        val bottomRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val switchImeBtn = keyButton("⌨ Gboard") {
            switchToStandardKeyboard()
        }.apply {
            setOnLongClickListener {
                val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                imm?.showInputMethodPicker()
                true
            }
        }
        val undoBtn = keyButton("↶ Отмена") {
            val ic = currentInputConnection
            if (ic != null && lastCommittedLength > 0) {
                ic.deleteSurroundingText(lastCommittedLength, 0)
                lastCommittedLength = 0
                statusLabel.text = "Последняя вставка отменена"
            } else {
                ic?.performContextMenuAction(android.R.id.undo)
            }
        }
        val spaceBtn = keyButton("Пробел") {
            currentInputConnection?.commitText(" ", 1)
        }
        val enterBtn = keyButton("↵") {
            val ic = currentInputConnection
            if (ic != null) {
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
            }
        }
        val collapseKeyBtn = keyButton("▼") {
            requestHideSelf(0)
        }
        val backspaceBtn = keyButton("⌫") {
            currentInputConnection?.deleteSurroundingText(1, 0)
        }

        bottomRow.addView(collapseKeyBtn, weightParams(0.55f))
        bottomRow.addView(switchImeBtn, weightParams(1.1f))
        bottomRow.addView(undoBtn, weightParams(0.9f))
        bottomRow.addView(spaceBtn, weightParams(1.3f))
        bottomRow.addView(enterBtn, weightParams(0.65f))
        bottomRow.addView(backspaceBtn, weightParams(0.65f))
        root.addView(bottomRow)

        return root
    }

    private fun switchToStandardKeyboard() {
        val switched = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            switchToPreviousInputMethod()
        } else {
            false
        }
        if (!switched) {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showInputMethodPicker()
        }
    }

    private fun toggleVoiceCapture() {
        val hasMic = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            statusLabel.text = "Требуется разрешение на микрофон — откройте Cough-n-Noir"
            val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
            return
        }

        if (!isListening) {
            isListening = true
            replaceSelectedMode = false
            micButton.text = "⏹  СТОП И ОБРАБОТАТЬ"
            micButton.background = roundedDrawable("#F43F5E", 18)
            micButton.setTextColor(Color.WHITE)
            statusLabel.text = "Слушаю речь..."
            val lang = SpeechLanguage.entries[selectedLangIndex].bcp47
            AutoPenGraph.liveSpeech.start(lang)
            activeJob?.cancel()
            activeJob = serviceScope.launch {
                AutoPenGraph.liveSpeech.partialText.collect { partial ->
                    if (isListening && partial.isNotBlank()) {
                        previewLabel.visibility = View.VISIBLE
                        previewLabel.text = partial
                    }
                }
            }
        } else {
            isListening = false
            micButton.text = "🎤  НАЧАТЬ ДИКТОВКУ"
            micButton.background = roundedDrawable("#22D3EE", 18)
            micButton.setTextColor(Color.parseColor("#0F172A"))
            val segments = AutoPenGraph.liveSpeech.stop()
            val raw = segments.joinToString(" ") { it.text }.trim()
            if (raw.isBlank()) {
                statusLabel.text = "Речь не распознана"
                clearPreview()
                return
            }
            processRawWithAi(raw)
        }
    }

    private fun processRawWithAi(raw: String) {
        statusLabel.text = "Обработка текста ИИ..."
        val styleId = if (translateEnabled) "translation" else BuiltInStyles.all[selectedStyleIndex].id
        activeJob?.cancel()
        activeJob = serviceScope.launch {
            runCatching {
                var finalResult = raw
                AutoPenGraph.notesRepository.processTranscriptStream(raw, styleId).collect { evt ->
                    when (evt) {
                        is LlmStreamEvent.Delta -> {
                            previewLabel.visibility = View.VISIBLE
                            previewLabel.text = evt.accumulatedText
                        }
                        is LlmStreamEvent.Completed -> {
                            finalResult = evt.fullText
                        }
                    }
                }
                showPreview(finalResult, isReplace = false)
                statusLabel.text = "Готово — проверьте перед вставкой"
            }.onFailure { err ->
                showPreview(raw, isReplace = false)
                statusLabel.text = "Ошибка ИИ (${err.localizedMessage}); показан оригинал"
            }
        }
    }

    private fun processSelectedTextInEditor() {
        val ic = currentInputConnection
        val selected = ic?.getSelectedText(0)?.toString().orEmpty().trim()
        if (selected.isBlank()) {
            statusLabel.text = "Выделите текст в поле ввода перед ИИ-правкой"
            return
        }
        statusLabel.text = "Обработка выделенного фрагмента..."
        val style = BuiltInStyles.all[selectedStyleIndex]
        val instruction = if (translateEnabled) {
            "Translate to ${SpeechLanguage.entries[selectedLangIndex].label} accurately."
        } else {
            "Rewrite according to style '${style.name}': ${style.systemPrompt}"
        }
        activeJob?.cancel()
        activeJob = serviceScope.launch {
            runCatching {
                val (edited, _) = AutoPenGraph.notesRepository.voiceEditText(selected, instruction)
                showPreview(edited, isReplace = true)
                statusLabel.text = "Предложение замены готово"
            }.onFailure { err ->
                statusLabel.text = "Ошибка правки: ${err.localizedMessage}"
            }
        }
    }

    private fun showPreview(text: String, isReplace: Boolean) {
        previewResultText = text
        replaceSelectedMode = isReplace
        previewLabel.visibility = View.VISIBLE
        previewLabel.text = text
        previewActionBar.visibility = View.VISIBLE
    }

    private fun commitPreviewToField() {
        val ic = currentInputConnection
        if (ic == null) {
            copyToClipboard(previewResultText)
            statusLabel.text = "Поле недоступно — скопировано в буфер обмена"
            clearPreview()
            return
        }
        if (replaceSelectedMode) {
            ic.commitText(previewResultText, 1)
        } else {
            ic.commitText(previewResultText, 1)
        }
        lastCommittedLength = previewResultText.length
        statusLabel.text = "Текст вставлен"
        clearPreview()
    }

    private fun clearPreview() {
        previewResultText = ""
        previewLabel.text = ""
        previewLabel.visibility = View.GONE
        previewActionBar.visibility = View.GONE
    }

    private fun copyToClipboard(text: String) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("Cough-n-Noir", text))
        Toast.makeText(this, "Скопировано в буфер обмена", Toast.LENGTH_SHORT).show()
    }

    private fun chipButton(label: String, onClick: () -> Unit): Button = Button(this).apply {
        text = label
        textSize = 11f
        isAllCaps = false
        setTextColor(Color.parseColor("#E2E8F0"))
        background = roundedDrawable("#1E293B", 12)
        minHeight = dp(38)
        setPadding(dp(6), dp(2), dp(6), dp(2))
        setOnClickListener { onClick() }
    }

    private fun keyButton(label: String, onClick: () -> Unit): Button = Button(this).apply {
        text = label
        textSize = 13f
        isAllCaps = false
        setTextColor(Color.parseColor("#F8FAFC"))
        background = roundedDrawable("#1E293B", 12)
        minHeight = dp(44)
        setOnClickListener { onClick() }
    }

    private fun actionButton(label: String, bgHex: String, fgHex: String, onClick: () -> Unit): Button =
        Button(this).apply {
            text = label
            textSize = 13f
            isAllCaps = false
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor(fgHex))
            background = roundedDrawable(bgHex, 12)
            minHeight = dp(42)
            setOnClickListener { onClick() }
        }

    private fun weightParams(weight: Float): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, weight).apply {
            marginStart = dp(3)
            marginEnd = dp(3)
        }

    private fun roundedDrawable(hex: String, radiusDp: Int) = GradientDrawable().apply {
        setColor(Color.parseColor(hex))
        cornerRadius = dp(radiusDp).toFloat()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
