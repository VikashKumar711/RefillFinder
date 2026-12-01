package com.example.myapplication

import android.content.Context
import android.location.Location
import androidx.room.*
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

// =========================================================================
// HELPERS: FLOOR FORMATTING & HYDRATION CALCULATOR
// =========================================================================

fun formatFloorName(floor: Int): String {
    val suffix = when {
        floor % 100 in 11..13 -> "th"
        floor % 10 == 1 -> "st"
        floor % 10 == 2 -> "nd"
        floor % 10 == 3 -> "rd"
        else -> "th"
    }
    return "$floor$suffix Floor"
}

enum class Gender(val label: String) {
    MALE("Male"),
    FEMALE("Female"),
    OTHER("Other")
}

object HydrationCalculator {
    /**
     * Calculates recommended daily drinking water in milliliters (ml)
     * based on age and gender.
     */
    fun calculateDailyWaterMl(age: Int, gender: Gender): Int {
        val baseMl = when {
            age <= 8 -> 1600
            age in 9..13 -> when (gender) {
                Gender.MALE -> 2100
                Gender.FEMALE -> 1900
                Gender.OTHER -> 2000
            }
            age in 14..18 -> when (gender) {
                Gender.MALE -> 2800
                Gender.FEMALE -> 2200
                Gender.OTHER -> 2500
            }
            age in 19..59 -> when (gender) {
                Gender.MALE -> 3500
                Gender.FEMALE -> 2700
                Gender.OTHER -> 3100
            }
            else -> when (gender) {
                Gender.MALE -> 3100
                Gender.FEMALE -> 2400
                Gender.OTHER -> 2750
            }
        }
        return baseMl
    }
}

data class UserProfile(
    val uid: String = "",
    val email: String = "",
    val age: Int = 20,
    val gender: Gender = Gender.MALE,
    val isAdmin: Boolean = false
)

// =========================================================================
// ROOM ENTITIES & DAOs
// =========================================================================

@Entity(tableName = "water_refillers")
data class WaterRefillerStation(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
    val blockName: String,
    val blockType: String,             // "ACADEMIC", "HOSTEL", "FACILITY", "SPORTS"
    val floor: Int,                    // Academic: 2, 4, 6, 8; Hostel: 1..6
    val wingLocation: String,
    val isWorking: Boolean = true,
    val waterType: String = "Cold & RO Purified",
    val lastReportedTimestamp: Long = System.currentTimeMillis(),
    val latitude: Double = 0.0,
    val longitude: Double = 0.0
)

@Entity(tableName = "feedback_reports")
data class BrokenFeedbackReport(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
    val stationId: Int,
    val blockName: String,
    val floor: Int,
    val issueCategory: String,         // e.g. "Water filter not working"
    val messageToAdmin: String,
    val reportedByEmail: String,
    val timestamp: Long = System.currentTimeMillis(),
    val isResolved: Boolean = false
)

@Dao
interface WaterRefillerDao {
    @Query("SELECT * FROM water_refillers ORDER BY blockName, floor ASC")
    fun getAllStations(): Flow<List<WaterRefillerStation>>

    @Query("UPDATE water_refillers SET isWorking = :isWorking, lastReportedTimestamp = :timestamp WHERE id = :stationId")
    suspend fun updateWorkingStatus(stationId: Int, isWorking: Boolean, timestamp: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(stations: List<WaterRefillerStation>)

    @Query("SELECT COUNT(*) FROM water_refillers")
    suspend fun getCount(): Int
}

@Dao
interface FeedbackReportDao {
    @Query("SELECT * FROM feedback_reports ORDER BY isResolved ASC, timestamp DESC")
    fun getAllReports(): Flow<List<BrokenFeedbackReport>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReport(report: BrokenFeedbackReport)

