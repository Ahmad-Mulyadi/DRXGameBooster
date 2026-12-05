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

data class DrxUpdateUiState(
  val pipelineState: DrxUpdatePipelineState = DrxUpdatePipelineState.IDLE,
  val serverStatus: OtaServerConnectionStatus = OtaServerConnectionStatus.CONNECTED,
  val officialRepoLabel: String = DrxOtaConfig.REPOSITORY_DISPLAY,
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

  init {
    observeInstallEvents()
    checkForUpdatesAuto(forceRefresh = true)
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
              stagedApkFile = null,
              isUpdateAvailable = false,
              errorMessage = null,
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
      val stateLastChecked = _uiState.value.lastCheckedAtMs
      if (_uiState.value.pipelineState != DrxUpdatePipelineState.IDLE &&
        stateLastChecked > 0L &&
        (nowSync - stateLastChecked) in 0 until AUTO_CHECK_CACHE_TTL_MS
      ) {
        refreshInstallPermissionState()
        return
      }
    }
    activeCheckJob?.cancel()
    activeCheckJob = viewModelScope.launch(Dispatchers.IO) {
      refreshInstallPermissionState()
      val currentPrefs = prefs.prefsFlow.first()
      val now = System.currentTimeMillis()

      val latestCheckMs = maxOf(currentPrefs.lastUpdateCheckAtMs, _uiState.value.lastCheckedAtMs)
      val cacheFresh =
        !forceRefresh &&
          _uiState.value.pipelineState != DrxUpdatePipelineState.IDLE &&
          latestCheckMs > 0L &&
          (now - latestCheckMs) in 0 until AUTO_CHECK_CACHE_TTL_MS
      if (cacheFresh) return@launch

      val endpoints = officialEndpointsOverride ?: DrxOtaConfig.manifestEndpointCandidates()
      checkOfficialServerInternal(endpoints = endpoints, currentPrefs = currentPrefs)
    }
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
        errorMessage = null,
        developerWarningMessage = null,
        isDownloadCancelled = false,
        manifestSourceLabel = primaryDisplay,
        officialRepoLabel = primaryDisplay,
        isSourceConfigured = true,
      )

    val online = updateManager.isNetworkAvailable()
    if (!online) {
      val cachedRaw = currentPrefs.cachedUpdateManifestJson
      val cachedList =
        if (cachedRaw.isNotBlank()) {
          runCatching {
            UpdatePolicyEngine.resolveDownloadUrlsAgainstManifest(
              UpdatePolicyEngine.parseManifestJson(cachedRaw),
              endpoints.firstOrNull() ?: DrxOtaConfig.OFFICIAL_MANIFEST_URL,
            )
          }.getOrNull().orEmpty()
        } else emptyList()

      if (cachedList.isNotEmpty()) {
        applyManifestList(
          manifests = cachedList,
          sourceLabel = primaryDisplay,
          hasRemoteSourceConfigured = true,
          isOnline = false,
          usingCached = true,
          checkedAtMs = currentPrefs.lastUpdateCheckAtMs.takeIf { it > 0L } ?: now,
          overrideError = "Tidak ada koneksi internet. Menampilkan informasi cache terakhir.",
        )
      } else {
        _uiState.value =
          _uiState.value.copy(
            pipelineState = DrxUpdatePipelineState.OFFLINE,
            serverStatus = OtaServerConnectionStatus.CONNECTION_ERROR,
            isUpdateAvailable = false,
            isSourceConfigured = true,
            isOffline = true,
            lastCheckedAtMs = currentPrefs.lastUpdateCheckAtMs.takeIf { it > 0L } ?: now,
            errorMessage = "Tidak ada koneksi internet. Periksa jaringan lalu ketuk Coba Lagi.",
            statusMessage = "Offline — gagal terhubung ke DRX Official Update Server.",
          )
      }
      return
    }

    val res = updateManager.fetchOfficialManifest(endpoints)
    res.fold(
      onSuccess = { fetched ->
        prefs.saveCachedUpdateManifest(fetched.rawJson, now)
        applyManifestList(
          manifests = fetched.manifests,
          sourceLabel = primaryDisplay,
          hasRemoteSourceConfigured = true,
          isOnline = true,
          usingCached = false,
          checkedAtMs = now,
        )
      },
      onFailure = { err ->
        val cachedRaw = currentPrefs.cachedUpdateManifestJson
        val cachedList =
          if (cachedRaw.isNotBlank()) {
            runCatching {
              UpdatePolicyEngine.resolveDownloadUrlsAgainstManifest(
                UpdatePolicyEngine.parseManifestJson(cachedRaw),
                endpoints.firstOrNull() ?: DrxOtaConfig.OFFICIAL_MANIFEST_URL,
              )
            }.getOrNull().orEmpty()
          } else emptyList()
        if (cachedList.isNotEmpty()) {
          applyManifestList(
            manifests = cachedList,
            sourceLabel = primaryDisplay,
            hasRemoteSourceConfigured = true,
            isOnline = false,
            usingCached = true,
            checkedAtMs = currentPrefs.lastUpdateCheckAtMs.takeIf { it > 0L } ?: now,
            overrideError = err.message ?: "Server update DRX tidak dapat dijangkau; menampilkan cache terakhir.",
          )
        } else {
          _uiState.value =
            _uiState.value.copy(
              pipelineState = DrxUpdatePipelineState.FAILED,
              serverStatus = OtaServerConnectionStatus.CONNECTION_ERROR,
              isUpdateAvailable = false,
              isSourceConfigured = true,
              isOffline = !updateManager.isNetworkAvailable(),
              lastCheckedAtMs = now,
              errorMessage = err.message ?: "Gagal memeriksa pembaruan dari DRX Official Update Server.",
              statusMessage = err.message ?: "Koneksi ke server update DRX gagal.",
            )
        }
      },
    )
  }

  fun testManifestJson(rawJson: String, sourceLabel: String = DrxOtaConfig.REPOSITORY_DISPLAY) {
    activeCheckJob?.cancel()
    activeCheckJob = viewModelScope.launch(Dispatchers.IO) {
      val now = System.currentTimeMillis()
      _uiState.value =
        _uiState.value.copy(
          pipelineState = DrxUpdatePipelineState.CHECKING,
          serverStatus = OtaServerConnectionStatus.CHECKING,
          errorMessage = null,
          developerWarningMessage = null,
          manifestSourceLabel = sourceLabel,
        )
      val parsed = runCatching { UpdatePolicyEngine.parseManifestJson(rawJson) }.getOrNull().orEmpty()
      if (parsed.isEmpty()) {
        _uiState.value =
          _uiState.value.copy(
            pipelineState = DrxUpdatePipelineState.FAILED,
            serverStatus = OtaServerConnectionStatus.CONNECTION_ERROR,
            isUpdateAvailable = false,
            errorMessage = "Manifest JSON format invalid or empty.",
          )
      } else {
        prefs.saveCachedUpdateManifest(rawJson, now)
        prefs.touchUpdateCheckTimestamp(now)
        applyManifestList(
          manifests = parsed,
          sourceLabel = sourceLabel,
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
    hasRemoteSourceConfigured: Boolean,
    isOnline: Boolean,
    usingCached: Boolean,
    checkedAtMs: Long,
    overrideError: String? = null,
  ) {
    val best = UpdatePolicyEngine.selectBestManifest(manifests)
    val currentVc = BuildConfig.VERSION_CODE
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

    val targetForSkip = if (eval.isInstallableUpdate && best != null) best.versionCode else 0
    prefs.syncOfferedUpdateVersion(targetForSkip, currentVc)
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

    val nextServerStatus =
      when {
        overrideError != null || nextState == DrxUpdatePipelineState.OFFLINE || nextState == DrxUpdatePipelineState.FAILED ->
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

    val installable =
      nextState == DrxUpdatePipelineState.AVAILABLE || nextState == DrxUpdatePipelineState.READY_TO_INSTALL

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
        selectedManifest = best,
        availableManifests = manifests,
        policyState = policy,
        stagedApkFile = if (hasValidStaged) existingFile else null,
        verificationResult = if (hasValidStaged) existingVerif else null,
        manifestSourceLabel = sourceLabel,
        errorMessage = overrideError ?: warningMsg,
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
        installedVersionCode = BuildConfig.VERSION_CODE,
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
                if (eval.status == ManifestEvaluationStatus.OFFLINE) OtaServerConnectionStatus.CONNECTION_ERROR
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
      manifest?.localFileName?.ifBlank { "DRX-GAME-TURBO-PRO-v${manifest.versionName}.apk" }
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
        statusMessage = "Unduhan dibatalkan. Ketuk Unduh Update jika ingin mengulang.",
      )
  }

  private suspend fun runDownloadAndVerifyInternal(manifest: UpdateManifest) {
    if (manifest.downloadUrl.isNotBlank() && !updateManager.isNetworkAvailable()) {
      _uiState.value =
        _uiState.value.copy(
          pipelineState = DrxUpdatePipelineState.OFFLINE,
          serverStatus = OtaServerConnectionStatus.CONNECTION_ERROR,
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
            requireStrictlyHigherThanVersionCode = BuildConfig.VERSION_CODE.toLong(),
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
              developerWarningMessage = null,
              isUpdateAvailable = true,
              statusMessage = "Terverifikasi ${file.name} (${verif.sha256Full.take(16)}).",
            )
        } else {
          runCatching { file.delete() }
          // Failed verification never counts as user skip!
          val isPolicyReject = verif.sameOrLowerVersionCode || verif.signatureMatchesInstalled == false || !verif.appIdMatches
          _uiState.value =
            _uiState.value.copy(
              pipelineState =
                if (isPolicyReject) DrxUpdatePipelineState.REJECTED_WARNING
                else DrxUpdatePipelineState.FAILED,
              stagedApkFile = null,
              verificationResult = verif,
              isUpdateAvailable = !isPolicyReject,
              developerWarningMessage = if (isPolicyReject) verif.errorReason else null,
              errorMessage = verif.errorReason,
              statusMessage = verif.errorReason,
            )
        }
      },
      onFailure = { err ->
        // Download failure NEVER counts as user skip
        _uiState.value =
          _uiState.value.copy(
            pipelineState = DrxUpdatePipelineState.FAILED,
            serverStatus = OtaServerConnectionStatus.CONNECTION_ERROR,
            errorMessage = err.message ?: "Unduhan gagal.",
            statusMessage = err.message ?: "Unduhan gagal.",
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
          currentVersionCode = BuildConfig.VERSION_CODE,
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
