package com.github.mikan.workout.data

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.Serializer
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.serializer
import java.io.InputStream
import java.io.OutputStream

internal class KotlinxSerializationSerializer<T>(
    override val defaultValue: T,
    private val json: Json,
    private val serializer: KSerializer<T>,
) : Serializer<T> {
    override suspend fun readFrom(input: InputStream): T {
        try {
            return json.decodeFromString(serializer, input.readBytes().decodeToString())
        } catch (e: SerializationException) {
            throw CorruptionException("Unable to read TodayTrainingMenu", e)
        }
    }

    override suspend fun writeTo(t: T, output: OutputStream) {
        output.write(json.encodeToString(serializer, t).encodeToByteArray())
    }
}

@Suppress("FunctionName")
internal inline fun <reified T> KotlinxSerializationSerializer(
    defaultValue: T,
    json: Json
): KotlinxSerializationSerializer<T> {
    return KotlinxSerializationSerializer(
        defaultValue = defaultValue,
        json = json,
        serializer = serializer<T>(),
    )
}
