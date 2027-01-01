package com.cyclepulse.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface RideDao {
    @Query("SELECT * FROM rides ORDER BY startTimeMs DESC")
    fun observeAllRides(): Flow<List<RideEntity>>

    @Query("SELECT * FROM rides WHERE id = :rideId")
    suspend fun getRideById(rideId: Long): RideEntity?

    @Query("SELECT * FROM track_points WHERE rideId = :rideId ORDER BY timestampMs ASC")
    suspend fun getTrackPoints(rideId: Long): List<TrackPointEntity>

    @Query("SELECT * FROM ride_events WHERE rideId = :rideId ORDER BY startTimeMs ASC")
    suspend fun getRideEvents(rideId: Long): List<RideEventEntity>

    @Query("SELECT * FROM km_splits WHERE rideId = :rideId ORDER BY kmNumber ASC")
    suspend fun getKmSplits(rideId: Long): List<KmSplitEntity>

    @Insert
    suspend fun insertRide(ride: RideEntity): Long

    @Insert
    suspend fun insertTrackPoints(points: List<TrackPointEntity>)

    @Insert
    suspend fun insertEvents(events: List<RideEventEntity>)

    @Insert
    suspend fun insertKmSplits(splits: List<KmSplitEntity>)

    @Query("DELETE FROM rides WHERE id = :rideId")
    suspend fun deleteRide(rideId: Long)

    @Query("DELETE FROM rides WHERE isDemo = 1")
    suspend fun deleteDemoRides()
}
