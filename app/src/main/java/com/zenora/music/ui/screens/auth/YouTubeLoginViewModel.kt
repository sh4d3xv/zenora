package com.zenora.music.ui.screens.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zenora.music.data.auth.YouTubeAccountManager
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface YouTubeSignInState {
    data object Waiting : YouTubeSignInState
    data object Verifying : YouTubeSignInState
    data class Done(val accountName: String) : YouTubeSignInState
    data class Failed(val message: String) : YouTubeSignInState
}

@HiltViewModel
class YouTubeLoginViewModel @Inject constructor(
    private val accountManager: YouTubeAccountManager
) : ViewModel() {

    private val _state = MutableStateFlow<YouTubeSignInState>(YouTubeSignInState.Waiting)
    val state: StateFlow<YouTubeSignInState> = _state.asStateFlow()

    private var submitted = false

    /** Called once per page load when the cookie jar already has an identity. */
    fun complete(cookie: String, authUser: String, visitorData: String?) {
        if (submitted) return
        submitted = true
        _state.value = YouTubeSignInState.Verifying
        viewModelScope.launch {
            accountManager.completeSignIn(cookie, authUser, visitorData)
                .onSuccess { name -> _state.value = YouTubeSignInState.Done(name) }
                .onFailure { error ->
                    submitted = false
                    _state.value = YouTubeSignInState.Failed(
                        error.message ?: "Sign-in failed. Try again."
                    )
                }
        }
    }

    fun retry() {
        submitted = false
        _state.value = YouTubeSignInState.Waiting
    }
}
