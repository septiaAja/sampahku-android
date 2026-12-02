package com.sampahku.app.ui.auth

import android.app.DatePickerDialog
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
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.sampahku.app.R
import com.sampahku.app.databinding.ActivityRegisterBinding
import com.sampahku.app.viewmodel.AuthState
import com.sampahku.app.viewmodel.AuthViewModel
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class RegisterActivity : AppCompatActivity() {
    private lateinit var b: ActivityRegisterBinding
    private val vm: AuthViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityRegisterBinding.inflate(layoutInflater)
        setContentView(b.root)

        setupLoginText()

        b.btnBack.setOnClickListener { finish() }
        b.btnRegister.setOnClickListener { attempt() }
        b.tvLogin.setOnClickListener { finish() }

        val showJkDialog = {
            val options = arrayOf(getString(R.string.laki_laki), "Perempuan")
            val current = b.etJenisKelamin.text.toString()
            val selectedIndex = if (current == "Perempuan") 1 else 0
            AlertDialog.Builder(this)
                .setTitle(getString(R.string.dlg_pilih_jk))
                .setSingleChoiceItems(options, selectedIndex) { dialog, which ->
                    b.etJenisKelamin.setText(options[which])
                    b.tilJenisKelamin.error = null
                    dialog.dismiss()
                }
                .setNegativeButton(getString(R.string.btn_batal), null)
                .show()
        }
        b.etJenisKelamin.setOnClickListener { showJkDialog() }
        b.tilJenisKelamin.setOnClickListener { showJkDialog() }
        b.tilJenisKelamin.setEndIconOnClickListener { showJkDialog() }

        val showDatePicker = {
            val cal = Calendar.getInstance()
            val existing = b.etTanggalLahir.text.toString().trim()
            if (existing.isNotEmpty()) {
                try {
                    val fmt = SimpleDateFormat("dd/MM/yyyy", Locale("id", "ID"))
                    fmt.parse(existing)?.let { cal.time = it }
                } catch (_: Exception) {}
            }
            val dpd = DatePickerDialog(
                this,
                { _, y, m, d ->
                    val c = Calendar.getInstance().apply { set(y, m, d) }
                    val fmt = SimpleDateFormat("dd/MM/yyyy", Locale("id", "ID"))
                    b.etTanggalLahir.setText(fmt.format(c.time))
                    b.tilTanggalLahir.error = null
                },
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH),
                cal.get(Calendar.DAY_OF_MONTH)
            )
            dpd.datePicker.maxDate = System.currentTimeMillis()
            dpd.show()
        }
        b.tilTanggalLahir.setEndIconOnClickListener { showDatePicker() }

        vm.state.observe(this) { s ->
            val loading = s is AuthState.Loading
            b.progress.visibility = if (loading) View.VISIBLE else View.GONE
            b.btnRegister.isEnabled = !loading
            when (s) {
                is AuthState.Success -> {
                    vm.consume()
                    Toast.makeText(this, getString(R.string.msg_register_success), Toast.LENGTH_LONG).show()
                    finish()
                }
                is AuthState.Error -> { vm.consume(); Toast.makeText(this, s.message, Toast.LENGTH_LONG).show() }
                else -> {}
            }
        }
    }

    private fun setupLoginText() {
        val text = getString(R.string.sudah_punya_akun_masuk)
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

    private fun attempt() {
        val nama = b.etNama.text.toString().trim()
        val email = b.etEmail.text.toString().trim()
        val hp = b.etHp.text.toString().trim()
        val jenisKelamin = b.etJenisKelamin.text.toString().ifEmpty { getString(R.string.laki_laki) }
        val tanggalLahir = b.etTanggalLahir.text.toString().trim()
        val pw = b.etPassword.text.toString()
        val conf = b.etConfirm.text.toString()
        listOf(b.tilNama, b.tilEmail, b.tilHp, b.tilJenisKelamin, b.tilTanggalLahir, b.tilPassword, b.tilConfirm).forEach { it.error = null }
        when {
            nama.isEmpty() -> b.tilNama.error = getString(R.string.err_nama_required)
            nama.length < 2 -> b.tilNama.error = getString(R.string.err_nama_min)
            nama.length > 50 -> b.tilNama.error = getString(R.string.err_nama_max)
            !Patterns.EMAIL_ADDRESS.matcher(email).matches() -> b.tilEmail.error = getString(R.string.err_email_invalid)
            hp.isNotEmpty() && !hp.matches(Regex("^\\+?[0-9]{9,15}$")) -> b.tilHp.error = getString(R.string.err_hp_invalid)
            tanggalLahir.isEmpty() -> b.tilTanggalLahir.error = getString(R.string.err_tgl_lahir_required)
            pw.length < 6 -> b.tilPassword.error = getString(R.string.err_password_min)
            pw != conf -> b.tilConfirm.error = getString(R.string.err_confirm_mismatch)
            else -> vm.register(nama, email, pw, hp, jenisKelamin, tanggalLahir)
        }
    }
}
