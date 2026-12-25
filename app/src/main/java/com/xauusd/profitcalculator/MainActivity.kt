package com.xauusd.profitcalculator

import android.app.Activity
import android.os.Bundle
import android.graphics.Typeface
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.*
import android.text.InputType
import org.json.JSONArray
import kotlin.math.ceil
import kotlin.math.max

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("trading_day", MODE_PRIVATE) }
    private val trades = mutableListOf<Double>()
    private lateinit var root: LinearLayout
    private lateinit var targetInput: EditText
    private lateinit var profitInput: EditText
    private lateinit var lossInput: EditText
    private lateinit var summary: LinearLayout
    private lateinit var historyBox: LinearLayout
    private var historyVisible = false
    private var target = 85.0
    private var winAmount = 5.0
    private var lossAmount = 5.0

    private val green = Color.rgb(22, 163, 74)
    private val red = Color.rgb(220, 38, 38)
    private val ink = Color.rgb(30, 41, 59)
    private val muted = Color.rgb(100, 116, 139)
    private val pale = Color.rgb(241, 245, 249)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        loadState()
        buildScreen()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun label(text: String, size: Float = 14f, color: Int = ink, bold: Boolean = false): TextView =
        TextView(this).apply {
            this.text = text
            textSize = size
            setTextColor(color)
            if (bold) setTypeface(null, Typeface.BOLD)
        }

    private fun field(value: String): EditText = EditText(this).apply {
        setText(value)
        textSize = 17f
        setTextColor(Color.rgb(30, 41, 59))
        setHintTextColor(Color.rgb(148, 163, 184))
        hint = "0.00"
        inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        setSingleLine(true)
        setSelectAllOnFocus(true)
        setPadding(dp(12), 0, dp(12), 0)
        background = android.graphics.drawable.GradientDrawable().apply {
            setColor(Color.WHITE); cornerRadius = dp(10).toFloat()
            setStroke(dp(1), Color.rgb(203, 213, 225))
        }
    }

    private fun button(text: String, color: Int, action: () -> Unit): Button =
        Button(this).apply {
            this.text = text
            setTextColor(Color.WHITE)
            backgroundTintList = android.content.res.ColorStateList.valueOf(color)
            setOnClickListener { action() }
        }

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(14), dp(12), dp(14), dp(12))
        background = android.graphics.drawable.GradientDrawable().apply {
            setColor(pale); cornerRadius = dp(14).toFloat()
        }
    }

    private fun addGap(parent: LinearLayout, height: Int = 10) {
        parent.addView(View(this), LinearLayout.LayoutParams(1, dp(height)))
    }

    private fun buildScreen() {
        val scroll = ScrollView(this)
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(24))
            setBackgroundColor(Color.WHITE)
        }
        scroll.addView(root)
        setContentView(scroll)

        root.addView(label("XAUUSD", 27f, ink, true))
        root.addView(label("ДНЕВНОЙ КАЛЬКУЛЯТОР ПРИБЫЛИ", 12f, muted, true))
        addGap(root, 18)

        root.addView(label("Дневная цель прибыли ($)", 13f, muted, true))
        targetInput = field(target.toString())
        targetInput.setOnEditorActionListener { _, _, _ -> targetInput.clearFocus(); refresh(); true }
        targetInput.setOnFocusChangeListener { _, hasFocus -> if (!hasFocus && ::summary.isInitialized) refresh() }
        root.addView(targetInput, LinearLayout.LayoutParams(-1, dp(50)))
        addGap(root, 12)

        summary = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        root.addView(summary)
        addGap(root, 14)

        root.addView(label("ЗАПИСАТЬ СДЕЛКУ", 14f, ink, true))
        addGap(root, 6)
        val fields = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val winCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val lossCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        winCol.addView(label("Прибыль ($)", 12f, muted))
        profitInput = field(winAmount.toString())
        winCol.addView(profitInput, LinearLayout.LayoutParams(-1, dp(48)))
        lossCol.addView(label("Убыток ($)", 12f, muted))
        lossInput = field(lossAmount.toString())
        lossCol.addView(lossInput, LinearLayout.LayoutParams(-1, dp(48)))
        fields.addView(winCol, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(6) })
        fields.addView(lossCol, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(6) })
        root.addView(fields)
        addGap(root, 8)

        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(button("+ ПРИБЫЛЬ", green) { addTrade(absValue(profitInput), true) },
            LinearLayout.LayoutParams(0, dp(52), 1f).apply { marginEnd = dp(5) })
        actions.addView(button("− УБЫТОК", red) { addTrade(absValue(lossInput), false) },
            LinearLayout.LayoutParams(0, dp(52), 1f).apply { marginStart = dp(5) })
        root.addView(actions)
        addGap(root, 16)

        val neededCard = card()
        neededCard.addView(label("ЕЩЁ ПРИБЫЛЬНЫХ СДЕЛОК НУЖНО", 12f, muted, true))
        val neededText = label("", 42f, green, true)
        neededCard.addView(neededText)
        val neededSub = label("", 16f, ink, true)
        neededCard.addView(neededSub)
        val condition = label("При условии отсутствия новых убытков.", 12f, muted)
        neededCard.addView(condition)
        root.addView(neededCard)
        addGap(root, 14)

        val streakRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        streakRow.addView(label("Серия убытков подряд", 16f, ink, true),
            LinearLayout.LayoutParams(0, -2, 1f))
        val streakText = label("0", 30f, ink, true)
        streakRow.addView(streakText)
        root.addView(streakRow)
        addGap(root, 8)

        val counts = label("", 12f, muted)
        root.addView(counts)
        addGap(root, 12)

        val historyHeader = TextView(this).apply {
            text = "История сделок     ▾"
            textSize = 15f
            setTextColor(ink)
            setTypeface(null, Typeface.BOLD)
            setPadding(0, dp(10), 0, dp(10))
            setOnClickListener {
                historyVisible = !historyVisible
                historyBox.visibility = if (historyVisible) View.VISIBLE else View.GONE
                text = if (historyVisible) "История сделок     ▴" else "История сделок     ▾"
            }
        }
        root.addView(historyHeader)
        historyBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE }
        root.addView(historyBox)

        root.addView(button("НАЧАТЬ НОВЫЙ ТОРГОВЫЙ ДЕНЬ", Color.rgb(71, 85, 105)) {
            trades.clear()
            target = targetInput.text.toString().toDoubleOrNull()?.coerceAtLeast(0.0) ?: 85.0
            saveState()
            refresh()
            Toast.makeText(this, "Сделки за день сброшены. Цель сохранена.", Toast.LENGTH_SHORT).show()
        })
        // Keep dynamic references for refresh.
        summary.tag = arrayOf(neededText, neededSub, streakText, counts)
        refresh()
    }

    private fun absValue(edit: EditText): Double = edit.text.toString().toDoubleOrNull()?.let { kotlin.math.abs(it) } ?: 0.0

    private fun addTrade(amount: Double, isWin: Boolean) {
        targetInput.clearFocus()
        profitInput.clearFocus()
        lossInput.clearFocus()
        if (amount <= 0) {
            Toast.makeText(this, "Введите сумму больше нуля", Toast.LENGTH_SHORT).show()
            return
        }
        target = targetInput.text.toString().toDoubleOrNull()?.coerceAtLeast(0.0) ?: target
        winAmount = absValue(profitInput).takeIf { it > 0 } ?: winAmount
        lossAmount = absValue(lossInput).takeIf { it > 0 } ?: lossAmount
        trades.add(if (isWin) amount else -amount)
        saveState()
        refresh()
    }

    private fun refresh() {
        target = targetInput.text.toString().toDoubleOrNull()?.coerceAtLeast(0.0) ?: target
        val total = trades.sum()
        val left = target - total
        val wins = trades.count { it > 0 }
        val losses = trades.count { it < 0 }
        val streak = trades.asReversed().takeWhile { it < 0 }.size
        summary.removeAllViews()
        summary.addView(metricCard("Текущий результат", (if (total >= 0) "+" else "") + money(total),
            if (total >= 0) green else red), LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(5) })
        summary.addView(metricCard("Осталось до цели", money(max(0.0, left)),
            if (left <= 0) green else ink), LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(5) })

        val refs = summary.tag as? Array<*>
        val neededText = refs?.getOrNull(0) as? TextView
        val neededSub = refs?.getOrNull(1) as? TextView
        val streakText = refs?.getOrNull(2) as? TextView
        val counts = refs?.getOrNull(3) as? TextView
        val perWin = absValue(profitInput).takeIf { it > 0 } ?: 5.0
        val needed = if (left <= 0) 0 else ceil(left / perWin).toInt()
        neededText?.text = if (left <= 0) "ЦЕЛЬ!" else needed.toString()
        neededSub?.text = if (left <= 0) "Дневная цель достигнута" else "по ${money(perWin)} за сделку"
        streakText?.text = streak.toString()
        streakText?.setTextColor(if (streak >= 5) red else ink)
        counts?.text = "Всего сделок: ${trades.size}     Прибыльных: $wins     Убыточных: $losses"

        historyBox.removeAllViews()
        trades.forEachIndexed { index, value ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(dp(8), dp(8), dp(8), dp(8))
            }
            row.addView(label("Сделка №${index + 1}", 13f, muted), LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(label((if (value > 0) "+" else "") + money(value), 14f,
                if (value > 0) green else red, true))
            historyBox.addView(row)
        }
        if (historyVisible) historyBox.visibility = View.VISIBLE
    }

    private fun metricCard(title: String, value: String, color: Int): LinearLayout {
        val c = card()
        c.addView(label(title, 11f, muted, true))
        c.addView(label(value, 25f, color, true))
        return c
    }

    private fun money(v: Double) = "$" + String.format(java.util.Locale.US, "%.2f", v)

    private fun saveState() {
        val arr = JSONArray()
        trades.forEach { arr.put(it) }
        prefs.edit()
            .putString("trades", arr.toString())
            .putString("target", targetInputOrValue())
            .putString("profit", profitInputOrValue())
            .putString("loss", lossInputOrValue())
            .apply()
    }

    private fun targetInputOrValue() = if (::targetInput.isInitialized) targetInput.text.toString() else target.toString()
    private fun profitInputOrValue() = if (::profitInput.isInitialized) profitInput.text.toString() else winAmount.toString()
    private fun lossInputOrValue() = if (::lossInput.isInitialized) lossInput.text.toString() else lossAmount.toString()

    private fun loadState() {
        target = prefs.getString("target", "85")?.toDoubleOrNull() ?: 85.0
        winAmount = prefs.getString("profit", "5")?.toDoubleOrNull() ?: 5.0
        lossAmount = prefs.getString("loss", "5")?.toDoubleOrNull() ?: 5.0
        val arr = try { JSONArray(prefs.getString("trades", "[]")) } catch (_: Exception) { JSONArray() }
        for (i in 0 until arr.length()) trades.add(arr.optDouble(i, 0.0))
    }
}