    @Query("UPDATE feedback_reports SET isResolved = 1 WHERE stationId = :stationId")
    suspend fun markReportsResolvedForStation(stationId: Int)
}

@Database(
    entities = [WaterRefillerStation::class, BrokenFeedbackReport::class],
    version = 5,
    exportSchema = false
)
abstract class RefillFinderDatabase : RoomDatabase() {
    abstract fun waterRefillerDao(): WaterRefillerDao
    abstract fun feedbackReportDao(): FeedbackReportDao

    companion object {
        @Volatile
        private var INSTANCE: RefillFinderDatabase? = null

        fun getDatabase(context: Context, scope: CoroutineScope): RefillFinderDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    RefillFinderDatabase::class.java,
                    "refill_finder_db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .addCallback(DatabaseCallback(scope))
                    .build()
                INSTANCE = instance
                instance
            }
        }

        private class DatabaseCallback(private val scope: CoroutineScope) : RoomDatabase.Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
                INSTANCE?.let { database ->
                    scope.launch(Dispatchers.IO) {
                        seedLpuCampusData(database.waterRefillerDao())
                    }
                }
            }
        }

        suspend fun seedLpuCampusData(dao: WaterRefillerDao) {
            val stations = mutableListOf<WaterRefillerStation>()

            // ACADEMIC BLOCKS: Even floors 2nd, 4th, 6th, 8th
            val academicBlocks = listOf(
                Pair("Block 25", Pair(31.251278, 75.702556)),
                Pair("Block 26", Pair(31.251278, 75.702556)),
                Pair("Block 27", Pair(31.252880, 75.703327)),
                Pair("Block 28", Pair(31.252886, 75.703747)),
                Pair("Block 29", Pair(31.252833, 75.704306)),
                Pair("Block 31", Pair(31.252833, 75.704300)),
                Pair("Block 34", Pair(31.251578, 75.704968)),
                Pair("Block 33", Pair(31.251718, 75.704967)),
                Pair("Block 32", Pair(31.252225, 75.704929)),
                Pair("Block 36", Pair(31.251398, 75.704196)),
                Pair("Block 37", Pair(31.251818, 75.703391)),
                Pair("Block 38", Pair(31.252182, 75.702865)),
                Pair("Block 1", Pair(31.251820, 75.701540)),
                Pair("Block 2", Pair(31.252210, 75.702010)),
                Pair("Block 3", Pair(31.252540, 75.702430))
            )

            for ((block, coords) in academicBlocks) {
                for (floor in 2..8 step 2) {
                    stations.add(
                        WaterRefillerStation(
                            blockName = block,
                            blockType = "ACADEMIC",
                            floor = floor,
                            wingLocation = "${formatFloorName(floor)} / Near Central Staircase",
                            isWorking = true,
                            latitude = coords.first,
                            longitude = coords.second
                        )
                    )
                }
            }

            // HOSTEL BLOCKS: Every floor 1st to 6th
            val hostelBlocks = listOf(
                Pair("BH-1", Pair(31.256010, 75.707010)),
                Pair("BH-2", Pair(31.256520, 75.707530)),
                Pair("BH-3", Pair(31.257010, 75.708020)),
                Pair("BH-4", Pair(31.257520, 75.708510)),
                Pair("BH-5", Pair(31.248663, 75.703322)),
                Pair("BH-6", Pair(31.247731, 75.703245)),
                Pair("BH-7", Pair(31.249523, 75.698183)),
                Pair("BH-8", Pair(31.248864, 75.708126)),
                Pair("BH-9", Pair(31.249208, 75.707917)),
                Pair("BH-10", Pair(31.248927, 75.706963)),
                Pair("BH-11", Pair(31.249195, 75.706735)),
                Pair("BH-12", Pair(31.249195, 75.706735)),
                Pair("BH-13", Pair(31.248468, 75.708499)),
                Pair("GH-1", Pair(31.251030, 75.706020)),
                Pair("GH-2", Pair(31.251520, 75.706510)),
                Pair("GH-3", Pair(31.256881, 75.705355)),
                Pair("GH-4", Pair(31.256382, 75.704163)),
                Pair("GH-5", Pair(31.253763, 75.700725)),
                Pair("GH-6", Pair(31.253836, 75.701202)),
                Pair("GH-7", Pair(31.251278, 75.702556))
            )

            for ((hostel, coords) in hostelBlocks) {
                for (floor in 1..6) {
                    stations.add(
                        WaterRefillerStation(
                            blockName = hostel,
                            blockType = "HOSTEL",
                            floor = floor,
                            wingLocation = if (floor == 1) "1st Floor / Reception & Mess Area" else "${formatFloorName(floor)} Corridor",
                            isWorking = true,
                            latitude = coords.first,
                            longitude = coords.second
                        )
                    )
                }
            }

            // CENTRAL FACILITIES
            stations.addAll(
                listOf(
                    WaterRefillerStation(
                        blockName = "Uni-Mall",
                        blockType = "FACILITY",
                        floor = 2,
                        wingLocation = "2nd Floor Food Court Area",
                        isWorking = true,
                        latitude = 31.252750,
                        longitude = 75.703850
                    ),
                    WaterRefillerStation(
                        blockName = "Central Library",
                        blockType = "FACILITY",
                        floor = 1,
                        wingLocation = "1st Floor Reading Hall Entry",
                        isWorking = true,
                        latitude = 31.253020,
                        longitude = 75.703010
                    ),
                    WaterRefillerStation(
                        blockName = "Near Main Gate",
                        blockType = "FACILITY",
                        floor = 1,
                        wingLocation = "1st Floor / Security Point",
                        isWorking = true,
                        latitude = 31.260210,
                        longitude = 75.707296
                    ),
                    WaterRefillerStation(
                        blockName = "Under Shed",
                        blockType = "SPORTS",
                        floor = 1,
                        wingLocation = "1st Floor Courtside Area",
                        isWorking = true,
                        latitude = 31.249039,
                        longitude = 75.702298
                    ),
                    WaterRefillerStation(
                        blockName = "Indoor Stadium",
                        blockType = "SPORTS",
                        floor = 1,
                        wingLocation = "1st Floor Arena Entrance",
                        isWorking = true,
                        latitude = 31.250486,
                        longitude = 75.702153
                    )
                )
            )

            dao.insertAll(stations)
        }
    }
}

