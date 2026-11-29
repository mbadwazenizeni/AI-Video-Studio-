package com.aivideostudio.app.core.model

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject

/**
 * Current on-disk schema version for [Project]. Bump this whenever the persisted
 * shape changes incompatibly, and add a step to [ProjectMigrations.migrate].
 */
const val CURRENT_PROJECT_SCHEMA_VERSION = 1

/**
 * Pure, side-effect-free migration hook for persisted projects.
 *
 * Projects written before versioning existed have no `schemaVersion` field and are
 * treated as version 1. A project written by a *newer* app (higher version) is rejected
 * with [UnsupportedVersionException] rather than silently decoded with dropped fields.
 */
object ProjectMigrations {

    class UnsupportedVersionException(val found: Int, val supported: Int) : Exception(
        "This project was saved by a newer app version (schema $found). " +
            "Update the app to open it — this build supports up to schema $supported."
    )

    /**
     * Returns a migrated JSON object stamped with [CURRENT_PROJECT_SCHEMA_VERSION].
     * Throws [UnsupportedVersionException] for forward-incompatible versions.
     */
    fun migrate(element: JsonElement): JsonElement {
        val obj = element.jsonObject
        val version = (obj["schemaVersion"] as? JsonPrimitive)?.intOrNull ?: 1
        if (version > CURRENT_PROJECT_SCHEMA_VERSION) {
            throw UnsupportedVersionException(version, CURRENT_PROJECT_SCHEMA_VERSION)
        }
        var current = obj
        // Future step migrations chain here, oldest first, e.g.:
        // if (version < 2) current = migrateV1ToV2(current)
        // if (version < 3) current = migrateV2ToV3(current)
        val stamped = current.toMutableMap()
        stamped["schemaVersion"] = JsonPrimitive(CURRENT_PROJECT_SCHEMA_VERSION)
        return JsonObject(stamped)
    }
}
