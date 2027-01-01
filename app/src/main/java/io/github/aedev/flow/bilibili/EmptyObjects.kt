package io.github.aedev.flow.bilibili

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.StructureKind
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** Bilibili's PHP services write an empty object as `[]`: members [shape] declares as objects dropped, model default applies. */
@OptIn(ExperimentalSerializationApi::class)
internal fun JsonElement.withoutEmptyObjects(shape: SerialDescriptor): JsonElement =
    when {
        this is JsonObject && shape.kind == StructureKind.CLASS -> {
            withoutEmptyObjects { name -> shape.getElementIndex(name).takeIf { it >= 0 }?.let(shape::getElementDescriptor) }
        }

        this is JsonObject && shape.kind == StructureKind.MAP -> {
            withoutEmptyObjects { shape.getElementDescriptor(1) }
        }

        this is JsonArray && shape.kind == StructureKind.LIST -> {
            JsonArray(map { it.withoutEmptyObjects(shape.getElementDescriptor(0)) })
        }

        else -> {
            this
        }
    }

@OptIn(ExperimentalSerializationApi::class)
private fun JsonObject.withoutEmptyObjects(shapeOf: (String) -> SerialDescriptor?): JsonObject =
    JsonObject(
        buildMap {
            for ((name, value) in this@withoutEmptyObjects) {
                val shape = shapeOf(name)
                val isObject = shape?.kind == StructureKind.CLASS || shape?.kind == StructureKind.MAP
                if (isObject && value is JsonArray && value.isEmpty()) continue
                put(name, if (shape == null) value else value.withoutEmptyObjects(shape))
            }
        },
    )
