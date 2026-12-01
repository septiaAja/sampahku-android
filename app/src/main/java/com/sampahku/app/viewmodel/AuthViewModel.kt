package com.sampahku.app.viewmodel

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import com.sampahku.app.data.repository.AuthRepository

sealed class AuthState {
    object Idle : AuthState()
    object Loading : AuthState()
    data class Success(val action: String) : AuthState()
    data class Error(val message: String) : AuthState()
}

class AuthViewModel : ViewModel() {
    private val repo = AuthRepository()
    private val _state = MutableLiveData<AuthState>(AuthState.Idle)
    val state: LiveData<AuthState> = _state

    private fun handle(action: String): (String?) -> Unit = { err ->
        _state.value = if (err == null) AuthState.Success(action) else AuthState.Error(err)
    }

    fun login(email: String, pw: String) { _state.value = AuthState.Loading; repo.login(email, pw, handle("login")) }
    fun register(
        nama: String,
        email: String,
        pw: String,
        hp: String = "",
        jenisKelamin: String = "Laki-laki",
        tanggalLahir: String = ""
    ) {
        _state.value = AuthState.Loading
        repo.register(nama, email, pw, hp, jenisKelamin, tanggalLahir, handle("register"))
    }
    fun deleteAccount() { _state.value = AuthState.Loading; repo.deleteAccount(handle("delete_account")) }
    fun reset(email: String) { _state.value = AuthState.Loading; repo.resetPassword(email, handle("reset")) }
    fun resetPasswordDirect(email: String, newPw: String) {
        _state.value = AuthState.Loading
        repo.resetPasswordLocal(email, newPw, handle("reset"))
    }
    fun consume() { _state.value = AuthState.Idle }
}
