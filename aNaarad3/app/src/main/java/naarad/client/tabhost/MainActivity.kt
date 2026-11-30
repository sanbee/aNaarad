/*
 * Copyright (C) 2026 Sanjay Bhatnagar
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should obtain a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */

package naarad.client.tabhost

import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.util.Log
import android.os.Handler
import android.os.Looper
import android.text.Spannable
import android.text.SpannableString
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.view.Gravity
import android.view.View
import android.widget.TextView
import androidx.core.view.WindowCompat
import androidx.fragment.app.FragmentActivity
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.tabs.TabLayout
import com.google.android.material.tabs.TabLayoutMediator
import com.sanbee.anaarad.R

class MainActivity : FragmentActivity(), NaaradPlotFragment.nPlotDataArrivalListener {
    companion object {
        var activeInstance: MainActivity? = null
    }

    var pageAdapter: NaaradPagerAdapter? = null
    private var mViewPager: ViewPager2? = null
    private var mTabLayout: TabLayout? = null
    private var gControlFragment: NaaradControlFragment? = null
    private var gUIHandler: Handler? = null
    private var gRunnableBlinker: mRunnable? = null

    //
    // 1. onStart() and onStop() re-creates Proven Pre-Migration
    //    Behavior: Before the migration, socket polling
    //    (SensorDataSource) was tied to onStart() and onStop(). This
    //    restores that exact, rock-solid lifecycle behavior.
    //
    // 2. Guaranteed Network Readiness: MainActivity.onStart() is called by
    //    Android OS after the Activity comes to the foreground and the OS
    //    has brought network interfaces back online after device/host sleep.
    //
    // 3. Clean Battery & Socket Resource Teardown: MainActivity.onStop()
    //    ensures that when the user locks the screen or moves away from the
    //    app, socket connections and coroutine pings are completely
    //    stopped-preventing socket errors over suspended networks.
    //
    // 4. Future-Proof for Step 5: As we complete the migration in Step 5
    //    (where MainActivity becomes the single host Activity for all tabs),
    //    MainActivity's onStart() and onStop() will continue to serve as the
    //    single, clean source of truth for controlling socket engine
    //    execution.

    override fun onStart() {
        super.onStart()
        Log.d("MainActivity", "onStart() -> startEngine()")
        (application as NaaradApp).socketRepository.startEngine()
    }

    override fun onStop() {
        super.onStop()
        Log.d("MainActivity", "onStop() -> stopEngine()")
        (application as NaaradApp).socketRepository.stopEngine()
    }

