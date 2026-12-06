package com.example.accessibility

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.core.AutoPenGraph
import com.example.core.SpeechLanguage
import com.example.llm.LlmStreamEvent
import com.example.styles.BuiltInStyles
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * System-wide floating microphone button & quick dictation/AI-edit panel via AccessibilityService.
 * Uses TYPE_ACCESSIBILITY_OVERLAY, explicitly blocks password fields, does not read background
 * app content passively, and never auto-sends text without user confirmation.
 */
class FloatingVoiceAccessibilityService : AccessibilityService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var activeJob: Job? = null
    private var settingsJob: Job? = null

    private lateinit var windowManager: WindowManager
    private var bubbleView: View? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var bubbleMicIcon: ImageView? = null

    private var panelView: View? = null
    private var panelStatusText: TextView? = null
    private var panelTargetText: TextView? = null
    private var panelPreviewEdit: EditText? = null
    private var panelMicBtn: Button? = null
    private var panelLangBtn: Button? = null
    private var panelStyleBtn: Button? = null
    private var panelTranslateBtn: Button? = null
    private var panelInsertBtn: Button? = null

    private var trackedEditableNode: AccessibilityNodeInfo? = null
    private var trackedPackageName: String? = null
    private var isPasswordBlocked = false

    private var floatingEnabled = true
    private var isPanelOpen = false
    private var isListening = false
    private var translateEnabled = false
    private var selectedLangIndex = 0
    private var selectedStyleIndex = 1
    private var replaceSelectedMode = false
    private var initialX = 24
    private var initialY = 340

    override fun onServiceConnected() {
        super.onServiceConnected()
        AutoPenGraph.init(this)
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        settingsJob?.cancel()
        settingsJob = serviceScope.launch {
            AutoPenGraph.settings.settingsFlow.collectLatest { settings ->
                floatingEnabled = settings.floatingButtonEnabled
                initialX = settings.floatingButtonX
                initialY = settings.floatingButtonY
                if (floatingEnabled) {
                    if (bubbleView == null && !isPanelOpen) showBubble()
                } else {
                    hidePanel(stopSpeech = true)
                    hideBubble()
                }
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || !floatingEnabled || isPanelOpen) return
        val pkg = event.packageName?.toString()
        if (pkg == packageName) return

        val candidate = runCatching {
            val source = event.source
            if (source != null && source.isEditable) source
            else rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        }.getOrNull() ?: return

        if (candidate.packageName?.toString() == packageName) return

        if (AccessibilityInputGuard.isPasswordField(candidate.isPassword, candidate.inputType)) {
            trackedEditableNode = null
            trackedPackageName = pkg ?: candidate.packageName?.toString()
            isPasswordBlocked = true
            return
        }

        if (candidate.isEditable) {
            trackedEditableNode = candidate
            trackedPackageName = pkg ?: candidate.packageName?.toString()
            isPasswordBlocked = false
        }
    }

    override fun onInterrupt() {
        stopListeningIfActive()
    }

    override fun onDestroy() {
        settingsJob?.cancel()
        activeJob?.cancel()
        stopListeningIfActive()
        hidePanel(stopSpeech = true)
        hideBubble()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun showBubble() {
        if (bubbleView != null) return
        val sizePx = dp(56)
        val container = FrameLayout(this).apply {
            contentDescription = getString(R.string.accessibility_service_label)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#E60F172A"))
                setStroke(dp(2), Color.parseColor("#22D3EE"))
            }
            elevation = dp(8).toFloat()
        }
        val icon = ImageView(this).apply {
            setImageResource(R.drawable.ic_tile_mic)
            setColorFilter(Color.parseColor("#22D3EE"))
            setPadding(dp(14), dp(14), dp(14), dp(14))
        }
        container.addView(
            icon,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
        bubbleMicIcon = icon

        val params = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = initialX.coerceIn(0, (resources.displayMetrics.widthPixels - sizePx).coerceAtLeast(0))
            y = initialY.coerceIn(dp(48), (resources.displayMetrics.heightPixels - sizePx - dp(48)).coerceAtLeast(dp(48)))
        }

        container.setOnTouchListener(object : View.OnTouchListener {
            private var startX = 0
            private var startY = 0
            private var touchX = 0f
            private var touchY = 0f
            private var moved = false
            private var downTime = 0L

            override fun onTouch(v: View, ev: MotionEvent): Boolean {
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = params.x
                        startY = params.y
                        touchX = ev.rawX
                        touchY = ev.rawY
                        moved = false
                        downTime = System.currentTimeMillis()
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (ev.rawX - touchX).toInt()
                        val dy = (ev.rawY - touchY).toInt()
                        if (abs(dx) > dp(6) || abs(dy) > dp(6)) {
                            moved = true
                            val maxX = (resources.displayMetrics.widthPixels - sizePx).coerceAtLeast(0)
                            val maxY = (resources.displayMetrics.heightPixels - sizePx).coerceAtLeast(0)
                            params.x = (startX + dx).coerceIn(0, maxX)
                            params.y = (startY + dy).coerceIn(dp(24), maxY)
                            runCatching { windowManager.updateViewLayout(container, params) }
                        }
                        return true
                    }
                    MotionEvent.ACTION_UP -> {
                        if (moved) {
                            initialX = params.x
                            initialY = params.y
                            serviceScope.launch {
                                AutoPenGraph.settings.setFloatingButtonPosition(params.x, params.y)
                            }
                        } else if (System.currentTimeMillis() - downTime < 500L) {
                            openPanel()
                        }
                        return true
                    }
                }
                return false
            }
        })

        runCatching {
            windowManager.addView(container, params)
            bubbleView = container
            bubbleParams = params
        }
    }

    private fun hideBubble() {
        bubbleView?.let { v ->
            runCatching { windowManager.removeView(v) }
        }
        bubbleView = null
        bubbleParams = null
        bubbleMicIcon = null
    }

    private fun openPanel() {
        refreshFocusSnapshotBeforeOpening()
        hideBubble()
        if (panelView != null) return
        isPanelOpen = true

        val maxW = (resources.displayMetrics.widthPixels - dp(24)).coerceAtMost(dp(360))
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F50F172A"))
                cornerRadius = dp(20).toFloat()
                setStroke(dp(1), Color.parseColor("#334155"))
            }
            setPadding(dp(14), dp(12), dp(14), dp(14))
            elevation = dp(12).toFloat()
        }

        // Header
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titleCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        val titleView = TextView(this).apply {
            text = "Cough-n-Noir · Vnutryanka edition"
            setTextColor(Color.parseColor("#F8FAFC"))
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
        }
        panelTargetText = TextView(this).apply {
            textSize = 11f
            updateTargetBanner(this)
        }
        titleCol.addView(titleView)
        titleCol.addView(panelTargetText)
        val closeBtn = smallButton("✕") {
            hidePanel(stopSpeech = true)
            if (floatingEnabled) showBubble()
        }
        header.addView(titleCol, weightParams(1f))
        header.addView(closeBtn)
        root.addView(header)

        // Mode & Style row
        val controlsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, dp(4))
        }
        panelLangBtn = chipButton(SpeechLanguage.entries[selectedLangIndex].shortCode) {
            val langs = SpeechLanguage.entries
            selectedLangIndex = (selectedLangIndex + 1) % langs.size
            panelLangBtn?.text = langs[selectedLangIndex].shortCode
        }
        panelStyleBtn = chipButton(BuiltInStyles.all[selectedStyleIndex].name.take(14)) {
            selectedStyleIndex = (selectedStyleIndex + 1) % BuiltInStyles.all.size
            panelStyleBtn?.text = BuiltInStyles.all[selectedStyleIndex].name.take(14)
        }
        panelTranslateBtn = chipButton(if (translateEnabled) "Перевод: ВКЛ" else "Перевод: ВЫКЛ") {
            translateEnabled = !translateEnabled
            panelTranslateBtn?.text = if (translateEnabled) "Перевод: ВКЛ" else "Перевод: ВЫКЛ"
        }
        val aiEditBtn = chipButton("ИИ-правка") {
            rewriteFocusedFieldText()
        }
        controlsRow.addView(panelLangBtn, weightParams(0.8f))
        controlsRow.addView(panelStyleBtn, weightParams(1.3f))
        controlsRow.addView(panelTranslateBtn, weightParams(0.9f))
        controlsRow.addView(aiEditBtn, weightParams(1.1f))
        root.addView(controlsRow)

        panelStatusText = TextView(this).apply {
            setTextColor(Color.parseColor("#94A3B8"))
            textSize = 12f
            setPadding(dp(2), dp(4), dp(2), dp(4))
            text = if (isPasswordBlocked) {
                "Поле пароля защищено. Вставка отключена, доступна только копия."
            } else {
                "Нажмите микрофон для голосовой диктовки"
            }
        }
        root.addView(panelStatusText)

        panelPreviewEdit = EditText(this).apply {
            hint = "Предпросмотр результата..."
            setHintTextColor(Color.parseColor("#64748B"))
            setTextColor(Color.parseColor("#F8FAFC"))
            textSize = 14f
            minLines = 2
            maxLines = 5
            background = roundedDrawable("#1E293B", 12)
            setPadding(dp(10), dp(8), dp(10), dp(8))
        }
        root.addView(panelPreviewEdit)

        // Primary Mic Button
        panelMicBtn = Button(this).apply {
            text = "🎤  НАЧАТЬ ДИКТОВКУ"
            textSize = 14f
            isAllCaps = false
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#0F172A"))
            background = roundedDrawable("#22D3EE", 14)
            minHeight = dp(48)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(8)
                bottomMargin = dp(8)
            }
            setOnClickListener { toggleVoiceDictation() }
        }
        root.addView(panelMicBtn)

        // Action Buttons (Confirm Insert / Copy / Save Note)
        val actionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        panelInsertBtn = actionButton("Вставить", "#22D3EE", "#0F172A") {
            val text = panelPreviewEdit?.text?.toString().orEmpty().trim()
            if (text.isBlank()) {
                panelStatusText?.text = "Нет текста для вставки"
                return@actionButton
            }
            val replace = replaceSelectedMode
            hidePanel(stopSpeech = true)
            mainHandler.postDelayed({
                commitTextToTrackedField(text, replace)
                if (floatingEnabled) showBubble()
            }, 90L)
        }
        val copyBtn = actionButton("Копия", "#1E293B", "#F8FAFC") {
            val text = panelPreviewEdit?.text?.toString().orEmpty().trim()
            if (text.isNotBlank()) {
                copyToClipboard(text)
                hidePanel(stopSpeech = true)
                if (floatingEnabled) showBubble()
            }
        }
        val saveBtn = actionButton("Заметка", "#334155", "#F8FAFC") {
            val text = panelPreviewEdit?.text?.toString().orEmpty().trim()
            if (text.isNotBlank()) {
                serviceScope.launch {
                    AutoPenGraph.notesRepository.createNoteFromDictation(
                        rawTranscript = text,
                        processedText = text,
                        audioFilePath = null,
                        durationMs = 0L,
                        segments = emptyList(),
                        styleId = BuiltInStyles.all[selectedStyleIndex].id,
                        sourceLanguage = SpeechLanguage.entries[selectedLangIndex].bcp47,
                        targetLanguage = "ru-RU",
                        modelUsed = "floating_mic",
                        providerId = "floating_mic"
                    )
                    Toast.makeText(this@FloatingVoiceAccessibilityService, "Сохранено в Cough-n-Noir", Toast.LENGTH_SHORT).show()
                }
            }
        }
        actionRow.addView(panelInsertBtn, weightParams(1.2f))
        actionRow.addView(copyBtn, weightParams(0.9f))
        actionRow.addView(saveBtn, weightParams(1f))
        root.addView(actionRow)

        val panelParams = WindowManager.LayoutParams(
            maxW,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM
            y = dp(48)
        }

        runCatching {
            windowManager.addView(root, panelParams)
            panelView = root
        }
    }

    private fun hidePanel(stopSpeech: Boolean) {
        isPanelOpen = false
        if (stopSpeech) {
            activeJob?.cancel()
            stopListeningIfActive()
        }
        panelView?.let { v ->
            runCatching { windowManager.removeView(v) }
        }
        panelView = null
        panelStatusText = null
        panelTargetText = null
        panelPreviewEdit = null
        panelMicBtn = null
        panelLangBtn = null
        panelStyleBtn = null
        panelTranslateBtn = null
        panelInsertBtn = null
    }

    private fun refreshFocusSnapshotBeforeOpening() {
        val focused = runCatching {
            rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        }.getOrNull()
        if (focused != null && focused.packageName?.toString() != packageName) {
            if (AccessibilityInputGuard.isPasswordField(focused.isPassword, focused.inputType)) {
                trackedEditableNode = null
                trackedPackageName = focused.packageName?.toString()
                isPasswordBlocked = true
            } else if (focused.isEditable) {
                trackedEditableNode = focused
                trackedPackageName = focused.packageName?.toString()
                isPasswordBlocked = false
            }
        }
    }

    private fun updateTargetBanner(tv: TextView) {
        when {
            isPasswordBlocked -> {
                tv.text = "Защита пароля активна — вставка заблокирована"
                tv.setTextColor(Color.parseColor("#F43F5E"))
            }
            trackedEditableNode != null -> {
                val appLabel = trackedPackageName?.substringAfterLast('.') ?: "активное поле"
                tv.text = "Поле ввода: $appLabel"
                tv.setTextColor(Color.parseColor("#22D3EE"))
            }
            else -> {
                tv.text = "Поле не выбрано · результат можно скопировать"
                tv.setTextColor(Color.parseColor("#94A3B8"))
            }
        }
    }

    private fun toggleVoiceDictation() {
        val hasMic = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            panelStatusText?.text = "Нет разрешения RECORD_AUDIO — открываю Cough-n-Noir"
            val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
            return
        }

        if (!isListening) {
            isListening = true
            replaceSelectedMode = false
            panelMicBtn?.text = "⏹  СТОП И ОБРАБОТАТЬ"
            panelMicBtn?.background = roundedDrawable("#F43F5E", 14)
            panelMicBtn?.setTextColor(Color.WHITE)
            panelStatusText?.text = "Слушаю речь..."
            val lang = SpeechLanguage.entries[selectedLangIndex].bcp47
            AutoPenGraph.liveSpeech.start(lang)
            activeJob?.cancel()
            activeJob = serviceScope.launch {
                AutoPenGraph.liveSpeech.partialText.collect { partial ->
                    if (isListening && partial.isNotBlank()) {
                        panelPreviewEdit?.setText(partial)
                    }
                }
            }
        } else {
            isListening = false
            panelMicBtn?.text = "🎤  НАЧАТЬ ДИКТОВКУ"
            panelMicBtn?.background = roundedDrawable("#22D3EE", 14)
            panelMicBtn?.setTextColor(Color.parseColor("#0F172A"))
            val segments = AutoPenGraph.liveSpeech.stop()
            val raw = segments.joinToString(" ") { it.text }.trim()
            if (raw.isBlank()) {
                panelStatusText?.text = "Речь не распознана"
                return
            }
            processDictatedText(raw)
        }
    }

    private fun processDictatedText(raw: String) {
        panelStatusText?.text = "Обработка ИИ..."
        val styleId = if (translateEnabled) "translation" else BuiltInStyles.all[selectedStyleIndex].id
        activeJob?.cancel()
        activeJob = serviceScope.launch {
            runCatching {
                var finalOut = raw
                AutoPenGraph.notesRepository.processTranscriptStream(raw, styleId).collect { evt ->
                    when (evt) {
                        is LlmStreamEvent.Delta -> panelPreviewEdit?.setText(evt.accumulatedText)
                        is LlmStreamEvent.Completed -> finalOut = evt.fullText
                    }
                }
                panelPreviewEdit?.setText(finalOut)
                panelStatusText?.text = "Готово — проверьте перед вставкой"
            }.onFailure { err ->
                panelPreviewEdit?.setText(raw)
                panelStatusText?.text = "Ошибка ИИ (${err.localizedMessage}); показан оригинал"
            }
        }
    }

    private fun rewriteFocusedFieldText() {
        val node = trackedEditableNode
        if (isPasswordBlocked || node == null) {
            panelStatusText?.text = "Нет доступного текстового поля для правки"
            return
        }
        node.refresh()
        if (AccessibilityInputGuard.isPasswordField(node.isPassword, node.inputType)) {
            isPasswordBlocked = true
            trackedEditableNode = null
            panelStatusText?.text = "Поле пароля защищено — правка невозможна"
            return
        }
        val fullText = node.text?.toString().orEmpty()
        val selStart = node.textSelectionStart
        val selEnd = node.textSelectionEnd
        val snippet = if (selStart >= 0 && selEnd > selStart && selEnd <= fullText.length) {
            fullText.substring(selStart, selEnd)
        } else {
            fullText
        }.trim()

        if (snippet.isBlank()) {
            panelStatusText?.text = "Текстовое поле пустое"
            return
        }
        replaceSelectedMode = true
        val style = BuiltInStyles.all[selectedStyleIndex]
        val instruction = if (translateEnabled) {
            "Translate to ${SpeechLanguage.entries[selectedLangIndex].label} preserving meaning."
        } else {
            "Rewrite cleanly in style '${style.name}': ${style.systemPrompt}"
        }
        panelStatusText?.text = "ИИ-правка фрагмента..."
        activeJob?.cancel()
        activeJob = serviceScope.launch {
            runCatching {
                val (edited, _) = AutoPenGraph.notesRepository.voiceEditText(snippet, instruction)
                panelPreviewEdit?.setText(edited)
                panelStatusText?.text = "Правка готова — нажмите «Вставить»"
            }.onFailure { err ->
                panelStatusText?.text = "Ошибка ИИ-правки: ${err.localizedMessage}"
            }
        }
    }

    private fun commitTextToTrackedField(textToInsert: String, replaceSelectionOrAll: Boolean) {
        if (isPasswordBlocked) {
            copyToClipboard(textToInsert)
            Toast.makeText(this, "Поле пароля защищено — скопировано в буфер", Toast.LENGTH_SHORT).show()
            return
        }

        val node = trackedEditableNode?.takeIf { it.refresh() }
            ?: runCatching { rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) }.getOrNull()

        if (node == null || node.packageName?.toString() == packageName) {
            copyToClipboard(textToInsert)
            Toast.makeText(this, "Поле недоступно — текст скопирован", Toast.LENGTH_SHORT).show()
            return
        }
        if (AccessibilityInputGuard.isPasswordField(node.isPassword, node.inputType)) {
            copyToClipboard(textToInsert)
            Toast.makeText(this, "Поле пароля защищено — вставка отменена", Toast.LENGTH_SHORT).show()
            return
        }

        val isShowingHint = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            node.isShowingHintText
        } else {
            false
        }
        val existing = if (isShowingHint) "" else node.text?.toString()
        val selStart = node.textSelectionStart
        val selEnd = node.textSelectionEnd
        val replaceAll = replaceSelectionOrAll && (selStart < 0 || selEnd <= selStart)
        val merged = AccessibilityInputGuard.mergeTextAtSelection(
            existingText = existing,
            selectionStart = selStart,
            selectionEnd = selEnd,
            inserted = textToInsert,
            replaceAllIfHint = isShowingHint || replaceAll
        )

        val setArgs = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, merged)
        }
        val setOk = runCatching {
            node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, setArgs)
        }.getOrDefault(false)

        if (setOk) {
            Toast.makeText(this, "Текст вставлен", Toast.LENGTH_SHORT).show()
            return
        }

        // Fallback to ACTION_PASTE via clipboard if target app blocks ACTION_SET_TEXT
        copyToClipboard(textToInsert, showToast = false)
        val pasteOk = runCatching {
            node.performAction(AccessibilityNodeInfo.ACTION_PASTE)
        }.getOrDefault(false)
        Toast.makeText(
            this,
            if (pasteOk) "Текст вставлен" else "Скопировано в буфер — вставьте вручную",
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun stopListeningIfActive() {
        if (isListening) {
            isListening = false
            runCatching { AutoPenGraph.liveSpeech.stop() }
        }
    }

    private fun copyToClipboard(text: String, showToast: Boolean = true) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("Cough-n-Noir", text))
        if (showToast) {
            Toast.makeText(this, "Скопировано в буфер обмена", Toast.LENGTH_SHORT).show()
        }
    }

    private fun chipButton(label: String, onClick: () -> Unit): Button = Button(this).apply {
        text = label
        textSize = 11f
        isAllCaps = false
        setTextColor(Color.parseColor("#E2E8F0"))
        background = roundedDrawable("#1E293B", 10)
        minHeight = dp(38)
        setPadding(dp(6), dp(2), dp(6), dp(2))
        setOnClickListener { onClick() }
    }

    private fun smallButton(label: String, onClick: () -> Unit): Button = Button(this).apply {
        text = label
        textSize = 13f
        isAllCaps = false
        setTextColor(Color.parseColor("#94A3B8"))
        background = roundedDrawable("#1E293B", 12)
        minHeight = dp(36)
        minWidth = dp(40)
        setPadding(dp(8), dp(2), dp(8), dp(2))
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
            minHeight = dp(44)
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
