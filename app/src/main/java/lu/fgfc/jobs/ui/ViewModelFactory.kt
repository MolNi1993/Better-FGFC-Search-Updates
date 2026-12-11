package lu.fgfc.jobs.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import lu.fgfc.jobs.AppContainer
import lu.fgfc.jobs.ui.home.HomeViewModel
import lu.fgfc.jobs.ui.jobs.JobsViewModel
import lu.fgfc.jobs.ui.settings.SettingsViewModel

class AppViewModelFactory(private val container: AppContainer) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = when {
        modelClass.isAssignableFrom(HomeViewModel::class.java) -> HomeViewModel(container) as T
        modelClass.isAssignableFrom(JobsViewModel::class.java) -> JobsViewModel(container) as T
        modelClass.isAssignableFrom(SettingsViewModel::class.java) -> SettingsViewModel(container) as T
        else -> throw IllegalArgumentException("Unbekanntes ViewModel: ${modelClass.name}")
    }
}
