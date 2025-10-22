package com.github.mikan.workout.data

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.Serializer
import com.github.mikan.workout.domain.TodayTrainingMenu
import com.google.protobuf.InvalidProtocolBufferException
import java.io.InputStream
import java.io.OutputStream

internal val defaultTodayTrainingMenu = TodayTrainingMenu(sampleTrainingMenuItems).toDataModel()

object TodayTrainingMenuPreferencesSerializer : Serializer<TodayTrainingMenuPreferences> {
    override val defaultValue: TodayTrainingMenuPreferences = defaultTodayTrainingMenu


    override suspend fun readFrom(input: InputStream): TodayTrainingMenuPreferences {
        try {
            return TodayTrainingMenuPreferences.parseFrom(input)
        } catch (e: InvalidProtocolBufferException) {
            throw CorruptionException("Cannot read proto.", e)
        }
    }

    override suspend fun writeTo(
        t: TodayTrainingMenuPreferences,
        output: OutputStream
    ) {
        t.writeTo(output)
    }
}