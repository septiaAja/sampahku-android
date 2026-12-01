package com.sampahku.app.ui.auth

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
import com.sampahku.app.databinding.ActivityResetPasswordBinding
import com.sampahku.app.viewmodel.AuthState
import com.sampahku.app.viewmodel.AuthViewModel

class ResetPasswordActivity : AppCompatActivity() {
    private lateinit var b: ActivityResetPasswordBinding
    private val vm: AuthViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityResetPasswordBinding.inflate(layoutInflater)
        setContentView(b.root)

        setupLoginText()

        val prefilledEmail = intent.getStringExtra("email") ?: ""
        if (prefilledEmail.isNotEmpty()) {
            b.etEmail.setText(prefilledEmail)
        }

        b.btnBack.setOnClickListener { finish() }
        b.tvLogin.setOnClickListener { finish() }

        b.btnReset.setOnClickListener {
            val email = b.etEmail.text.toString().trim()
            val pass = b.etPassword.text.toString()
            val confirm = b.etConfirm.text.toString()

            b.tilEmail.error = null
            b.tilPassword.error = null
            b.tilConfirm.error = null

            if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                b.tilEmail.error = getString(R.string.err_email_invalid)
                return@setOnClickListener
            }
            if (pass.length < 6) {
                b.tilPassword.error = getString(R.string.err_password_min)
                return@setOnClickListener
            }
            if (pass != confirm) {
                b.tilConfirm.error = getString(R.string.err_confirm_mismatch_cocok)
                return@setOnClickListener
            }

            vm.resetPasswordDirect(email, pass)
        }

        vm.state.observe(this) { s ->
            val loading = s is AuthState.Loading
            b.progress.visibility = if (loading) View.VISIBLE else View.GONE
            b.btnReset.isEnabled = !loading
            when (s) {
                is AuthState.Success -> {
                    vm.consume()
                    if (s.action == "reset") {
                        Toast.makeText(this, getString(R.string.msg_reset_success), Toast.LENGTH_LONG).show()
                        finish()
                    }
                }
                is AuthState.Error -> {
                    vm.consume()
                    Toast.makeText(this, s.message, Toast.LENGTH_LONG).show()
                }
                else -> {}
            }
        }
    }

    private fun setupLoginText() {
        val text = getString(R.string.sudah_ingat_kata_sandi)
        val spannable = SpannableString(text)
        val target = getString(R.string.link_masuk)
        val startIndex = text.indexOf(target)
        if (startIndex != -1) {
            val color = ContextCompat.getColor(this, R.color.green_dark)
            spannable.setSpan(ForegroundColorSpan(color), startIndex, startIndex + target.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            spannable.setSpan(StyleSpan(Typeface.BOLD), startIndex, startIndex + target.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        b.tvLogin.text = spannable
    }
}
