package com.lafz.keyboard

import android.app.Activity
import android.content.ComponentName
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Looper
import android.provider.Settings
import android.text.InputType
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodInfo
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import android.widget.TextView
import org.junit.Assert.assertEquals
import android.widget.ScrollView
import androidx.core.widget.NestedScrollView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.github.takahirom.roborazzi.captureRoboImage
import com.lafz.keyboard.ai.Correction
import com.lafz.keyboard.ai.Mistake
import com.lafz.keyboard.ai.Versions
import com.lafz.keyboard.data.Contact
import com.lafz.keyboard.data.Relation
import com.lafz.keyboard.ime.KeyboardController
import com.lafz.keyboard.ime.KeyboardScreen
import com.lafz.keyboard.ime.Layout
import com.lafz.keyboard.ime.Panel
import com.lafz.keyboard.ime.Result
import com.lafz.keyboard.service.Voice
import com.lafz.keyboard.ui.dp
import com.lafz.keyboard.ui.showIf
import com.lafz.keyboard.ui.showSmart
import com.lafz.keyboard.ui.theme.Navy
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import java.time.Duration

/** Shared set-up for the pictures in app/build/shots. */
abstract class Shots {
    protected val context get() = RuntimeEnvironment.getApplication()!!
    protected val graph = RuntimeEnvironment.getApplication().graph

    /** Lets animations and answers come to an end, then takes the picture. */
    protected fun snap(name: String, activity: Activity) {
        rest(1500)
        Thread.sleep(150)
        rest(1500)
        activity.window.decorView.captureRoboImage("build/shots/$name.png")
        assertEquals("Lists that are cut off", emptyList<String>(), cutLists(activity.window.decorView))
    }

    /** A list inside a scrolling page has to show all its rows at once. A plain ScrollView once hid every row below the first screen. */
    protected fun cutLists(view: View, scrolls: Boolean = false): List<String> {
        if (view.visibility != View.VISIBLE) return emptyList()
        val manager = (view as? RecyclerView)?.layoutManager as? LinearLayoutManager
        if (scrolls && manager != null && manager.orientation == RecyclerView.VERTICAL && manager.childCount < manager.itemCount) {
            return listOf("${view.resources.getResourceEntryName(view.id)} shows ${manager.childCount} of ${manager.itemCount} rows")
        }
        if (view !is ViewGroup || view is RecyclerView) return emptyList()
        val inside = scrolls || view is ScrollView || view is NestedScrollView
        return (0 until view.childCount).flatMap { cutLists(view.getChildAt(it), inside) }
    }

