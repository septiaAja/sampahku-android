package com.sampahku.app.ui.onboarding

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import com.sampahku.app.databinding.ActivityOnboardingBinding
import com.sampahku.app.ui.auth.LoginActivity
import com.sampahku.app.utils.Prefs

class OnboardingActivity : AppCompatActivity() {
    private lateinit var b: ActivityOnboardingBinding
    private var page = 1

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityOnboardingBinding.inflate(layoutInflater)
        setContentView(b.root)
        page = savedInstanceState?.getInt("page") ?: 1
        show(page, false)

        b.btnBack1.setOnClickListener { finish() }
        b.btnBack2.setOnClickListener { show(1, true) }
        b.btnNext.setOnClickListener { show(2, true) }
        b.btnStart1.setOnClickListener { show(2, true) }
        b.btnStart2.setOnClickListener { finishOnboarding() }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (page == 2) show(1, true) else finish()
            }
        })
    }

    private fun show(p: Int, animate: Boolean) {
        page = p
        val inV: View = if (p == 1) b.page1 else b.page2
        val outV: View = if (p == 1) b.page2 else b.page1
        outV.visibility = View.GONE
        inV.visibility = View.VISIBLE
        if (animate) { inV.alpha = 0f; inV.animate().alpha(1f).setDuration(350).start() }
    }

    private fun finishOnboarding() {
        Prefs.setOnboarded(this)
        startActivity(Intent(this, LoginActivity::class.java))
        finish()
    }

    override fun onSaveInstanceState(outState: Bundle) { super.onSaveInstanceState(outState); outState.putInt("page", page) }
}
