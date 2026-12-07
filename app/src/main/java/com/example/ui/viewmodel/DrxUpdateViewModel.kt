package com.example.ui.viewmodel

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.model.ApkVerificationResult
import com.example.data.model.DrxUpdatePipelineState
import com.example.data.model.UpdateManifest
import com.example.data.model.UpdateOfferPolicyState
import com.example.data.prefs.DrxPreferences
import com.example.data.prefs.DrxUserPrefs
import com.example.system.DrxOtaConfig
import com.example.system.DrxUpdateManager
import com.example.system.ManifestEvaluationStatus
import com.example.system.OtaFetchErrorKind
import com.example.system.OtaFetchException
import com.example.system.OtaServerConnectionStatus
import com.example.system.PackageInstallStatusBus
import com.example.system.PackageInstallStatusEvent
import com.example.system.UpdateCheckWorker
import com.example.system.UpdatePolicyEngine
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

data class DrxUpdateUiState(
  val pipelineState: DrxUpdatePipelineState = DrxUpdatePipelineState.IDLE,
  val serverStatus: OtaServerConnectionStatus = OtaServerConnectionStatus.CONNECTED,
  val errorKind: OtaFetchErrorKind = OtaFetchErrorKind.NONE,
  val officialRepoLabel: String = DrxOtaConfig.REPOSITORY_DISPLAY,
  val resolvedEndpointUrl: String = DrxOtaConfig.GITHUB_RELEASES_API_URL,
  val selectedManifest: UpdateManifest? = null,
  val availableManifests: List<UpdateManifest> = emptyList(),
  val policyState: UpdateOfferPolicyState = UpdateOfferPolicyState.NONE,
  val downloadProgress: Float = 0f,
  val downloadedBytes: Long = 0L,
  val totalBytes: Long = 0L,
  val downloadSpeedBytesPerSec: Long = 0L,
  val isDownloadCancelled: Boolean = false,
  val stagedApkFile: File? = null,
  val verificationResult: ApkVerificationResult? = null,
  val statusMessage: String = "",
  val errorMessage: String? = null,
  val technicalErrorDetails: String? = null,
  val manifestSourceLabel: String = DrxOtaConfig.REPOSITORY_DISPLAY,
  val canInstallPackages: Boolean = true,
  val dialogDismissedThisSession: Boolean = false,
  val isUpdateAvailable: Boolean = false,
  val isSourceConfigured: Boolean = true,
  val isOffline: Boolean = false,
  val developerWarningMessage: String? = null,
  val lastCheckedAtMs: Long = 0L,
  val usingCachedManifest: Boolean = false,
)

