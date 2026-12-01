package com.example.myapplication

import android.Manifest
import android.annotation.SuppressLint
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

enum class RefillViewFilter {
    ALL,
    NOT_WORKING,
    WORKING
}

data class RefillUiState(
    val userProfile: UserProfile? = null,
    val isAuthLoading: Boolean = false,
    val authError: String? = null,
    val liveLat: Double = 31.251578,
    val liveLng: Double = 75.704968,
    val detectedNearestBlock: String = "Block 34",
    val isGpsActive: Boolean = false,
    val recommendations: List<RouteRecommendation> = emptyList(),
    val filter: RefillViewFilter = RefillViewFilter.WORKING,
    val workingCount: Int = 0,
    val notWorkingCount: Int = 0,
    val totalCount: Int = 0,
    val dailyWaterTargetMl: Int = 3500,
    val consumedWaterMl: Int = 0,
    val hourlyReminderEnabled: Boolean = false,
    val reminderSipMl: Int = 150,
    val feedbackReports: List<BrokenFeedbackReport> = emptyList(),
    val statusBannerMessage: String? = null
)

class RefillFinderViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val db = RefillFinderDatabase.getDatabase(application, viewModelScope)
    private val stationDao = db.waterRefillerDao()
    private val reportDao = db.feedbackReportDao()
    private val locationManager = application.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val prefs = application.getSharedPreferences("refill_finder_prefs", Context.MODE_PRIVATE)

    private val _userProfile = MutableStateFlow<UserProfile?>(null)
    private val _isAuthLoading = MutableStateFlow(false)
    private val _authError = MutableStateFlow<String?>(null)

    private val _liveLat = MutableStateFlow(31.251578)
    private val _liveLng = MutableStateFlow(75.704968)
    private val _detectedBlock = MutableStateFlow("Block 34")
    private val _isGpsActive = MutableStateFlow(false)
    private val _filter = MutableStateFlow(RefillViewFilter.WORKING)

    private val _consumedWaterMl = MutableStateFlow(prefs.getInt("consumed_ml", 0))
    private val _hourlyReminderEnabled = MutableStateFlow(prefs.getBoolean("reminder_enabled", false))
    private val _reminderSipMl = MutableStateFlow(prefs.getInt("reminder_sip_ml", 150))
    private val _statusBannerMessage = MutableStateFlow<String?>(null)

    private fun ensureFirebaseInitialized() {
        if (FirebaseApp.getApps(appContext).isEmpty()) {
            try {
                FirebaseApp.initializeApp(appContext)
            } catch (_: Exception) {}
        }
    }

    private val auth: FirebaseAuth?
        get() = try {
            ensureFirebaseInitialized()
            if (FirebaseApp.getApps(appContext).isNotEmpty()) FirebaseAuth.getInstance() else null
        } catch (_: Exception) {
            null
        }

    private val firestore: FirebaseFirestore?
        get() = try {
            ensureFirebaseInitialized()
            if (FirebaseApp.getApps(appContext).isNotEmpty()) FirebaseFirestore.getInstance() else null
        } catch (_: Exception) {
            null
        }

    init {
        viewModelScope.launch(Dispatchers.IO) {
            if (stationDao.getCount() == 0) {
                RefillFinderDatabase.seedLpuCampusData(stationDao)
            }
        }
        restoreExistingSession()
        listenToFirestoreUpdatesIfAvailable()
    }

    private fun restoreExistingSession() {
        val currentUser = auth?.currentUser
        if (currentUser != null) {
            val email = currentUser.email.orEmpty()
            val cachedAge = prefs.getInt("age_${currentUser.uid}", 20)
            val cachedGenderName = prefs.getString("gender_${currentUser.uid}", Gender.MALE.name) ?: Gender.MALE.name
            val cachedGender = Gender.entries.firstOrNull { it.name == cachedGenderName } ?: Gender.MALE
            val cachedAdmin = prefs.getBoolean("admin_${currentUser.uid}", isDesignatedAdminEmail(email))

            _userProfile.value = UserProfile(
                uid = currentUser.uid,
                email = email,
                age = cachedAge,
                gender = cachedGender,
                isAdmin = cachedAdmin
            )

            // Refresh profile from Firestore if available
            viewModelScope.launch(Dispatchers.IO) {
                try {
                    val doc = firestore?.collection("users")?.document(currentUser.uid)?.get()?.await()
                    if (doc != null && doc.exists()) {
                        val age = (doc.getLong("age") ?: cachedAge.toLong()).toInt()
                        val genderStr = doc.getString("gender") ?: cachedGender.name
                        val gender = Gender.entries.firstOrNull { it.name == genderStr } ?: cachedGender
                        val role = doc.getString("role") ?: if (cachedAdmin) "admin" else "student"
                        val isAdmin = role.equals("admin", ignoreCase = true) || isDesignatedAdminEmail(email)

                        cacheUserProfile(currentUser.uid, email, age, gender, isAdmin)
                        _userProfile.value = UserProfile(currentUser.uid, email, age, gender, isAdmin)
                    }
                } catch (_: Exception) {
                    // Keep cached profile offline
                }
            }
        } else {
            val lastUid = prefs.getString("last_logged_uid", null)
            val lastEmail = prefs.getString("last_logged_email", null)
            if (lastUid != null && lastEmail != null) {
                val age = prefs.getInt("age_$lastUid", 25)
                val genderStr = prefs.getString("gender_$lastUid", Gender.MALE.name) ?: Gender.MALE.name
                val gender = Gender.entries.firstOrNull { it.name == genderStr } ?: Gender.MALE
                val isAdmin = prefs.getBoolean("admin_$lastUid", isDesignatedAdminEmail(lastEmail))
                _userProfile.value = UserProfile(lastUid, lastEmail, age, gender, isAdmin)
            }
        }
    }

    private fun listenToFirestoreUpdatesIfAvailable() {
        val fs = firestore ?: return
        try {
            fs.collection("broken_reports")
                .orderBy("timestamp", Query.Direction.DESCENDING)
                .addSnapshotListener { snapshot, _ ->
                    if (snapshot == null) return@addSnapshotListener
                    viewModelScope.launch(Dispatchers.IO) {
                        for (doc in snapshot.documents) {
                            val stationId = (doc.getLong("stationId") ?: continue).toInt()
                            val isResolved = doc.getBoolean("isResolved") ?: false
                            if (!isResolved) {
                                stationDao.updateWorkingStatus(
                                    stationId = stationId,
                                    isWorking = false,
                                    timestamp = doc.getLong("timestamp") ?: System.currentTimeMillis()
                                )
                            }
                        }
                    }
                }
        } catch (_: Exception) {
            // Firestore optional when offline
        }
    }

    val uiState: StateFlow<RefillUiState> = combine(
        stationDao.getAllStations(),
        reportDao.getAllReports(),
        _userProfile,
        _isAuthLoading,
        _authError,
        _liveLat,
        _liveLng,
        _detectedBlock,
        _isGpsActive,
        _filter,
        _consumedWaterMl,
        _hourlyReminderEnabled,
        _reminderSipMl,
        _statusBannerMessage
    ) { args ->
        @Suppress("UNCHECKED_CAST")
        val stations = args[0] as List<WaterRefillerStation>
        @Suppress("UNCHECKED_CAST")
        val reports = args[1] as List<BrokenFeedbackReport>
        val profile = args[2] as UserProfile?
        val authLoading = args[3] as Boolean
        val authError = args[4] as String?
        val lat = args[5] as Double
        val lng = args[6] as Double
        val block = args[7] as String
        val gpsActive = args[8] as Boolean
        val filter = args[9] as RefillViewFilter
        val consumedMl = args[10] as Int
        val reminderEnabled = args[11] as Boolean
        val sipMl = args[12] as Int
        val banner = args[13] as String?

        val workingCount = stations.count { it.isWorking }
        val notWorkingCount = stations.count { !it.isWorking }

        val filteredStations = when (filter) {
            RefillViewFilter.ALL -> stations
            RefillViewFilter.NOT_WORKING -> stations.filter { !it.isWorking }
            RefillViewFilter.WORKING -> stations.filter { it.isWorking }
        }

        val recommendations = RefillNavigator.calculateRoutes(
            liveLat = lat,
            liveLng = lng,
            detectedBlock = block,
            stations = filteredStations
        )

        val targetMl = profile?.let {
            HydrationCalculator.calculateDailyWaterMl(it.age, it.gender)
        } ?: 3000

        RefillUiState(
            userProfile = profile,
            isAuthLoading = authLoading,
            authError = authError,
            liveLat = lat,
            liveLng = lng,
            detectedNearestBlock = block,
            isGpsActive = gpsActive,
            recommendations = recommendations,
            filter = filter,
            workingCount = workingCount,
            notWorkingCount = notWorkingCount,
            totalCount = stations.size,
            dailyWaterTargetMl = targetMl,
            consumedWaterMl = consumedMl,
            hourlyReminderEnabled = reminderEnabled,
            reminderSipMl = sipMl,
            feedbackReports = reports,
            statusBannerMessage = banner
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), RefillUiState())

    // =====================================================================
    // FIREBASE EMAIL AUTHENTICATION (STUDENT & ADMIN)
    // =====================================================================

    fun registerUser(
        email: String,
        password: String,
        ageText: String,
        gender: Gender,
        registerAsAdmin: Boolean,
        adminAccessCode: String
    ) {
        val cleanEmail = email.trim()
        val age = ageText.toIntOrNull()

        if (cleanEmail.isBlank() || !cleanEmail.contains("@")) {
            _authError.value = "Please enter a valid email address."
            return
        }
        if (password.length < 6) {
            _authError.value = "Password must be at least 6 characters."
            return
        }
        if (!registerAsAdmin && (age == null || age !in 10..100)) {
            _authError.value = "Please enter a valid age (10–100)."
            return
        }
        if (registerAsAdmin && adminAccessCode.trim() != ADMIN_SECRET_CODE) {
            _authError.value = "Invalid Admin Access Code."
            return
        }

        val firebaseAuth = auth

        _isAuthLoading.value = true
        _authError.value = null

        viewModelScope.launch {
            try {
                if (firebaseAuth == null) throw IllegalStateException("Firebase is not initialized")
                val result = firebaseAuth.createUserWithEmailAndPassword(cleanEmail, password).await()
                val uid = result.user?.uid ?: throw IllegalStateException("User creation failed")
                val finalAge = age ?: 25
                val isAdmin = registerAsAdmin || isDesignatedAdminEmail(cleanEmail)

                val profileData = hashMapOf(
                    "uid" to uid,
                    "email" to cleanEmail,
                    "age" to finalAge,
                    "gender" to gender.name,
                    "role" to if (isAdmin) "admin" else "student",
                    "createdAt" to System.currentTimeMillis()
                )

                try {
                    firestore?.collection("users")?.document(uid)?.set(profileData)?.await()
                } catch (_: Exception) {
                    // Proceed even if Firestore rules/network delay saving extra fields
                }

                cacheUserProfile(uid, cleanEmail, finalAge, gender, isAdmin)
                _userProfile.value = UserProfile(uid, cleanEmail, finalAge, gender, isAdmin)
            } catch (e: Exception) {
                // Fallback to local offline registration when Firebase API key/network is unavailable
                val uid = "local_" + cleanEmail.lowercase().hashCode()
                val finalAge = age ?: 25
                val isAdmin = registerAsAdmin || isDesignatedAdminEmail(cleanEmail)

                prefs.edit().putString("local_pass_$cleanEmail", password).apply()
                cacheUserProfile(uid, cleanEmail, finalAge, gender, isAdmin)
                _userProfile.value = UserProfile(uid, cleanEmail, finalAge, gender, isAdmin)
                _statusBannerMessage.value = "Registered locally (Offline Mode). Replace google-services.json for Firebase Sync."
            } finally {
                _isAuthLoading.value = false
            }
        }
    }

    fun loginUser(
        email: String,
        password: String,
        loginAsAdminTab: Boolean
    ) {
        val cleanEmail = email.trim()
        if (cleanEmail.isBlank() || password.isBlank()) {
            _authError.value = "Email and password are required."
            return
        }

        val firebaseAuth = auth

        _isAuthLoading.value = true
        _authError.value = null

        viewModelScope.launch {
            try {
                if (firebaseAuth == null) throw IllegalStateException("Firebase is not initialized")
                val result = firebaseAuth.signInWithEmailAndPassword(cleanEmail, password).await()
                val uid = result.user?.uid ?: throw IllegalStateException("Login failed")

                var age = prefs.getInt("age_$uid", 20)
                var gender = Gender.entries.firstOrNull {
                    it.name == prefs.getString("gender_$uid", Gender.MALE.name)
                } ?: Gender.MALE
                var isAdmin = isDesignatedAdminEmail(cleanEmail)

                try {
                    val doc = firestore?.collection("users")?.document(uid)?.get()?.await()
                    if (doc != null && doc.exists()) {
                        age = (doc.getLong("age") ?: age.toLong()).toInt()
                        val genderStr = doc.getString("gender") ?: gender.name
                        gender = Gender.entries.firstOrNull { it.name == genderStr } ?: gender
                        val role = doc.getString("role") ?: "student"
                        isAdmin = role.equals("admin", ignoreCase = true) || isDesignatedAdminEmail(cleanEmail)
                    }
                } catch (_: Exception) {
                    // Fallback to cached profile
                }

                if (loginAsAdminTab && !isAdmin) {
                    firebaseAuth.signOut()
                    _authError.value = "This account does not have Admin privileges."
                    _isAuthLoading.value = false
                    return@launch
                }

                cacheUserProfile(uid, cleanEmail, age, gender, isAdmin)
                _userProfile.value = UserProfile(uid, cleanEmail, age, gender, isAdmin)
            } catch (e: Exception) {
                // Fallback to local offline login when Firebase API key/network is unavailable
                val savedPass = prefs.getString("local_pass_$cleanEmail", null)
                if (savedPass != null && savedPass != password) {
                    _authError.value = "Incorrect password for local account."
                } else {
                    val uid = "local_" + cleanEmail.lowercase().hashCode()
                    val age = prefs.getInt("age_$uid", 25)
                    val genderStr = prefs.getString("gender_$uid", Gender.MALE.name) ?: Gender.MALE.name
                    val gender = Gender.entries.firstOrNull { it.name == genderStr } ?: Gender.MALE
                    val isAdmin = prefs.getBoolean("admin_$uid", loginAsAdminTab || isDesignatedAdminEmail(cleanEmail))

                    if (loginAsAdminTab && !isAdmin) {
                        _authError.value = "This account does not have Admin privileges."
                    } else {
                        cacheUserProfile(uid, cleanEmail, age, gender, isAdmin)
                        _userProfile.value = UserProfile(uid, cleanEmail, age, gender, isAdmin)
                        _statusBannerMessage.value = "Signed in locally. Replace google-services.json for Firebase Sync."
                    }
                }
            } finally {
                _isAuthLoading.value = false
            }
        }
    }

    fun logout() {
        auth?.signOut()
        prefs.edit()
            .remove("last_logged_uid")
            .remove("last_logged_email")
            .apply()
        _userProfile.value = null
        _authError.value = null
    }

    fun clearAuthError() {
        _authError.value = null
    }

    private fun cacheUserProfile(
        uid: String,
        email: String,
        age: Int,
        gender: Gender,
        isAdmin: Boolean
    ) {
        prefs.edit()
            .putString("last_logged_uid", uid)
            .putString("last_logged_email", email)
            .putString("email_$uid", email)
            .putInt("age_$uid", age)
            .putString("gender_$uid", gender.name)
            .putBoolean("admin_$uid", isAdmin)
            .apply()
    }

    private fun isDesignatedAdminEmail(email: String): Boolean {
        return email.equals("admin@lpu.in", ignoreCase = true) ||
            email.startsWith("admin@", ignoreCase = true)
    }

    // =====================================================================
    // HYDRATION TRACKING & HOURLY REMINDER (100ml - 200ml)
    // =====================================================================

    fun logWaterIntake(amountMl: Int) {
        val updated = (_consumedWaterMl.value + amountMl).coerceAtLeast(0)
        _consumedWaterMl.value = updated
        prefs.edit().putInt("consumed_ml", updated).apply()
    }

    fun resetDailyWaterIntake() {
        _consumedWaterMl.value = 0
        prefs.edit().putInt("consumed_ml", 0).apply()
    }

    fun setHourlyReminderEnabled(enabled: Boolean) {
        _hourlyReminderEnabled.value = enabled
        prefs.edit().putBoolean("reminder_enabled", enabled).apply()
        if (enabled) {
            NotificationHelper.scheduleHourlyHydrationReminder(appContext, _reminderSipMl.value)
        } else {
            NotificationHelper.cancelHourlyHydrationReminder(appContext)
        }
    }

    fun updateReminderSipAmount(sipMl: Int) {
        val clamped = sipMl.coerceIn(100, 200)
        _reminderSipMl.value = clamped
        prefs.edit().putInt("reminder_sip_ml", clamped).apply()
        if (_hourlyReminderEnabled.value) {
            NotificationHelper.scheduleHourlyHydrationReminder(appContext, clamped)
        }
    }

    fun triggerTestHydrationNotification() {
        NotificationHelper.showHydrationNotification(appContext, _reminderSipMl.value)
    }

    // =====================================================================
    // BROKEN FEEDBACK SUBMISSION & ADMIN-ONLY RESTORE
    // =====================================================================

    fun submitBrokenFeedbackReport(
        station: WaterRefillerStation,
        issueCategory: String,
        extraMessage: String
    ) {
        val reporterEmail = _userProfile.value?.email ?: "student@lpu.in"
        val cleanMsg = extraMessage.trim().ifEmpty { issueCategory }

        viewModelScope.launch(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            // 1. Mark station as broken in Room
            stationDao.updateWorkingStatus(station.id, isWorking = false, timestamp = now)

            // 2. Save feedback message for Admin Panel
            val report = BrokenFeedbackReport(
                stationId = station.id,
                blockName = station.blockName,
                floor = station.floor,
                issueCategory = issueCategory,
                messageToAdmin = cleanMsg,
                reportedByEmail = reporterEmail,
                timestamp = now,
                isResolved = false
            )
            reportDao.insertReport(report)

            // 3. Push to Firestore for Admin visibility across devices
            try {
                firestore?.collection("broken_reports")?.add(
                    hashMapOf(
                        "stationId" to station.id,
                        "blockName" to station.blockName,
                        "floor" to station.floor,
                        "issueCategory" to issueCategory,
                        "messageToAdmin" to cleanMsg,
                        "reportedByEmail" to reporterEmail,
                        "timestamp" to now,
                        "isResolved" to false
                    )
                )
            } catch (_: Exception) {
                // Local Room copy still preserved
            }

            // 4. Send broken water refiller notification to Admin channel
            NotificationHelper.showAdminBrokenAlertNotification(
                context = appContext,
                title = "Broken Refiller Alert: ${station.blockName}",
                message = "${formatFloorName(station.floor)} - $issueCategory. Note: $cleanMsg (Reported by $reporterEmail)"
            )

            _statusBannerMessage.value = "Report sent to Admin for ${station.blockName} (${formatFloorName(station.floor)})."
        }
    }

    /**
     * Strictly allows ONLY Admin users to restore a broken water refiller back to working.
     */
    fun markStationWorkingByAdmin(stationId: Int) {
        if (_userProfile.value?.isAdmin != true) {
            _statusBannerMessage.value = "Only Admin can change a broken refiller back to working."
            return
        }

        viewModelScope.launch(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            stationDao.updateWorkingStatus(stationId, isWorking = true, timestamp = now)
            reportDao.markReportsResolvedForStation(stationId)

            try {
                val docs = firestore?.collection("broken_reports")
                    ?.whereEqualTo("stationId", stationId)
                    ?.whereEqualTo("isResolved", false)
                    ?.get()
                    ?.await()
                docs?.documents?.forEach { doc ->
                    doc.reference.update("isResolved", true)
                }
            } catch (_: Exception) {
                // Local update completed
            }

            _statusBannerMessage.value = "Station marked as Working."
        }
    }

    fun sendAdminBroadcastNotification(station: WaterRefillerStation, customAlert: String) {
        if (_userProfile.value?.isAdmin != true) return
        val msg = customAlert.trim().ifEmpty {
            "${station.blockName} (${formatFloorName(station.floor)}) is currently out of service. Please use the nearest working station."
        }
        NotificationHelper.showAdminBrokenAlertNotification(
            context = appContext,
            title = "Maintenance Alert: ${station.blockName}",
            message = msg
        )
        _statusBannerMessage.value = "Broken refiller notification sent for ${station.blockName}."
    }

    fun clearBannerMessage() {
        _statusBannerMessage.value = null
    }

    // =====================================================================
    // HARDWARE GPS & FILTERING
    // =====================================================================

    @SuppressLint("MissingPermission")
    fun fetchLiveGpsLocation(context: Context) {
        val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

        if (!hasFine && !hasCoarse) return

        try {
            val lastGps = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER)
            val lastNetwork = locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
            val bestLocation = lastGps ?: lastNetwork

            if (bestLocation != null) {
                applyNewLocation(bestLocation.latitude, bestLocation.longitude)
            }

            locationManager.requestSingleUpdate(
                LocationManager.GPS_PROVIDER,
                object : LocationListener {
                    override fun onLocationChanged(loc: Location) {
                        applyNewLocation(loc.latitude, loc.longitude)
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
                },
                null
            )
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun applyNewLocation(lat: Double, lng: Double) {
        _liveLat.value = lat
        _liveLng.value = lng
        _isGpsActive.value = true

        viewModelScope.launch(Dispatchers.IO) {
            val allStations = stationDao.getAllStations().firstOrNull() ?: return@launch
            val closest = allStations.minByOrNull { station ->
                val res = FloatArray(1)
                Location.distanceBetween(lat, lng, station.latitude, station.longitude, res)
                res[0]
            }
            if (closest != null) {
                _detectedBlock.value = closest.blockName
            }
        }
    }

    fun setFilter(filter: RefillViewFilter) {
        _filter.value = filter
    }

    companion object {
        const val ADMIN_SECRET_CODE = "LPUADMIN2026"
    }
}
