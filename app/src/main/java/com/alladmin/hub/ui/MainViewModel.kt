package com.alladmin.hub.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.alladmin.hub.AdminHubApp
import com.alladmin.hub.data.local.SiteEntity
import com.alladmin.hub.data.local.UserPreferences
import com.alladmin.hub.data.remote.DownloadState
import com.alladmin.hub.data.remote.UpdateCheckResult
import com.alladmin.hub.data.remote.UpdateInfo
import com.alladmin.hub.worker.UpdateCheckWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data object Checking : UpdateUiState
    data class Available(val info: UpdateInfo) : UpdateUiState
    data class UpToDate(val currentVersion: String) : UpdateUiState
    data class Message(val text: String) : UpdateUiState
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as AdminHubApp
    private val siteRepository = app.siteRepository
    private val prefsStore = app.preferences
    private val updateService = app.updateService
    val apkDownloader = app.apkDownloader

    val preferences: StateFlow<UserPreferences> = prefsStore.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserPreferences())

    suspend fun getSavedPreferences(): UserPreferences = prefsStore.preferences.first()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedFilter = MutableStateFlow(FILTER_ALL)
    val selectedFilter: StateFlow<String> = _selectedFilter.asStateFlow()

    private val _selectedTab = MutableStateFlow(SiteEntity.TYPE_ADMIN)
    val selectedTab: StateFlow<String> = _selectedTab.asStateFlow()

    val allSites: StateFlow<List<SiteEntity>> = siteRepository.observeSites()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val adminCount: StateFlow<Int> = combine(allSites, _selectedTab) { sites, _ ->
        sites.count { it.entryType == SiteEntity.TYPE_ADMIN }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val websiteCount: StateFlow<Int> = combine(allSites, _selectedTab) { sites, _ ->
        sites.count { it.entryType == SiteEntity.TYPE_SITE }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val categories: StateFlow<List<String>> = combine(allSites, _selectedTab) { sites, tab ->
        sites.filter { it.entryType == tab }
            .map { it.category.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .sorted()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredSites: StateFlow<List<SiteEntity>> = combine(
        allSites,
        _selectedTab,
        _searchQuery,
        _selectedFilter
    ) { sites, tab, query, filter ->
        val trimmedQuery = query.trim().lowercase()
        sites.filter { site ->
            val matchesTab = site.entryType == tab
            val matchesFilter = when (filter) {
                FILTER_ALL -> true
                FILTER_FAVORITES -> site.isFavorite
                else -> site.category.equals(filter, ignoreCase = true)
            }
            val matchesQuery = trimmedQuery.isEmpty() ||
                site.name.lowercase().contains(trimmedQuery) ||
                site.url.lowercase().contains(trimmedQuery) ||
                site.category.lowercase().contains(trimmedQuery)
            matchesTab && matchesFilter && matchesQuery
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _updateState = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    val updateState: StateFlow<UpdateUiState> = _updateState.asStateFlow()

    private val _downloadState = MutableStateFlow<DownloadState>(DownloadState.Idle)
    val downloadState: StateFlow<DownloadState> = _downloadState.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    val hasUpdateBadge: Boolean
        get() = _updateState.value is UpdateUiState.Available

    init {
        viewModelScope.launch {
            val prefs = prefsStore.preferences.first()
            UpdateCheckWorker.schedule(app, prefs.checkIntervalHours, prefs.autoCheckUpdates)
            if (prefs.autoCheckUpdates && prefs.githubRepo.isNotBlank()) {
                checkForUpdates(silent = true)
            }
        }
    }

    fun onSearchQueryChange(query: String) {
        _searchQuery.value = query
    }

    fun onSelectFilter(filter: String) {
        _selectedFilter.value = filter
    }

    fun onSelectTab(tab: String) {
        _selectedTab.value = tab
        _selectedFilter.value = FILTER_ALL
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun saveSite(
        id: Long?,
        rawUrl: String,
        customName: String,
        category: String,
        autoAppendAdmin: Boolean,
        openExternally: Boolean?,
        savedUsername: String = "",
        savedPassword: String = "",
        customIconUri: Uri? = null,
        removeCustomIcon: Boolean = false,
        entryType: String = _selectedTab.value
    ) {
        viewModelScope.launch {
            val saved = siteRepository.saveSite(
                id = id,
                rawUrl = rawUrl,
                customName = customName,
                category = category,
                autoAppendAdmin = autoAppendAdmin,
                openExternally = openExternally,
                savedUsername = savedUsername,
                savedPassword = savedPassword,
                customIconUri = customIconUri,
                removeCustomIcon = removeCustomIcon,
                entryType = entryType
            )
            _statusMessage.value = if (id == null) {
                if (entryType == SiteEntity.TYPE_ADMIN) "تمت إضافة صفحة الأدمن بنجاح" else "تمت إضافة الموقع بنجاح"
            } else {
                "تم حفظ التعديلات"
            }
            // Fetch Favicon (unless user chose a custom icon) and auto-title asynchronously
            launch { siteRepository.refreshMetadata(saved, forceIconRefresh = false) }
        }
    }

    fun saveCredentials(siteId: Long, username: String, password: String) {
        viewModelScope.launch {
            siteRepository.saveCredentials(siteId, username, password)
            _statusMessage.value = "تم حفظ كلمة المرور لهذا الموقع"
        }
    }

    fun refreshSiteMetadata(site: SiteEntity) {
        viewModelScope.launch {
            _statusMessage.value = "جاري تحديث أيقونة وبيانات ${site.name}..."
            siteRepository.refreshMetadata(site)
            _statusMessage.value = "تم تحديث الأيقونة"
        }
    }

    fun refreshAllMetadata() {
        viewModelScope.launch {
            val sites = allSites.value
            if (sites.isEmpty()) return@launch
            _statusMessage.value = "جاري تحديث أيقونات المواقع..."
            sites.forEach { siteRepository.refreshMetadata(it) }
            _statusMessage.value = "تم تحديث جميع الأيقونات"
        }
    }

    fun toggleFavorite(site: SiteEntity) {
        viewModelScope.launch { siteRepository.toggleFavorite(site) }
    }

    fun markOpened(siteId: Long) {
        viewModelScope.launch { siteRepository.markOpened(siteId) }
    }

    fun deleteSite(site: SiteEntity) {
        viewModelScope.launch {
            siteRepository.deleteSite(site)
            _statusMessage.value = "تم حذف ${site.name}"
        }
    }

    fun toggleViewMode() {
        viewModelScope.launch { prefsStore.setGridView(!preferences.value.isGridView) }
    }

    fun setOpenExternally(externally: Boolean) {
        viewModelScope.launch { prefsStore.setOpenExternally(externally) }
    }

    fun setDarkTheme(enabled: Boolean) {
        viewModelScope.launch { prefsStore.setDarkTheme(enabled) }
    }

    fun setBiometricLock(enabled: Boolean) {
        viewModelScope.launch { prefsStore.setBiometricLock(enabled) }
    }

    fun saveGithubRepo(repo: String) {
        viewModelScope.launch {
            prefsStore.setGithubRepo(repo)
            _statusMessage.value = "تم حفظ مستودع GitHub"
            if (repo.isNotBlank()) {
                checkForUpdates(silent = false)
            }
        }
    }

    fun setAutoCheckUpdates(enabled: Boolean) {
        viewModelScope.launch {
            prefsStore.setAutoCheckUpdates(enabled)
            UpdateCheckWorker.schedule(app, preferences.value.checkIntervalHours, enabled)
        }
    }

    fun setCheckIntervalHours(hours: Int) {
        viewModelScope.launch {
            prefsStore.setCheckIntervalHours(hours)
            UpdateCheckWorker.schedule(app, hours, preferences.value.autoCheckUpdates)
        }
    }

    fun checkForUpdates(silent: Boolean = false) {
        viewModelScope.launch {
            if (!silent) {
                _updateState.value = UpdateUiState.Checking
            }
            val repo = prefsStore.preferences.first().githubRepo
            when (val result = updateService.checkLatestRelease(repo)) {
                is UpdateCheckResult.Success -> {
                    val info = result.info
                    if (info.isUpdateAvailable) {
                        _updateState.value = UpdateUiState.Available(info)
                    } else if (!silent) {
                        _updateState.value = UpdateUiState.UpToDate(com.alladmin.hub.BuildConfig.VERSION_NAME)
                    }
                }
                is UpdateCheckResult.RepoNotConfigured -> {
                    if (!silent) _updateState.value = UpdateUiState.Message(result.message)
                }
                is UpdateCheckResult.Error -> {
                    if (!silent) _updateState.value = UpdateUiState.Message(result.message)
                }
            }
        }
    }

    fun startUpdateDownload(apkUrl: String) {
        if (!apkDownloader.canRequestPackageInstalls()) {
            _statusMessage.value = "يرجى السماح بتثبيت التطبيقات من هذا المصدر ثم المحاولة مجدداً"
            apkDownloader.openInstallPermissionSettings()
            return
        }
        viewModelScope.launch {
            apkDownloader.download(apkUrl).collect { state ->
                _downloadState.value = state
                if (state is DownloadState.Completed) {
                    apkDownloader.launchInstaller(state.apkFile)
                }
            }
        }
    }

    fun resetDownloadState() {
        _downloadState.value = DownloadState.Idle
    }

    fun exportBackup(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val json = siteRepository.exportToJson()
                withContext(Dispatchers.IO) {
                    app.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    }
                }
            }.onSuccess {
                _statusMessage.value = "تم تصدير النسخة الاحتياطية بنجاح"
            }.onFailure {
                _statusMessage.value = "فشل تصدير النسخة الاحتياطية"
            }
        }
    }

    fun importBackup(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val raw = withContext(Dispatchers.IO) {
                    app.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?: throw IllegalStateException("Empty file")
                }
                val count = siteRepository.importFromJson(raw)
                // Refresh icons for imported sites
                allSites.first().take(count).forEach { siteRepository.refreshMetadata(it) }
                count
            }.onSuccess { count ->
                _statusMessage.value = "تم استيراد $count موقع بنجاح"
            }.onFailure {
                _statusMessage.value = "ملف النسخة الاحتياطية غير صالح"
            }
        }
    }

    companion object {
        const val FILTER_ALL = "__ALL__"
        const val FILTER_FAVORITES = "__FAV__"
    }
}
