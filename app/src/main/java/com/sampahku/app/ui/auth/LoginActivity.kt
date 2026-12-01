package com.sampahku.app.ui.auth

import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.text.Spannable
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.util.Patterns
import android.view.View
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.sampahku.app.R
import com.sampahku.app.databinding.ActivityLoginBinding
import com.sampahku.app.ui.dashboard.MainActivity
import com.sampahku.app.viewmodel.AuthState
import com.sampahku.app.viewmodel.AuthViewModel

class LoginActivity : AppCompatActivity() {
    private lateinit var b: ActivityLoginBinding
    private val vm: AuthViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(b.root)

        setupRegisterText()

        b.btnBack.setOnClickListener { finish() }
        b.btnLogin.setOnClickListener { attemptLogin() }
        b.tvRegister.setOnClickListener { startActivity(Intent(this, RegisterActivity::class.java)) }
        b.tvForgot.setOnClickListener {
            val email = b.etEmail.text.toString().trim()
            val intent = Intent(this, ResetPasswordActivity::class.java).apply {
                putExtra("email", email)
            }
            startActivity(intent)
        }

        vm.state.observe(this) { s ->
            val loading = s is AuthState.Loading
            b.progress.visibility = if (loading) View.VISIBLE else View.GONE
            b.btnLogin.isEnabled = !loading
            when (s) {
                is AuthState.Success -> {
                    vm.consume()
                    if (s.action == "login") {
                        startActivity(Intent(this, MainActivity::class.java)); finish()
                    }
                }
                is AuthState.Error -> { vm.consume(); Toast.makeText(this, s.message, Toast.LENGTH_LONG).show() }
                else -> {}
            }
        }
    }

    private fun setupRegisterText() {
        val text = getString(R.string.belum_punya_akun_daftar)
        val spannable = SpannableString(text)
        val target = getString(R.string.link_daftar_sekarang)
        val startIndex = text.indexOf(target)
        if (startIndex != -1) {
            val color = ContextCompat.getColor(this, R.color.green_dark)
            spannable.setSpan(ForegroundColorSpan(color), startIndex, startIndex + target.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            spannable.setSpan(StyleSpan(Typeface.BOLD), startIndex, startIndex + target.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        b.tvRegister.text = spannable
    }

    private fun attemptLogin() {
        val email = b.etEmail.text.toString().trim()
        val pw = b.etPassword.text.toString()
        b.tilEmail.error = null; b.tilPassword.error = null
        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) { b.tilEmail.error = getString(R.string.err_email_invalid); return }
        if (pw.length < 6) { b.tilPassword.error = getString(R.string.err_password_min); return }
        vm.login(email, pw)
    }
}