    private fun formatTabTitle(icon: String, title: String): CharSequence {
        val fullText = "$icon\n$title"
        val spannable = SpannableString(fullText)
        val titleStart = icon.length + 1
        val titleEnd = fullText.length
        spannable.setSpan(RelativeSizeSpan(0.75f), titleStart, titleEnd, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        spannable.setSpan(StyleSpan(Typeface.BOLD), titleStart, titleEnd, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        return spannable
    }

    internal inner class mRunnable : Runnable {
        var theText: String? = null
        var theColor: Int = 0

        fun setText(thisText: String?, thisColor: Int) {
            theText = thisText
            theColor = thisColor
        }

        override fun run() {
            val tab = mTabLayout?.getTabAt(1) ?: return
            val label = theText ?: "Sensors"
            val customTv = tab.customView as? TextView ?: return

            val prefs = getSharedPreferences("nSettings", MODE_PRIVATE)
            val themeMode = prefs.getInt("themeMode", 0)
            val isNightMode = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            val isDark = when (themeMode) {
                1 -> false
                2 -> true
                else -> isNightMode
            }
            val normalTextColor = if (isDark) Color.parseColor("#F8FAFC") else Color.parseColor("#0F172A")

            customTv.text = formatTabTitle("📈", label)
            if (theColor == Color.GREEN) {
                customTv.setTextColor(Color.GREEN)
            } else {
                customTv.setTextColor(normalTextColor)
            }
        }
    }

    private var isBlinking = false

    override fun onDataArrival(json: String?) {
	val controlFragment = gControlFragment
	// This returns the TextView that was modified by
	// setSensorValues().  Since we don't need it, it is ignored.
	if (json != null && controlFragment != null) {
	    controlFragment.setSensorValues(json)
	}

        if (!isBlinking) {
            isBlinking = true
            gRunnableBlinker?.setText("Sensors", Color.GREEN)
            gUIHandler?.let { handler ->
                gRunnableBlinker?.let { runnable ->
                    handler.post(runnable)
                    handler.postDelayed({
                        runnable.setText("Sensors", Color.WHITE)
                        handler.post(runnable)
                        isBlinking = false
                    }, 250)
                }
            }
        }
    }

    fun applyAppTheme() {
        val prefs = getSharedPreferences("nSettings", MODE_PRIVATE)
        val themeMode = prefs.getInt("themeMode", 0)
        val isNightMode = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val isDark = when (themeMode) {
            1 -> false
            2 -> true
            else -> isNightMode
        }

        val bgColor = if (isDark) Color.parseColor("#0F172A") else Color.parseColor("#F8FAFC")
        val textColor = if (isDark) Color.parseColor("#F8FAFC") else Color.parseColor("#0F172A")

        mTabLayout?.setBackgroundColor(bgColor)
        mTabLayout?.setTabTextColors(textColor, Color.parseColor("#06B6D4"))

        val tabCount = mTabLayout?.tabCount ?: 0
        for (i in 0 until tabCount) {
            val tab = mTabLayout?.getTabAt(i)
            val tv = tab?.customView as? TextView
            if (tv != null) {
                val label = when (i) {
                    0 -> "Controls"
                    1 -> "Sensors"
                    2 -> "Settings"
                    else -> ""
                }
                val icon = when (i) {
                    0 -> "🎛️"
                    1 -> "📈"
                    2 -> "⚙️"
                    else -> ""
                }
                tv.text = formatTabTitle(icon, label)
                tv.setTextColor(textColor)
            }
        }

        window?.statusBarColor = bgColor
        window?.navigationBarColor = bgColor
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !isDark
            isAppearanceLightNavigationBars = !isDark
        }
    }

    override fun onResume() {
        super.onResume()
        applyAppTheme()
        //NaaradViewModel.activeInstance?.onScreenWake()
        val myApp = application as? NaaradApp
        if (myApp != null) {
            mViewPager?.isUserInputEnabled = myApp.swipeState
        }
    }

    // override fun onWindowFocusChanged(hasFocus: Boolean) {
    //     super.onWindowFocusChanged(hasFocus)
    //     if (hasFocus) {
    //         Log.d("MainActivity", "onWindowFocusChanged(true) - unblocking sleeper")
    //         NaaradViewModel.activeInstance?.onScreenWake()
    //     }
    // }

    override fun onCreate(savedInstanceState: Bundle?) {
        activeInstance = this
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val viewPager = findViewById<ViewPager2>(R.id.view_pager).also { mViewPager = it }
        val tabLayout = findViewById<TabLayout>(R.id.tab_layout).also { mTabLayout = it }

        applyAppTheme()

        val controlFragment = NaaradControlFragment.newInstance("Naarad Control Fragment")
        gControlFragment = controlFragment
        val plotFragment = NaaradPlotFragment.newInstanceNPF("Naarad Plot Fragment")
        val settingFragment = NaaradSettingFragment.newInstanceNSF("Naarad Setting Fragment")

        val adapter = NaaradPagerAdapter(this, controlFragment, plotFragment, settingFragment)
        pageAdapter = adapter
        viewPager.adapter = adapter
        viewPager.offscreenPageLimit = 2

        val myApp = application as? NaaradApp
        if (myApp != null) {
            myApp.onSwipeStateChanged = { enabled ->
                mViewPager?.isUserInputEnabled = enabled
            }
            viewPager.isUserInputEnabled = myApp.swipeState
        }

        TabLayoutMediator(tabLayout, viewPager) { tab, position ->
            val (icon, title) = when (position) {
                0 -> "🎛️" to "Controls"
                1 -> "📈" to "Sensors"
                2 -> "⚙️" to "Settings"
                else -> "" to ""
            }
            val prefs = getSharedPreferences("nSettings", MODE_PRIVATE)
            val themeMode = prefs.getInt("themeMode", 0)
            val isNightMode = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            val isDark = when (themeMode) {
                1 -> false
                2 -> true
                else -> isNightMode
            }
            val currentTextColor = if (isDark) Color.parseColor("#F8FAFC") else Color.parseColor("#0F172A")

            val tabTextView = TextView(this).apply {
                text = formatTabTitle(icon, title)
                gravity = Gravity.CENTER
                textAlignment = View.TEXT_ALIGNMENT_CENTER
                setLineSpacing(0f, 1.0f)
                setTextColor(currentTextColor)
                alpha = if (position == viewPager.currentItem) 1.0f else 0.5f
            }
            tab.customView = tabTextView
        }.attach()

        tabLayout.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                tab.customView?.alpha = 1.0f
            }

            override fun onTabUnselected(tab: TabLayout.Tab) {
                tab.customView?.alpha = 0.5f
            }

            override fun onTabReselected(tab: TabLayout.Tab) {}
        })

        gUIHandler = Handler(Looper.getMainLooper())
        gRunnableBlinker = mRunnable()
    }
}
