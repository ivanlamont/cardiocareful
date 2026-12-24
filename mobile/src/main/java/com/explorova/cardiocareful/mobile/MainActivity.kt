package com.explorova.cardiocareful.mobile

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.explorova.cardiocareful.mobile.ui.CardioCarefulTheme
import com.explorova.cardiocareful.mobile.ui.EditProfileScreen
import com.explorova.cardiocareful.mobile.ui.ProfilesScreen
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private val viewModel: ProfilesViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CardioCarefulTheme {
                val state by viewModel.state.collectAsState()
                val snackbarHostState = remember { SnackbarHostState() }

                LaunchedEffect(Unit) {
                    viewModel.messages.collect { snackbarHostState.showSnackbar(it) }
                }
                // Keep the watch status current while the app is open.
                LaunchedEffect(Unit) {
                    while (true) {
                        delay(WATCH_STATUS_REFRESH_MILLIS)
                        viewModel.refreshWatchStatus()
                    }
                }

                val bundle = state.bundle
                val editing = state.editing
                when {
                    bundle == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                    editing != null -> EditProfileScreen(
                        profile = editing,
                        isNew = state.editingIsNew,
                        canDelete = bundle.profiles.size > 1,
                        canPreviewOnPhone = viewModel.canPreviewOnPhone,
                        snackbarHostState = snackbarHostState,
                        onSave = { viewModel.saveProfile(it) },
                        onDelete = { viewModel.deleteProfile(editing.id) },
                        onClose = viewModel::closeEditor,
                        onPreviewOnPhone = viewModel::previewOnPhone,
                        onTestOnWatch = viewModel::testOnWatch,
                    )
                    else -> ProfilesScreen(
                        bundle = bundle,
                        watchStatus = state.watchStatus,
                        syncState = state.syncState,
                        snackbarHostState = snackbarHostState,
                        onRefreshWatch = viewModel::refreshWatchStatus,
                        onActivate = viewModel::activate,
                        onEdit = viewModel::startEditing,
                        onNewProfile = viewModel::startNewProfile,
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshWatchStatus()
    }

    private companion object {
        const val WATCH_STATUS_REFRESH_MILLIS = 15_000L
    }
}