// =========================================================================
// ROUTE CALCULATION
// =========================================================================

data class RouteRecommendation(
    val station: WaterRefillerStation,
    val distanceMeters: Int,
    val walkingTimeMinutes: Int,
    val directionsSummary: String
)

object RefillNavigator {
    fun calculateRoutes(
        liveLat: Double,
        liveLng: Double,
        detectedBlock: String,
        stations: List<WaterRefillerStation>
    ): List<RouteRecommendation> {
        return stations.map { station ->
            val distanceResults = FloatArray(1)
            Location.distanceBetween(
                liveLat, liveLng,
                station.latitude, station.longitude,
                distanceResults
            )
            val distanceMeters = distanceResults[0].toInt()
            val walkingMinutes = ((distanceMeters / 75.0) + 0.5).toInt().coerceAtLeast(1)
            val isSameBlock = station.blockName.equals(detectedBlock, ignoreCase = true)
            val floorName = formatFloorName(station.floor)

            val directionText = when {
                isSameBlock && distanceMeters < 30 ->
                    "In this block! Refiller is on $floorName (${station.wingLocation})."
                isSameBlock ->
                    "At ${station.blockName}: Head up to $floorName (${station.wingLocation})."
                else ->
                    "Walk ~${distanceMeters}m to ${station.blockName}, $floorName (${station.wingLocation})."
            }

            RouteRecommendation(
                station = station,
                distanceMeters = distanceMeters,
                walkingTimeMinutes = walkingMinutes,
                directionsSummary = directionText
            )
        }.sortedBy { it.distanceMeters }
    }
}
