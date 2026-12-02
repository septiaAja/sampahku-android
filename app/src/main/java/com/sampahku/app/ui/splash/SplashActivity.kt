package com.sampahku.app.ui.splash

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import androidx.appcompat.app.AppCompatActivity
import com.sampahku.app.data.repository.AuthRepository
import com.sampahku.app.databinding.ActivitySplashBinding
import com.sampahku.app.ui.auth.LoginActivity
import com.sampahku.app.ui.dashboard.MainActivity
import com.sampahku.app.ui.onboarding.OnboardingActivity
import com.sampahku.app.utils.Prefs

@SuppressLint("CustomSplashScreen")
class SplashActivity : AppCompatActivity() {
    private lateinit var b: ActivitySplashBinding
    private val handler = Handler(Looper.getMainLooper())
    private var progressAnimator: ValueAnimator? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivitySplashBinding.inflate(layoutInflater)
        setContentView(b.root)

        // Setup awal: truk di luar layar sebelah kiri, tagline & loading transparan
        b.containerTruck.translationX = -900f
        b.tvTagline.alpha = 0f
        b.tvTagline.translationY = 30f
        b.tvTagline.scaleX = 0.9f
        b.tvTagline.scaleY = 0.9f
        b.layoutLoading.alpha = 0f

        // 1. Truk datang dari kiri ke tengah layar
        b.containerTruck.animate()
            .translationX(0f)
            .setDuration(1200)
            .setInterpolator(DecelerateInterpolator())
            .start()

        // Roda berputar maju saat truk datang
        b.imgWheelRear.animate()
            .rotationBy(1200f)
            .setDuration(1200)
            .setInterpolator(DecelerateInterpolator())
            .start()

        b.imgWheelFront.animate()
            .rotationBy(1200f)
            .setDuration(1200)
            .setInterpolator(DecelerateInterpolator())
            .start()

        // Efek getaran truk saat sampai
        handler.postDelayed({
            b.containerTruck.animate()
                .translationYBy(-6f)
                .setDuration(100)
                .withEndAction {
                    b.containerTruck.animate()
                        .translationY(0f)
                        .setDuration(100)
                        .start()
                }
                .start()
        }, 450)

        // 2. Tagline & Loading Bar muncul
        handler.postDelayed({
            b.tvTagline.animate()
                .alpha(1f)
                .translationY(0f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(500)
                .setInterpolator(OvershootInterpolator(1.1f))
                .start()

            b.layoutLoading.animate().alpha(1f).setDuration(400).start()

            // Jalankan animasi loading 0% -> 100%
            startLoadingProgress()
        }, 1100)
    }

    private fun startLoadingProgress() {
        progressAnimator = ValueAnimator.ofInt(0, 100).apply {
            duration = 1800 // Durasi loading dari 0% ke 100%
            addUpdateListener { anim ->
                val value = anim.animatedValue as Int
                b.progressBar.progress = value
                b.tvProgressPercent.text = "$value%"
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    handler.postDelayed({ slideOutToRight() }, 200)
                }
            })
            start()
        }
    }

    private fun slideOutToRight() {
        // 3. Ending Animation: Truk, Tagline, & Loading tancap gas pergi keluar layar ke arah kanan!
        b.containerTruck.animate()
            .translationX(1100f)
            .setDuration(800)
            .setInterpolator(AccelerateInterpolator())
            .start()

        b.imgWheelRear.animate()
            .rotationBy(1080f)
            .setDuration(800)
            .setInterpolator(AccelerateInterpolator())
            .start()

        b.imgWheelFront.animate()
            .rotationBy(1080f)
            .setDuration(800)
            .setInterpolator(AccelerateInterpolator())
            .start()

        b.tvTagline.animate()
            .translationX(1100f)
            .alpha(0f)
            .setDuration(700)
            .setInterpolator(AccelerateInterpolator())
            .start()

        b.layoutLoading.animate()
            .translationX(1100f)
            .alpha(0f)
            .setDuration(700)
            .setInterpolator(AccelerateInterpolator())
            .start()

        handler.postDelayed({ route() }, 850)
    }

    private fun route() {
        val target = when {
            !Prefs.isOnboarded(this) -> OnboardingActivity::class.java
            AuthRepository().isLoggedIn() -> MainActivity::class.java
            else -> LoginActivity::class.java
        }
        startActivity(Intent(this, target))
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
        finish()
    }

    override fun onDestroy() {
        progressAnimator?.cancel()
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}
