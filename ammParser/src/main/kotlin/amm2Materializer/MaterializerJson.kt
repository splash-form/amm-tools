package org.splashform.amm2Materializer

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNamingStrategy

/**
 * Shared [Json] instance for decoding shredded ADL2 JSON fragments into the `@Serializable` DTOs
 * in [SectionDtos], and from there into the real `ammModel` domain classes (see
 * [SectionMaterializers]).
 *
 * Every shredded JSON key is snake_case, straight from ODIN attribute names (see
 * [org.splashform.adl2Shredder.ShreddedArchetypeWriter]); every DTO property below is camelCase,
 * straight Kotlin convention. [JsonNamingStrategy.SnakeCase] bridges the two without needing a
 * `@SerialName` on every property.
 */
val MATERIALIZER_JSON: Json = Json {
    namingStrategy = JsonNamingStrategy.SnakeCase
    ignoreUnknownKeys = true
}