class DrxUpdateViewModel @JvmOverloads constructor(
  application: Application,
  private val officialEndpointsOverride: List<String>? = null,
) : AndroidViewModel(application) {

  private val appContext = application.applicationContext
  private val prefs = DrxPreferences(appContext)
  val updateManager = DrxUpdateManager(appContext)

  companion object {
    private const val AUTO_CHECK_CACHE_TTL_MS = 15 * 60 * 1000L
  }

  val userPrefs: StateFlow<DrxUserPrefs> =
    prefs.prefsFlow.stateIn(viewModelScope, SharingStarted.Eagerly, DrxUserPrefs())

  val installEvents: StateFlow<PackageInstallStatusEvent?> = PackageInstallStatusBus.latestEvent

  private val _uiState =
    MutableStateFlow(
      DrxUpdateUiState(canInstallPackages = updateManager.canRequestPackageInstalls())
    )
  val uiState: StateFlow<DrxUpdateUiState> = _uiState.asStateFlow()

  private var activeCheckJob: Job? = null
  private var activeDownloadJob: Job? = null
  @Volatile private var lastTestManifestAtMs: Long = 0L

  init {
    observeInstallEvents()
    reconcileAndCheckUpdates()
  }

  private suspend fun reconcileInstalledVersionState(): Int {
    val currentVc = updateManager.getInstalledVersionCode()
    val currentPrefs = prefs.prefsFlow.first()
    val cachedList =
      if (currentPrefs.cachedUpdateManifestJson.isNotBlank()) {
        runCatching { UpdatePolicyEngine.parseManifestJson(currentPrefs.cachedUpdateManifestJson) }.getOrNull().orEmpty()
      } else {
        emptyList()
      }
    val hasObsoleteCache =
      cachedList.isNotEmpty() && cachedList.none { it.versionCode > currentVc && it.downloadUrl.isNotBlank() }
    prefs.clearStaleUpdateStateIfMatched(
      currentVersionCode = currentVc,
      clearCachedManifest = hasObsoleteCache,
    )
    runCatching { updateManager.cleanupObsoleteLocalUpdates(currentVc) }
    return currentVc
  }

  private fun reconcileAndCheckUpdates() {
    activeCheckJob?.cancel()
    activeCheckJob = viewModelScope.launch(Dispatchers.IO) {
      reconcileInstalledVersionState()
      refreshInstallPermissionState()
      val currentPrefs = prefs.prefsFlow.first()
      val endpoints = officialEndpointsOverride ?: DrxOtaConfig.manifestEndpointCandidates()
      checkOfficialServerInternal(endpoints = endpoints, currentPrefs = currentPrefs)
    }
  }

  private fun observeInstallEvents() {
    viewModelScope.launch {
      PackageInstallStatusBus.latestEvent.collectLatest { evt ->
        if (evt == null) return@collectLatest
        val current = _uiState.value
        if (evt.succeeded) {
          runCatching { current.stagedApkFile?.delete() }
          _uiState.value =
            current.copy(
              pipelineState = DrxUpdatePipelineState.UP_TO_DATE,
              serverStatus = OtaServerConnectionStatus.UP_TO_DATE,
              errorKind = OtaFetchErrorKind.NONE,
              stagedApkFile = null,
              isUpdateAvailable = false,
              errorMessage = null,
              technicalErrorDetails = null,
              statusMessage = evt.message,
            )
        } else if (!evt.requiresUserAction && current.pipelineState == DrxUpdatePipelineState.INSTALLING) {
          val fallbackPipeline =
            if (current.stagedApkFile?.exists() == true && current.verificationResult?.isValid == true) {
              DrxUpdatePipelineState.READY_TO_INSTALL
            } else {
              DrxUpdatePipelineState.AVAILABLE
            }
          _uiState.value =
            current.copy(
              pipelineState = fallbackPipeline,
              errorMessage = evt.message,
              statusMessage = evt.message,
            )
        }
      }
    }
  }

  fun refreshInstallPermissionState() {
    _uiState.value =
      _uiState.value.copy(canInstallPackages = updateManager.canRequestPackageInstalls())
  }

  fun refreshPermissionAndCheckBundled() {
    checkForUpdatesAuto(forceRefresh = true)
  }

  fun checkForUpdatesAuto(forceRefresh: Boolean = false) {
    val activePipeline = _uiState.value.pipelineState
    if (activePipeline == DrxUpdatePipelineState.DOWNLOADING || activePipeline == DrxUpdatePipelineState.VERIFYING) {
      refreshInstallPermissionState()
      return
    }
    if (!forceRefresh && activeCheckJob?.isActive == true) {
      refreshInstallPermissionState()
      return
    }
    if (!forceRefresh) {
      val nowSync = System.currentTimeMillis()
      val stateNow = _uiState.value
      val stateLastChecked = stateNow.lastCheckedAtMs
      if (lastTestManifestAtMs > 0L && (nowSync - lastTestManifestAtMs) in 0 until AUTO_CHECK_CACHE_TTL_MS) {
        refreshInstallPermissionState()
        return
      }
      val isHealthyNonErrorState =
        stateNow.pipelineState != DrxUpdatePipelineState.IDLE &&
          stateNow.pipelineState != DrxUpdatePipelineState.FAILED &&
          stateNow.pipelineState != DrxUpdatePipelineState.OFFLINE &&
          (stateNow.errorKind == OtaFetchErrorKind.NONE ||
            stateNow.errorKind == OtaFetchErrorKind.NO_RELEASE_YET ||
            stateNow.errorKind == OtaFetchErrorKind.NO_STABLE_RELEASE)
      if (isHealthyNonErrorState &&
        stateLastChecked > 0L &&
        (nowSync - stateLastChecked) in 0 until AUTO_CHECK_CACHE_TTL_MS
      ) {
        refreshInstallPermissionState()
        return
      }
    }
    activeCheckJob?.cancel()
    activeCheckJob = viewModelScope.launch(Dispatchers.IO) {
      reconcileInstalledVersionState()
      refreshInstallPermissionState()
      val currentPrefs = prefs.prefsFlow.first()
      val now = System.currentTimeMillis()

      val stateNow = _uiState.value
      val isHealthyNonErrorState =
        stateNow.pipelineState != DrxUpdatePipelineState.IDLE &&
          stateNow.pipelineState != DrxUpdatePipelineState.FAILED &&
          stateNow.pipelineState != DrxUpdatePipelineState.OFFLINE &&
          (stateNow.errorKind == OtaFetchErrorKind.NONE ||
            stateNow.errorKind == OtaFetchErrorKind.NO_RELEASE_YET ||
            stateNow.errorKind == OtaFetchErrorKind.NO_STABLE_RELEASE)
      val latestCheckMs = maxOf(currentPrefs.lastUpdateCheckAtMs, stateNow.lastCheckedAtMs)
      val cacheFresh =
        !forceRefresh &&
          isHealthyNonErrorState &&
          latestCheckMs > 0L &&
          (now - latestCheckMs) in 0 until AUTO_CHECK_CACHE_TTL_MS
      if (cacheFresh) return@launch

      val endpoints = officialEndpointsOverride ?: DrxOtaConfig.manifestEndpointCandidates()
      checkOfficialServerInternal(endpoints = endpoints, currentPrefs = currentPrefs)
    }
  }

  suspend fun reconcileInstalledVersionOnStartup(): Int =
    reconcileInstalledVersionState()

  suspend fun awaitStartupUpdateCheck(timeoutMs: Long = 3500L): DrxUpdateUiState {
    val job = activeCheckJob
    if (job != null && job.isActive) {
      withTimeoutOrNull(timeoutMs) { job.join() }
    } else if (_uiState.value.pipelineState == DrxUpdatePipelineState.IDLE && _uiState.value.lastCheckedAtMs == 0L) {
      checkForUpdatesAuto(forceRefresh = false)
      activeCheckJob?.let { running ->
        withTimeoutOrNull(timeoutMs) { running.join() }
      }
    }
    return _uiState.value
  }

  fun checkForUpdatesFromUrl(url: String) {
    activeCheckJob?.cancel()
    activeCheckJob = viewModelScope.launch(Dispatchers.IO) {
      val currentPrefs = prefs.prefsFlow.first()
      val trimmed = url.trim()
      val endpoints =
        if (trimmed.isNotBlank()) listOf(trimmed)
        else (officialEndpointsOverride ?: DrxOtaConfig.manifestEndpointCandidates())
      checkOfficialServerInternal(endpoints = endpoints, currentPrefs = currentPrefs)
    }
  }

  private fun mapErrorToServerStatus(err: OtaFetchException?): OtaServerConnectionStatus =
    when (err?.kind) {
      OtaFetchErrorKind.HTTP_400 -> OtaServerConnectionStatus.HTTP_400
      OtaFetchErrorKind.HTTP_401 -> OtaServerConnectionStatus.HTTP_401
      OtaFetchErrorKind.HTTP_403 -> OtaServerConnectionStatus.HTTP_403
      OtaFetchErrorKind.HTTP_404 -> OtaServerConnectionStatus.HTTP_404
      OtaFetchErrorKind.HTTP_429 -> OtaServerConnectionStatus.HTTP_429
      OtaFetchErrorKind.HTTP_5XX -> OtaServerConnectionStatus.SERVER_ERROR
      OtaFetchErrorKind.INVALID_MANIFEST -> OtaServerConnectionStatus.INVALID_MANIFEST
      OtaFetchErrorKind.TIMEOUT -> OtaServerConnectionStatus.TIMEOUT
      OtaFetchErrorKind.OFFLINE -> OtaServerConnectionStatus.OFFLINE
      OtaFetchErrorKind.NO_RELEASE_YET,
      OtaFetchErrorKind.NO_STABLE_RELEASE -> OtaServerConnectionStatus.NO_RELEASE_YET
      OtaFetchErrorKind.APK_ASSET_MISSING -> OtaServerConnectionStatus.APK_MISSING
      else -> OtaServerConnectionStatus.CONNECTION_ERROR
    }

  private suspend fun checkOfficialServerInternal(
    endpoints: List<String>,
    currentPrefs: DrxUserPrefs,
  ) {
    val now = System.currentTimeMillis()
    val primaryDisplay = DrxOtaConfig.REPOSITORY_DISPLAY
    _uiState.value =
      _uiState.value.copy(
        pipelineState = DrxUpdatePipelineState.CHECKING,
        serverStatus = OtaServerConnectionStatus.CHECKING,
        errorKind = OtaFetchErrorKind.NONE,
        errorMessage = null,
        technicalErrorDetails = null,
        developerWarningMessage = null,
        isDownloadCancelled = false,
        manifestSourceLabel = primaryDisplay,
        officialRepoLabel = primaryDisplay,
        resolvedEndpointUrl = endpoints.firstOrNull().orEmpty(),
        isSourceConfigured = true,
        statusMessage = "Memeriksa pembaruan...",
      )

    val currentVc = updateManager.getInstalledVersionCode()
    val online = updateManager.isNetworkAvailable()
    if (!online) {
      val cachedRaw = currentPrefs.cachedUpdateManifestJson
      val cachedList =
        if (cachedRaw.isNotBlank()) {
          runCatching {
            UpdatePolicyEngine.parseManifestJson(cachedRaw)
          }.getOrNull().orEmpty().filter { it.versionCode > currentVc && it.downloadUrl.isNotBlank() }
        } else emptyList()

      if (cachedList.isNotEmpty()) {
        applyManifestList(
          manifests = cachedList,
          sourceLabel = primaryDisplay,
          resolvedEndpoint = endpoints.firstOrNull().orEmpty(),
          hasRemoteSourceConfigured = true,
          isOnline = false,
          usingCached = true,
          checkedAtMs = currentPrefs.lastUpdateCheckAtMs.takeIf { it > 0L } ?: now,
          overrideError = "Tidak ada koneksi internet. Menampilkan data cache terakhir.",
          overrideErrorKind = OtaFetchErrorKind.OFFLINE,
          overrideTechnicalDetail = "ConnectivityManager reports no active NET_CAPABILITY_INTERNET transport.",
        )
      } else {
        _uiState.value =
          _uiState.value.copy(
            pipelineState = DrxUpdatePipelineState.OFFLINE,
            serverStatus = OtaServerConnectionStatus.OFFLINE,
            errorKind = OtaFetchErrorKind.OFFLINE,
            selectedManifest = null,
            availableManifests = emptyList(),
            policyState = UpdateOfferPolicyState.NONE,
            stagedApkFile = null,
            verificationResult = null,
            isUpdateAvailable = false,
            isSourceConfigured = true,
            isOffline = true,
            lastCheckedAtMs = currentPrefs.lastUpdateCheckAtMs.takeIf { it > 0L } ?: now,
            errorMessage = "Koneksi internet gagal. Periksa Wi-Fi/data seluler lalu ketuk Coba Lagi.",
            technicalErrorDetails = "Offline mode: no internet capability reported by system network manager.",
            statusMessage = "Koneksi internet gagal.",
          )
      }
      return
    }

    val res = updateManager.fetchOfficialManifest(endpoints)
    res.fold(
      onSuccess = { fetched ->
        val bestFetched = UpdatePolicyEngine.selectBestManifest(fetched.manifests)
        if (bestFetched != null && bestFetched.versionCode > currentVc && bestFetched.downloadUrl.isNotBlank()) {
          prefs.saveCachedUpdateManifest(fetched.rawJson, now)
        } else {
          prefs.clearStaleUpdateStateIfMatched(currentVersionCode = currentVc, clearCachedManifest = true)
        }
        applyManifestList(
          manifests = fetched.manifests,
          sourceLabel = primaryDisplay,
          resolvedEndpoint = fetched.resolvedEndpoint,
          hasRemoteSourceConfigured = true,
          isOnline = true,
          usingCached = false,
          checkedAtMs = now,
        )
      },
      onFailure = { err ->
        val otaErr = err as? OtaFetchException
        val mappedStatus = mapErrorToServerStatus(otaErr)
        val kind = otaErr?.kind ?: OtaFetchErrorKind.UNKNOWN
        val techDetail =
          buildString {
            if (otaErr != null) {
              append("Kind=${otaErr.kind.name}")
              if (otaErr.httpStatusCode > 0) append(" HTTP=${otaErr.httpStatusCode}")
              if (otaErr.endpoint.isNotBlank()) append("\nEndpoint=${otaErr.endpoint}")
              if (otaErr.technicalDetail.isNotBlank()) append("\nDetail=${otaErr.technicalDetail}")
            } else {
              append("${err::class.java.simpleName}: ${err.message.orEmpty()}")
            }
          }

        if (kind == OtaFetchErrorKind.NO_RELEASE_YET || kind == OtaFetchErrorKind.NO_STABLE_RELEASE) {
          _uiState.value =
            _uiState.value.copy(
              pipelineState = DrxUpdatePipelineState.IDLE,
              serverStatus = OtaServerConnectionStatus.NO_RELEASE_YET,
              errorKind = kind,
              selectedManifest = null,
              availableManifests = emptyList(),
              policyState = UpdateOfferPolicyState.NONE,
              stagedApkFile = null,
              verificationResult = null,
              isUpdateAvailable = false,
              isSourceConfigured = true,
              isOffline = false,
              lastCheckedAtMs = now,
              errorMessage = null,
              technicalErrorDetails = techDetail,
              statusMessage = err.message ?: "Belum ada release stabil yang dipublikasikan.",
            )
          return@fold
        }

        val allowTransientCacheFallback =
          kind == OtaFetchErrorKind.OFFLINE ||
            kind == OtaFetchErrorKind.TIMEOUT ||
            kind == OtaFetchErrorKind.HTTP_5XX
        val cachedRaw = currentPrefs.cachedUpdateManifestJson
        val cachedList =
          if (allowTransientCacheFallback && cachedRaw.isNotBlank()) {
            runCatching { UpdatePolicyEngine.parseManifestJson(cachedRaw) }.getOrNull().orEmpty()
              .filter { it.versionCode > currentVc && it.downloadUrl.isNotBlank() }
          } else emptyList()

        if (cachedList.isNotEmpty()) {
          applyManifestList(
            manifests = cachedList,
            sourceLabel = primaryDisplay,
            resolvedEndpoint = otaErr?.endpoint?.ifBlank { endpoints.firstOrNull().orEmpty() }
              ?: endpoints.firstOrNull().orEmpty(),
            hasRemoteSourceConfigured = true,
            isOnline = kind != OtaFetchErrorKind.OFFLINE,
            usingCached = true,
            checkedAtMs = currentPrefs.lastUpdateCheckAtMs.takeIf { it > 0L } ?: now,
            overrideError = err.message ?: "Server update DRX tidak dapat dijangkau; menampilkan cache terakhir.",
            overrideErrorKind = kind,
            overrideTechnicalDetail = techDetail,
          )
        } else {
          _uiState.value =
            _uiState.value.copy(
              pipelineState =
                if (kind == OtaFetchErrorKind.OFFLINE) DrxUpdatePipelineState.OFFLINE
                else DrxUpdatePipelineState.FAILED,
              serverStatus = mappedStatus,
              errorKind = kind,
              selectedManifest = null,
              availableManifests = emptyList(),
              policyState = UpdateOfferPolicyState.NONE,
              stagedApkFile = null,
              verificationResult = null,
              isUpdateAvailable = false,
              isSourceConfigured = true,
              isOffline = kind == OtaFetchErrorKind.OFFLINE || !updateManager.isNetworkAvailable(),
              resolvedEndpointUrl = otaErr?.endpoint?.ifBlank { endpoints.firstOrNull().orEmpty() }
                ?: endpoints.firstOrNull().orEmpty(),
              lastCheckedAtMs = now,
              errorMessage = err.message ?: "Gagal memeriksa pembaruan dari server rilis GitHub.",
              technicalErrorDetails = techDetail,
              statusMessage = err.message ?: "Pemeriksaan pembaruan gagal.",
            )
        }
      },
    )
  }

  fun testManifestJson(rawJson: String, sourceLabel: String = DrxOtaConfig.REPOSITORY_DISPLAY) {
    lastTestManifestAtMs = System.currentTimeMillis()
    activeCheckJob?.cancel()
    activeCheckJob = viewModelScope.launch(Dispatchers.IO) {
      val now = System.currentTimeMillis()
      _uiState.value =
        _uiState.value.copy(
          pipelineState = DrxUpdatePipelineState.CHECKING,
          serverStatus = OtaServerConnectionStatus.CHECKING,
          errorKind = OtaFetchErrorKind.NONE,
          errorMessage = null,
          technicalErrorDetails = null,
          developerWarningMessage = null,
          manifestSourceLabel = sourceLabel,
        )
      val parsed = runCatching { UpdatePolicyEngine.parseManifestJson(rawJson) }.getOrNull().orEmpty()
      if (parsed.isEmpty()) {
        _uiState.value =
          _uiState.value.copy(
            pipelineState = DrxUpdatePipelineState.FAILED,
            serverStatus = OtaServerConnectionStatus.INVALID_MANIFEST,
            errorKind = OtaFetchErrorKind.INVALID_MANIFEST,
            isUpdateAvailable = false,
            errorMessage = "Manifest tidak valid atau format JSON kosong.",
            statusMessage = "Manifest tidak valid.",
          )
      } else {
        prefs.saveCachedUpdateManifest(rawJson, now)
        prefs.touchUpdateCheckTimestamp(now)
        applyManifestList(
          manifests = parsed,
          sourceLabel = sourceLabel,
          resolvedEndpoint = sourceLabel,
          hasRemoteSourceConfigured = true,
          isOnline = true,
          usingCached = false,
          checkedAtMs = now,
        )
      }
    }
  }

  private suspend fun applyManifestList(
    manifests: List<UpdateManifest>,
    sourceLabel: String,
    resolvedEndpoint: String,
    hasRemoteSourceConfigured: Boolean,
    isOnline: Boolean,
    usingCached: Boolean,
    checkedAtMs: Long,
    overrideError: String? = null,
    overrideErrorKind: OtaFetchErrorKind = OtaFetchErrorKind.NONE,
    overrideTechnicalDetail: String? = null,
  ) {
    val best = UpdatePolicyEngine.selectBestManifest(manifests)
    val currentVc = updateManager.getInstalledVersionCode()
    val existingFile = best?.let { updateManager.findExistingLocalUpdateApk(it) }
    val existingVerif =
      if (best != null && existingFile != null) {
        val verif =
          updateManager.verifyApkFile(
            apkFile = existingFile,
            expectedPackageName = appContext.packageName,
            expectedSha256 = best.sha256,
            expectedSigningCertSha256 = best.signingCertSha256,
            requireMinimumVersionCode = best.versionCode.toLong(),
            requireStrictlyHigherThanVersionCode = currentVc.toLong(),
            requireSignatureMatch = true,
          )
        if (!verif.isValid) {
          runCatching { existingFile.delete() }
        }
        verif
      } else {
        null
      }

    val hasValidStaged = existingFile != null && existingVerif?.isValid == true

    val eval =
      UpdatePolicyEngine.evaluateManifestAgainstInstalled(
        manifest = best,
        installedPackageName = appContext.packageName,
        installedVersionCode = currentVc,
        installedSigningCertSha256s = updateManager.getInstalledSigningCertDigests(),
        hasLocalStagedFile = hasValidStaged,
        hasRemoteSourceConfigured = hasRemoteSourceConfigured,
        isOnline = isOnline,
      )

    // Never reset or mutate skip policy when offline or when a remote error occurred
    if (isOnline && overrideError == null && !usingCached &&
      eval.status != ManifestEvaluationStatus.OFFLINE &&
      eval.status != ManifestEvaluationStatus.SOURCE_NOT_CONFIGURED
    ) {
      val targetForSkip = if (eval.isInstallableUpdate && best != null) best.versionCode else 0
      prefs.syncOfferedUpdateVersion(targetForSkip, currentVc)
    }
    val latestPrefs = prefs.prefsFlow.first()

    val policy =
      if (eval.isInstallableUpdate && best != null) {
        val effectiveMinSupported =
          maxOf(best.minSupportedAppVersionCode, latestPrefs.remoteMinimumSupportedVersion)
        UpdatePolicyEngine.evaluateSkipPolicy(
          currentVersionCode = currentVc,
          targetVersionCode = best.versionCode,
          lastOfferedVersionCode = latestPrefs.lastOfferedUpdateVersionCode,
          skipCount = latestPrefs.updateSkipCount,
          forceUpdate = best.forceUpdate || best.isMandatorySuggested,
          minSupportedAppVersionCode = effectiveMinSupported,
        )
      } else {
        UpdateOfferPolicyState.NONE
      }

    val nextState =
      when {
        overrideErrorKind == OtaFetchErrorKind.OFFLINE || eval.status == ManifestEvaluationStatus.OFFLINE ->
          DrxUpdatePipelineState.OFFLINE
        overrideError != null -> DrxUpdatePipelineState.FAILED
        else ->
          when (eval.status) {
            ManifestEvaluationStatus.UP_TO_DATE -> DrxUpdatePipelineState.UP_TO_DATE
            ManifestEvaluationStatus.SOURCE_NOT_CONFIGURED -> DrxUpdatePipelineState.FAILED
            ManifestEvaluationStatus.OFFLINE -> DrxUpdatePipelineState.OFFLINE
            ManifestEvaluationStatus.REJECTED_SAME_OR_LOWER_VERSION,
            ManifestEvaluationStatus.REJECTED_APP_ID_MISMATCH,
            ManifestEvaluationStatus.REJECTED_SIGNATURE_MISMATCH,
            ManifestEvaluationStatus.REJECTED_DEVELOPER_WARNING,
            ManifestEvaluationStatus.REJECTED_MIN_SDK -> DrxUpdatePipelineState.REJECTED_WARNING
            ManifestEvaluationStatus.UPDATE_AVAILABLE -> {
              if (hasValidStaged) {
                DrxUpdatePipelineState.READY_TO_INSTALL
              } else {
                DrxUpdatePipelineState.AVAILABLE
              }
            }
          }
      }

    val nextServerStatus =
      when {
        overrideErrorKind == OtaFetchErrorKind.OFFLINE || nextState == DrxUpdatePipelineState.OFFLINE ->
          OtaServerConnectionStatus.OFFLINE
        overrideErrorKind == OtaFetchErrorKind.HTTP_400 -> OtaServerConnectionStatus.HTTP_400
        overrideErrorKind == OtaFetchErrorKind.HTTP_401 -> OtaServerConnectionStatus.HTTP_401
        overrideErrorKind == OtaFetchErrorKind.HTTP_403 -> OtaServerConnectionStatus.HTTP_403
        overrideErrorKind == OtaFetchErrorKind.HTTP_404 -> OtaServerConnectionStatus.HTTP_404
        overrideErrorKind == OtaFetchErrorKind.HTTP_429 -> OtaServerConnectionStatus.HTTP_429
        overrideErrorKind == OtaFetchErrorKind.HTTP_5XX -> OtaServerConnectionStatus.SERVER_ERROR
        overrideErrorKind == OtaFetchErrorKind.INVALID_MANIFEST -> OtaServerConnectionStatus.INVALID_MANIFEST
        overrideErrorKind == OtaFetchErrorKind.TIMEOUT -> OtaServerConnectionStatus.TIMEOUT
        overrideError != null || nextState == DrxUpdatePipelineState.FAILED ->
          OtaServerConnectionStatus.CONNECTION_ERROR
        nextState == DrxUpdatePipelineState.AVAILABLE || nextState == DrxUpdatePipelineState.READY_TO_INSTALL ->
          OtaServerConnectionStatus.UPDATE_AVAILABLE
        nextState == DrxUpdatePipelineState.UP_TO_DATE ->
          OtaServerConnectionStatus.UP_TO_DATE
        else -> OtaServerConnectionStatus.CONNECTED
      }

    val warningMsg =
      when (nextState) {
        DrxUpdatePipelineState.REJECTED_WARNING -> eval.reason
        else -> null
      }

    val hasValidApkPayload = (best?.downloadUrl?.isNotBlank() == true) || hasValidStaged
    val installable =
      (nextState == DrxUpdatePipelineState.AVAILABLE || nextState == DrxUpdatePipelineState.READY_TO_INSTALL) &&
        hasValidApkPayload &&
        overrideError == null

    val safePolicy =
      if (installable && isOnline && best != null && best.versionCode > currentVc) {
        policy
      } else {
        UpdateOfferPolicyState.NONE
      }

    if (installable &&
      best != null &&
      best.versionCode > currentVc &&
      best.versionCode != latestPrefs.lastNotifiedUpdateVersionCode
    ) {
      val posted =
        UpdateCheckWorker.postUpdateNotificationIfAllowed(
          context = appContext,
          versionName = best.versionName,
          versionCode = best.versionCode,
          releaseNotes = best.releaseNotes,
        )
      if (posted) {
        prefs.markUpdateVersionNotified(best.versionCode)
      }
    }

    _uiState.value =
      _uiState.value.copy(
        pipelineState = nextState,
        serverStatus = nextServerStatus,
        errorKind = overrideErrorKind,
        selectedManifest = best,
        availableManifests = manifests,
        policyState = safePolicy,
        stagedApkFile = if (hasValidStaged) existingFile else null,
        verificationResult = if (hasValidStaged) existingVerif else null,
        manifestSourceLabel = sourceLabel,
        resolvedEndpointUrl = resolvedEndpoint,
        errorMessage = overrideError ?: warningMsg,
        technicalErrorDetails = overrideTechnicalDetail,
        developerWarningMessage = warningMsg,
        isUpdateAvailable = installable,
        isSourceConfigured = true,
        isOffline = nextState == DrxUpdatePipelineState.OFFLINE || !isOnline,
        lastCheckedAtMs = checkedAtMs,
        usingCachedManifest = usingCached,
        statusMessage =
          when (nextState) {
            DrxUpdatePipelineState.READY_TO_INSTALL ->
              "Paket terverifikasi ${existingFile?.name} siap dipasang."
            else -> eval.reason
          },
      )
  }

  fun startDownloadAndVerify() {
    val stateNow = _uiState.value.pipelineState
    if (stateNow == DrxUpdatePipelineState.DOWNLOADING || stateNow == DrxUpdatePipelineState.VERIFYING) return
    val manifest = _uiState.value.selectedManifest ?: return
    val eval =
      UpdatePolicyEngine.evaluateManifestAgainstInstalled(
        manifest = manifest,
        installedPackageName = appContext.packageName,
        installedVersionCode = updateManager.getInstalledVersionCode(),
        installedSigningCertSha256s = updateManager.getInstalledSigningCertDigests(),
        hasLocalStagedFile = false,
        hasRemoteSourceConfigured = manifest.downloadUrl.isNotBlank(),
        isOnline = updateManager.isNetworkAvailable(),
      )
    if (!eval.isInstallableUpdate && manifest.downloadUrl.isBlank()) {
      activeDownloadJob?.cancel()
      activeDownloadJob = viewModelScope.launch(Dispatchers.IO) {
        val local = updateManager.findExistingLocalUpdateApk(manifest)
        if (local == null) {
          _uiState.value =
            _uiState.value.copy(
              pipelineState =
                when (eval.status) {
                  ManifestEvaluationStatus.OFFLINE -> DrxUpdatePipelineState.OFFLINE
                  else -> DrxUpdatePipelineState.REJECTED_WARNING
                },
              serverStatus =
                if (eval.status == ManifestEvaluationStatus.OFFLINE) OtaServerConnectionStatus.OFFLINE
                else _uiState.value.serverStatus,
              isUpdateAvailable = false,
              errorMessage = eval.reason,
              statusMessage = eval.reason,
            )
          return@launch
        }
        runDownloadAndVerifyInternal(manifest)
      }
      return
    }
    activeDownloadJob?.cancel()
    activeDownloadJob = viewModelScope.launch(Dispatchers.IO) {
      runDownloadAndVerifyInternal(manifest)
    }
  }

  fun cancelDownload() {
    val job = activeDownloadJob
    activeDownloadJob = null
    job?.cancel()

    val current = _uiState.value
    val manifest = current.selectedManifest
    val outName =
      manifest?.localFileName?.ifBlank { "DRXGameTurbo-v${manifest.versionName}.apk" }
    if (!outName.isNullOrBlank()) {
      runCatching { File(updateManager.updatesDir(), "$outName.download").delete() }
    }

    val hasPreviousVerified =
      current.stagedApkFile?.exists() == true && current.verificationResult?.isValid == true
    _uiState.value =
      current.copy(
        pipelineState = if (hasPreviousVerified) DrxUpdatePipelineState.READY_TO_INSTALL else DrxUpdatePipelineState.AVAILABLE,
        serverStatus = OtaServerConnectionStatus.UPDATE_AVAILABLE,
        downloadProgress = 0f,
        downloadedBytes = 0L,
        totalBytes = manifest?.fileSizeBytes ?: 0L,
        downloadSpeedBytesPerSec = 0L,
        isDownloadCancelled = true,
        errorMessage = null,
        statusMessage = "Unduhan dibatalkan. Ketuk Download Update jika ingin mengulang.",
      )
  }

  private suspend fun runDownloadAndVerifyInternal(manifest: UpdateManifest) {
    if (manifest.downloadUrl.isNotBlank() && !updateManager.isNetworkAvailable()) {
      _uiState.value =
        _uiState.value.copy(
          pipelineState = DrxUpdatePipelineState.OFFLINE,
          serverStatus = OtaServerConnectionStatus.OFFLINE,
          errorKind = OtaFetchErrorKind.OFFLINE,
          isOffline = true,
          errorMessage = "Perangkat sedang offline. Hubungkan ke internet lalu ketuk Coba Lagi.",
          statusMessage = "Offline: tidak dapat mengunduh APK.",
        )
      return
    }

    _uiState.value =
      _uiState.value.copy(
        pipelineState = DrxUpdatePipelineState.DOWNLOADING,
        serverStatus = OtaServerConnectionStatus.UPDATE_AVAILABLE,
        downloadProgress = 0f,
        downloadedBytes = 0L,
        totalBytes = manifest.fileSizeBytes,
        downloadSpeedBytesPerSec = 0L,
        isDownloadCancelled = false,
        errorMessage = null,
        technicalErrorDetails = null,
        statusMessage = "Mengunduh ${manifest.localFileName.ifBlank { "DRX Update APK" }}...",
      )

    val downloadStartedAtMs = System.currentTimeMillis()
    val dlResult =
      try {
        updateManager.downloadOrStageApk(manifest) { progress, downloaded, total ->
          val elapsedSec = ((System.currentTimeMillis() - downloadStartedAtMs) / 1000.0).coerceAtLeast(0.25)
          val speedBps = (downloaded / elapsedSec).toLong().coerceAtLeast(0L)
          _uiState.value =
            _uiState.value.copy(
              downloadProgress = progress,
              downloadedBytes = downloaded,
              totalBytes = total,
              downloadSpeedBytesPerSec = speedBps,
            )
        }
      } catch (ce: CancellationException) {
        val hasPreviousVerified =
          _uiState.value.stagedApkFile?.exists() == true && _uiState.value.verificationResult?.isValid == true
        _uiState.value =
          _uiState.value.copy(
            pipelineState = if (hasPreviousVerified) DrxUpdatePipelineState.READY_TO_INSTALL else DrxUpdatePipelineState.AVAILABLE,
            downloadProgress = 0f,
            downloadedBytes = 0L,
            downloadSpeedBytesPerSec = 0L,
            isDownloadCancelled = true,
            errorMessage = null,
            statusMessage = "Unduhan dibatalkan.",
          )
        throw ce
      }

    dlResult.fold(
      onSuccess = { file ->
        _uiState.value =
          _uiState.value.copy(
            pipelineState = DrxUpdatePipelineState.VERIFYING,
            statusMessage = "Memverifikasi integritas ZIP, Package ID, SHA-256 & tanda tangan...",
          )
        val verif =
          updateManager.verifyApkFile(
            apkFile = file,
            expectedPackageName = appContext.packageName,
            expectedSha256 = manifest.sha256,
            expectedSigningCertSha256 = manifest.signingCertSha256,
            requireMinimumVersionCode = manifest.versionCode.toLong(),
            requireStrictlyHigherThanVersionCode = updateManager.getInstalledVersionCode().toLong(),
            requireSignatureMatch = true,
          )
        if (verif.isValid) {
          _uiState.value =
            _uiState.value.copy(
              pipelineState = DrxUpdatePipelineState.READY_TO_INSTALL,
              serverStatus = OtaServerConnectionStatus.UPDATE_AVAILABLE,
              stagedApkFile = file,
              verificationResult = verif,
              errorMessage = null,
              technicalErrorDetails = null,
              developerWarningMessage = null,
              isUpdateAvailable = true,
              statusMessage = "Terverifikasi ${file.name} (${verif.sha256Full.take(16)}).",
            )
        } else {
          runCatching { file.delete() }
          // Failed verification never counts as user skip!
          val isPolicyReject = verif.sameOrLowerVersionCode || verif.signatureMatchesInstalled == false || !verif.appIdMatches
          val failReason = "Verifikasi APK gagal: ${verif.errorReason}".trim()
          _uiState.value =
            _uiState.value.copy(
              pipelineState =
                if (isPolicyReject) DrxUpdatePipelineState.REJECTED_WARNING
                else DrxUpdatePipelineState.FAILED,
              stagedApkFile = null,
              verificationResult = verif,
              isUpdateAvailable = !isPolicyReject,
              developerWarningMessage = if (isPolicyReject) failReason else null,
              errorMessage = failReason,
              statusMessage = failReason,
            )
        }
      },
      onFailure = { err ->
        val otaErr = err as? OtaFetchException
        // Download failure NEVER counts as user skip
        val dlErrMessage =
          err.message?.takeIf { it.isNotBlank() }?.let {
            if (it.startsWith("Download gagal", ignoreCase = true) ||
              it.startsWith("Verifikasi APK gagal", ignoreCase = true) ||
              it.startsWith("HTTP ", ignoreCase = true) ||
              it.startsWith("Keamanan OTA", ignoreCase = true)
            ) it else "Download gagal: $it"
          } ?: "Download gagal."
        _uiState.value =
          _uiState.value.copy(
            pipelineState = DrxUpdatePipelineState.FAILED,
            serverStatus = mapErrorToServerStatus(otaErr),
            errorKind = otaErr?.kind ?: OtaFetchErrorKind.UNKNOWN,
            errorMessage = dlErrMessage,
            technicalErrorDetails = otaErr?.technicalDetail ?: err.message,
            statusMessage = dlErrMessage,
          )
      },
    )
  }

  fun installVerifiedApk(): Boolean {
    val file = _uiState.value.stagedApkFile ?: return false
    val currentVerif = _uiState.value.verificationResult
    if (currentVerif == null || !currentVerif.isValid || currentVerif.signatureMatchesInstalled == false) {
      _uiState.value =
        _uiState.value.copy(
          pipelineState = DrxUpdatePipelineState.REJECTED_WARNING,
          errorMessage = "Verifikasi APK gagal atau sertifikat penandatanganan tidak cocok; instalasi diblokir.",
        )
      return false
    }

    if (!updateManager.canRequestPackageInstalls()) {
      _uiState.value =
        _uiState.value.copy(
          canInstallPackages = false,
          errorMessage = "Aktifkan izin 'Izinkan dari sumber ini' di Setelan Android terlebih dahulu.",
        )
      updateManager.openUnknownSourcesSettings()
      return false
    }

    _uiState.value =
      _uiState.value.copy(
        pipelineState = DrxUpdatePipelineState.INSTALLING,
        errorMessage = null,
        statusMessage = "Membuka Android PackageInstaller...",
      )
    val sessionResult = updateManager.installApkViaSession(file)
    if (sessionResult.isSuccess) return true

    val fallbackIntent: Intent? = updateManager.buildFileProviderInstallIntent(file)
    if (fallbackIntent != null) {
      return try {
        appContext.startActivity(fallbackIntent)
        true
      } catch (t: Throwable) {
        _uiState.value =
          _uiState.value.copy(
            pipelineState = DrxUpdatePipelineState.READY_TO_INSTALL,
            errorMessage = t.message ?: "Gagal membuka PackageInstaller Android.",
          )
        false
      }
    }
    _uiState.value =
      _uiState.value.copy(
        pipelineState = DrxUpdatePipelineState.READY_TO_INSTALL,
        errorMessage = sessionResult.exceptionOrNull()?.message ?: "Gagal menyiapkan instalasi APK.",
        statusMessage = sessionResult.exceptionOrNull()?.message ?: "Gagal menyiapkan instalasi APK.",
      )
    return false
  }

  fun skipCurrentUpdateOffer() {
    val target = _uiState.value.selectedManifest ?: return
    if (_uiState.value.policyState == UpdateOfferPolicyState.MANDATORY_REQUIRED) {
      return
    }
    viewModelScope.launch {
      prefs.recordUpdateSkip(target.versionCode)
      val updated = prefs.prefsFlow.first()
      val nextPolicy =
        UpdatePolicyEngine.evaluateSkipPolicy(
          currentVersionCode = updateManager.getInstalledVersionCode(),
          targetVersionCode = target.versionCode,
          lastOfferedVersionCode = updated.lastOfferedUpdateVersionCode,
          skipCount = updated.updateSkipCount,
          forceUpdate = target.forceUpdate || target.isMandatorySuggested,
          minSupportedAppVersionCode = maxOf(target.minSupportedAppVersionCode, updated.remoteMinimumSupportedVersion),
        )
      _uiState.value =
        _uiState.value.copy(
          policyState = nextPolicy,
          dialogDismissedThisSession = true,
        )
    }
  }

  fun resetUpdateSkipCounter() {
    viewModelScope.launch {
      prefs.resetUpdateSkipPolicy()
      checkForUpdatesAuto(forceRefresh = true)
    }
  }

  fun dismissOptionalDialogForSession() {
    if (_uiState.value.policyState != UpdateOfferPolicyState.MANDATORY_REQUIRED) {
      _uiState.value = _uiState.value.copy(dialogDismissedThisSession = true)
    }
  }

  fun clearErrorMessage() {
    _uiState.value = _uiState.value.copy(errorMessage = null)
  }

  fun clearInstallEvent() {
    PackageInstallStatusBus.clear()
  }
}
