package com.lafz.keyboard

import android.Manifest
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.lafz.keyboard.service.Speaker
import com.lafz.keyboard.service.Voice
import com.lafz.keyboard.ui.padForBars
import com.lafz.keyboard.ui.screens.*
import com.lafz.keyboard.ui.showIf

/** The only normal screen of the app. It holds one Fragment at a time and the bar with the four tabs. */
class MainActivity : AppCompatActivity() {
    val speaker by lazy { Speaker(this) }
    val voice by lazy { Voice(this) }

    private lateinit var tabBar: LinearLayout
    private var tab = 0
    private var easyFont = false
    private var question: AlertDialog? = null

    private val askMic = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        easyFont = graph.settings.now.dyslexiaFont
        if (easyFont) setTheme(R.style.Theme_Lafz_Easy)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)

        tabBar = findViewById(R.id.tabBar)
        tabBar.padForBars(top = false, bottom = true)
        for (i in TABS.indices) tabBox(i).setOnClickListener { openTab(i) }

        supportFragmentManager.addOnBackStackChangedListener { showTabBar() }
        onBackPressedDispatcher.addCallback(this, backToHome)

        if (savedInstanceState == null) {
            showStart()
            follow(intent)
        } else {
            tab = savedInstanceState.getInt("tab")
        }
        showTabBar()

        graph.settings.listeners.add(settingsChanged)
        graph.account.listeners.add(accountChanged)
        graph.updates.listeners.add(askAboutUpdate)

        graph.rates.refresh()
        if (savedInstanceState == null) graph.account.report(opened = true)
        graph.updates.check()
        askAboutUpdate()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("tab", tab)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        follow(intent)
    }

    override fun onResume() {
        super.onResume()
        graph.account.catchUp()
    }

    override fun onPause() {
        speaker.stop()
        super.onPause()
    }

    override fun onDestroy() {
        graph.settings.listeners.remove(settingsChanged)
        graph.account.listeners.remove(accountChanged)
        graph.updates.listeners.remove(askAboutUpdate)
        question?.dismiss()
        voice.release()
        speaker.close()
        super.onDestroy()
    }

    // Which screen is open

    /** The app can be used once the first steps are done and, in a build with a server, somebody is logged in. */
    private val ready get() = graph.settings.now.onboarded && !(graph.account.available && graph.account.user == null)
    private var wasReady = false

    private fun showStart() {
        wasReady = ready
        if (!graph.settings.now.onboarded) replace(OnboardingFragment())
        else if (!ready) replace(SignInFragment())
        else openTab(0)
    }

    private fun replace(fragment: Fragment) {
        supportFragmentManager.popBackStack(null, FragmentManager.POP_BACK_STACK_INCLUSIVE)
        supportFragmentManager.beginTransaction()
            .setCustomAnimations(R.anim.fade_in, R.anim.fade_out)
            .replace(R.id.fragmentContainer, fragment)
            .commit()
        showTabBar()
    }

    fun openTab(number: Int) {
        tab = number
        replace(fragmentFor(TABS[number]))
    }

    /** Opens a page on top of the current one. The back button closes it again. */
    fun open(route: String) {
        if (route in TABS) { openTab(TABS.indexOf(route)); return }
        supportFragmentManager.beginTransaction()
            .setCustomAnimations(R.anim.page_in, R.anim.fade_out, R.anim.page_back, R.anim.fade_out)
            .replace(R.id.fragmentContainer, fragmentFor(route))
            .addToBackStack(route)
            .commit()
    }

    private fun fragmentFor(route: String): Fragment = when (route) {
        "tools" -> ToolsFragment()
        "people" -> PeopleFragment()
        "you" -> YouFragment()
        "studio" -> StudioFragment()
        "scan" -> ScanFragment()
        "scam" -> ScamFragment()
        "fonts" -> FontsFragment()
        "convert" -> ConvertFragment()
        "templates" -> TemplatesFragment()
        "look" -> LookFragment()
        "access" -> AccessFragment()
        "typing" -> TypingFragment()
        "style" -> StyleFragment()
        "privacy" -> PrivacyFragment()
        "history" -> HistoryFragment()
        "account" -> AccountFragment()
        "engine" -> EngineFragment()
        "setup" -> SetupFragment()
        "board" -> BoardFragment()
        "update" -> UpdateFragment.of(start = false)
        "update/now" -> UpdateFragment.of(start = true)
        else -> if (route.startsWith("tool/")) ToolFragment.of(route.removePrefix("tool/")) else HomeFragment()
    }

    /** Other parts of Lafz, such as a notification, open a page with intent.putExtra("route", ...). */
    private fun follow(intent: Intent) {
        val route = intent.getStringExtra(ROUTE) ?: return
        if (route == "mic") askMic()
        else if (route in FROM_OUTSIDE && ready) open(route)
    }

    fun askMic() = askMic.launch(Manifest.permission.RECORD_AUDIO)

    /** On Tools, People and You the back button goes to Home first. */
    private val backToHome = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = openTab(0)
    }

    // The tab bar

    private fun tabBox(number: Int) = tabBar.findViewById<LinearLayout>(R.id.tabs).getChildAt(number) as LinearLayout

    private fun showTabBar() {
        val shown = ready && supportFragmentManager.backStackEntryCount == 0
        tabBar.showIf(shown)
        backToHome.isEnabled = shown && tab != 0
        for (i in TABS.indices) {
            val box = tabBox(i)
            val on = i == tab
            val color = ContextCompat.getColor(this, if (on) R.color.ink_on_teal else R.color.tab_off)
            box.setBackgroundResource(if (on) R.drawable.bg_tab_on else 0)
            box.isSelected = on
            (box.getChildAt(0) as ImageView).setColorFilter(color)
            (box.getChildAt(1) as TextView).showIf(on)
            (box.layoutParams as LinearLayout.LayoutParams).weight = if (on) 1.7f else 1f
        }
        tabBar.requestLayout()
    }

    /** White signs on navy or at night, dark signs on light pages. */
    fun colorBars(navyTop: Boolean, navyBottom: Boolean) {
        val night = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        val bars = WindowCompat.getInsetsController(window, findViewById(R.id.fragmentContainer))
        bars.isAppearanceLightStatusBars = !night && !navyTop
        bars.isAppearanceLightNavigationBars = !night && !navyBottom
    }

    // What to do when something changed

    private val settingsChanged = {
        if (graph.settings.now.dyslexiaFont != easyFont) recreate()
        startAgainIfNeeded()
    }
    private val accountChanged = { startAgainIfNeeded() }

    /** Moves on after the first steps or a login, and back to the login after logging out. */
    private fun startAgainIfNeeded() {
        if (ready != wasReady || !graph.settings.now.onboarded && supportFragmentManager.findFragmentById(R.id.fragmentContainer) !is OnboardingFragment) showStart()
    }

    /** Asked when the app opens, as long as the user has said no fewer than three times. */
    private val askAboutUpdate: () -> Unit = {
        val release = graph.updates.state.release
        val updating = supportFragmentManager.findFragmentById(R.id.fragmentContainer) is UpdateFragment
        if (question == null && ready && release != null && !updating && graph.updates.asks) {
            val notes = release.notes.take(4).joinToString("\n") { "•  $it" }
            question = MaterialAlertDialogBuilder(this)
                .setTitle("Lafz ${release.name} is ready")
                .setMessage(notes.ifEmpty { "A newer version can be installed now." })
                .setPositiveButton("Update now") { _, _ -> open("update/now") }
                .setNegativeButton("Not now") { _, _ -> graph.updates.later() }
                .setOnCancelListener { graph.updates.later() }
                .show()
        }
    }

    companion object {
        const val ROUTE = "route"
        private val TABS = listOf("home", "tools", "people", "you")

        /** Only these can be opened by other apps, because this activity is exported. */
        private val FROM_OUTSIDE = setOf("tools", "people", "you", "scan", "scam", "templates", "privacy", "setup", "studio", "board", "update", "update/now")
    }
}
