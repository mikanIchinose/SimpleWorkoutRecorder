package com.github.mikan.workout.data

import kotlinx.collections.immutable.PersistentList
import kotlinx.collections.immutable.toPersistentList
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/**
 * Custom serializer for PersistentList to handle kotlinx.serialization.
 *
 * This serializer converts PersistentList to a regular List for serialization
 * and back to PersistentList for deserialization.
 *
 * @param T The type of elements in the PersistentList
 * @param elementSerializer The serializer for the element type
 */
class PersistentListSerializer<T>(
    private val elementSerializer: KSerializer<T>
) : KSerializer<PersistentList<T>> {
    private val listSerializer = ListSerializer(elementSerializer)

    override val descriptor: SerialDescriptor = listSerializer.descriptor

    override fun serialize(encoder: Encoder, value: PersistentList<T>) {
        listSerializer.serialize(encoder, value)
    }

    override fun deserialize(decoder: Decoder): PersistentList<T> {
        return listSerializer.deserialize(decoder).toPersistentList()
    }
}