    protected fun rest(millis: Long = 50) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(millis))

    protected fun fill() {
        listOf(Contact(name = "Sir Ahmed", relation = Relation.Teacher), Contact(name = "Ammi", relation = Relation.Elder), Contact(name = "Bilal", relation = Relation.Friend)).forEach(graph.store::save)
        graph.store.record("Rewrite", "sir i am not come tomorrow", "Dear Sir, I will not be able to attend class tomorrow because I am unwell. Kindly grant me leave for one day.", "Chat")
        graph.store.record("Convert", "kal milte hain", "کل ملتے ہیں، ان شاء اللہ", "Chat")
        waitUntil { graph.store.history.size >= 2 }
        graph.settings.update { it.copy(onboarded = true, aiConsent = true, name = "Hania") }
    }

    /** Tells Android that Lafz is switched on, and maybe that it is the chosen keyboard. */
    protected fun keyboardIsOn(chosen: Boolean) {
        val id = ComponentName(context, "com.lafz.keyboard.ime.LafzIme").flattenToShortString()
        val info = InputMethodInfo(context.packageName, "com.lafz.keyboard.ime.LafzIme", "Lafz", null)
        shadowOf(context.getSystemService(InputMethodManager::class.java)).setEnabledInputMethodInfoList(listOf(info))
        Settings.Secure.putString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD, if (chosen) id else "")
    }

    protected fun open(dark: Boolean = false): MainActivity {
        RuntimeEnvironment.setQualifiers(if (dark) "+night" else "+notnight")
        return Robolectric.buildActivity(MainActivity::class.java).setup().get()
    }

    protected fun app(route: String, name: String, dark: Boolean = false) {
        fill()
        keyboardIsOn(chosen = true)
        val main = open(dark)
        if (route != "home") main.open(route)
        snap(name, main)
    }

    protected fun signIn(name: String, then: (MainActivity) -> Unit = {}) {
        val main = open()
        show(main, com.lafz.keyboard.ui.screens.SignInFragment())
        then(main)
        snap(name, main)
    }

    private fun show(main: MainActivity, fragment: Fragment) {
        main.supportFragmentManager.beginTransaction().replace(R.id.fragmentContainer, fragment).commitNow()
        main.findViewById<View>(R.id.tabBar).showIf(false)
    }

    /** [clicks] is how often the big button is pressed first. */
    protected fun onboarding(name: String, clicks: Int = 0) {
        graph.settings.update { it.copy(onboarded = false) }
        keyboardIsOn(chosen = false)
        val main = open()
        repeat(clicks) { main.findViewById<View>(R.id.btnNext).performClick(); rest() }
        snap(name, main)
    }

    protected fun keyboard(name: String, theme: String = "midnight", typed: String = "", password: Boolean = false, change: (KeyboardController) -> Unit = {}) {
        fill()
        graph.settings.update { it.copy(theme = theme) }
        val field = FakeEditor().apply { text = typed }
        val keys = KeyboardController(graph, field)
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val screen = KeyboardScreen(activity, graph, keys, Voice(context))
        keys.start(EditorInfo().apply { packageName = "com.whatsapp"; inputType = InputType.TYPE_CLASS_TEXT or (if (password) InputType.TYPE_TEXT_VARIATION_PASSWORD else 0) })
        graph.predictor
        change(keys)
        activity.window.setBackgroundDrawableResource(R.color.bg)
        activity.setContentView(chat(activity, field.text, screen.view))
        activity.actionBar?.hide()
        snap(name, activity)
        screen.close()
    }

    /** A chat above the keyboard, so the picture looks like daily use. */
    private fun chat(activity: Activity, text: String, keys: View): View {
        val themed = ContextThemeWrapper(activity, R.style.Theme_Lafz)
        val box = LinearLayout(themed)
        box.orientation = LinearLayout.VERTICAL
        box.gravity = Gravity.BOTTOM
        box.clipChildren = false
        box.setBackgroundColor(ContextCompat.getColor(themed, R.color.bg))
        fun bubble(words: String, round: Int, wide: Boolean, color: Int) {
            val view = TextView(themed, null, 0, R.style.Text_Body)
            view.showSmart(words)
            view.setTextColor(color)
            view.setPadding(16.dp, 14.dp, 16.dp, 14.dp)
            view.background = GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = round.dp.toFloat() }
            val place = LinearLayout.LayoutParams(if (wide) ViewGroup.LayoutParams.MATCH_PARENT else 290.dp, ViewGroup.LayoutParams.WRAP_CONTENT)
            place.setMargins(14.dp, 14.dp, 14.dp, 14.dp)
            box.addView(view, place)
        }
        bubble("Beta, assignment kab submit karo ge?", 18, false, Navy)
        bubble(text.ifEmpty { "Message" }, 24, true, if (text.isEmpty()) Color.GRAY else Navy)
        box.addView(keys, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        return box
    }

    /** Finds a view by what is written on it, anywhere on the screen. */
    protected fun find(activity: Activity, text: String): View? {
        fun look(view: View): View? {
            if (view.visibility != View.VISIBLE) return null
            if (view is TextView && view.text.toString() == text) return view
            if (view is ViewGroup) for (i in 0 until view.childCount) look(view.getChildAt(i))?.let { return it }
            return null
        }
        return look(activity.window.decorView)
    }

    protected val rewrites = Result.Rewrites("x", Versions("Sir, I am unwell and cannot attend class tomorrow.", "Dear Sir, I will not be able to attend class tomorrow because I am unwell. Kindly grant me leave.", "Respected Sir, I hope you are well. I am writing to let you know that I am not feeling well and will be unable to attend tomorrow's class."))
    protected val fixes = Result.Fixes("x", Correction("I didn't go to school because I was ill.", listOf(Mistake("didn't went", "didn't go", "After “did”, use the basic form of the verb."), Mistake("becuase", "because", "This is a spelling slip."))))
    protected val poem = Result.Options("x", "Urdu", listOf("میں کل کلاس میں نہیں آ سکوں گا کیونکہ میری طبیعت ٹھیک نہیں ہے۔"))
    protected fun result(r: Result): (KeyboardController) -> Unit = { it.result = r; it.panel = Panel.Result }
    protected fun layout(l: Layout): (KeyboardController) -> Unit = { it.layout = l }
}
