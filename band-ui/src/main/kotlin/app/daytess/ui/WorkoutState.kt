package app.daytess.ui

import android.os.Bundle
import app.daytess.api.Workout

internal fun saveWorkout(workout: Workout, ownerSource: String) = Bundle().apply {
    putString("ownerSource", ownerSource)
    putLong("start", workout.startMillis)
    putLong("end", workout.endMillis)
    putString("sport", workout.sport)
    workout.meters?.let { putDouble("meters", it) }
    workout.kcal?.let { putInt("kcal", it) }
    workout.averagePulse?.let { putInt("pulse", it) }
    workout.source?.let { putString("source", it) }
    workout.summaryId?.let { putLong("summaryId", it) }
    workout.zoneId?.let { putString("zoneId", it) }
}

/** Saved state may outlive the selected device; never pair its track with another band's day. */
internal fun restoreWorkout(saved: Bundle, ownerSource: String): Workout? {
    if (saved.getString("ownerSource") != ownerSource) return null
    val source = saved.getString("source")
    if (source != null && source != ownerSource) return null
    return Workout(saved.getLong("start"), saved.getLong("end"), saved.getString("sport").orEmpty(),
        if (saved.containsKey("meters")) saved.getDouble("meters") else null,
        if (saved.containsKey("kcal")) saved.getInt("kcal") else null,
        if (saved.containsKey("pulse")) saved.getInt("pulse") else null,
        source = source,
        summaryId = if (saved.containsKey("summaryId")) saved.getLong("summaryId") else null,
        zoneId = saved.getString("zoneId"))
}
