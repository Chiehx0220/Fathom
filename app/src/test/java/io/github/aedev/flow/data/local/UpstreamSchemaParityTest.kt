package io.github.aedev.flow.data.local

import com.google.common.truth.Truth.assertWithMessage
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test
import java.io.File

/** Newest fork schema carries the newest upstream schema: table, column and index sets. */
class UpstreamSchemaParityTest {
    private val dir = File("schemas/io.github.aedev.flow.data.local.AppDatabase")

    private fun versions() =
        dir
            .listFiles()
            .orEmpty()
            .mapNotNull { it.nameWithoutExtension.toIntOrNull() }
            .sorted()

    private fun shape(version: Int): Map<String, Set<String>> {
        val root = Json.parseToJsonElement(File(dir, "$version.json").readText()).jsonObject
        val database = root.getValue("database").jsonObject
        val entities = database.getValue("entities").jsonArray
        return entities.associate { entity ->
            val table = entity.jsonObject
            val columns = table.names("fields", "columnName").map { "column $it" }
            val indices = table.names("indices", "name").map { "index $it" }
            table.getValue("tableName").jsonPrimitive.content to (columns + indices).toSet()
        }
    }

    private fun JsonObject.names(
        array: String,
        key: String,
    ): List<String> {
        val items = (this[array] as? JsonArray).orEmpty()
        return items.map { valueOf(it, key) }
    }

    private fun valueOf(
        item: JsonElement,
        key: String,
    ): String {
        val field = item.jsonObject.getValue(key)
        return field.jsonPrimitive.content
    }

    @Test
    fun `the newest fork schema carries everything of the newest upstream schema`() {
        val upstream = versions().last { it < FORK_BASE }
        val fork = versions().last()
        val actual = shape(fork)
        val missing =
            shape(upstream).flatMap { (table, parts) ->
                if (table !in actual) listOf("table $table") else (parts - actual.getValue(table)).map { "$table: $it" }
            }

        assertWithMessage("Upstream schema $upstream has parts the fork schema $fork lacks; add a fork migration")
            .that(missing)
            .isEmpty()
    }

    private companion object {
        const val FORK_BASE = 10000
    }
}
