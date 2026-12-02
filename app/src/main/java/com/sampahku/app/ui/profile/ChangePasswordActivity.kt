package com.sampahku.app.ui.profile

import android.os.Bundle
import android.text.method.PasswordTransformationMethod
import android.widget.EditText
import android.widget.ImageView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.sampahku.app.R
import com.sampahku.app.data.repository.AuthRepository
import com.sampahku.app.databinding.ActivityChangePasswordBinding

class ChangePasswordActivity : AppCompatActivity() {
    private lateinit var b: ActivityChangePasswordBinding
    private val auth = AuthRepository()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityChangePasswordBinding.inflate(layoutInflater)
        setContentView(b.root)
        b.btnBack.setOnClickListener { finish() }
        toggle(b.etLama, b.eye1); toggle(b.etBaru, b.eye2); toggle(b.etKonf, b.eye3)
        b.btnSimpan.setOnClickListener { simpan() }
    }

    private fun toggle(et: EditText, iv: ImageView) {
        var show = false
        iv.setOnClickListener {
            show = !show
            et.transformationMethod = if (show) null else PasswordTransformationMethod.getInstance()
            et.setSelection(et.text.length)
            iv.setImageResource(if (show) R.drawable.ic_eye_off else R.drawable.ic_eye)
        }
    }

    private fun simpan() {
        val lama = b.etLama.text.toString(); val baru = b.etBaru.text.toString(); val konf = b.etKonf.text.toString()
        when {
            lama.isEmpty() -> { b.etLama.error = getString(R.string.err_pw_lama_required); b.etLama.requestFocus() }
            baru.length < 6 -> { b.etBaru.error = getString(R.string.err_pw_min_short); b.etBaru.requestFocus() }
            baru == lama -> { b.etBaru.error = getString(R.string.err_pw_baru_beda); b.etBaru.requestFocus() }
            baru != konf -> { b.etKonf.error = getString(R.string.err_konf_beda); b.etKonf.requestFocus() }
            else -> {
                b.btnSimpan.isEnabled = false // cegah ketukan ganda selama proses ke server
                auth.changePassword(lama, baru) { err ->
                    b.btnSimpan.isEnabled = true
                    if (err == null) { Toast.makeText(this, getString(R.string.toast_pw_changed), Toast.LENGTH_SHORT).show(); finish() }
                    else { b.etLama.error = err; b.etLama.requestFocus() }
                }
            }
        }
    }
}
