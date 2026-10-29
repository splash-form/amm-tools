import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.jupiter.api.Test
import org.splashform.adl2Shredder.ShreddedValueTypes
import kotlin.test.assertEquals

class ShreddedValueTypesTest {

    @Test
    fun singleValuesAtListPathsBecomeArrays() {
        val description = Json.parseToJsonElement(
            """{"other_contributors": "A N Other",
               |"details": {"en": {"language": "en", "purpose": "p", "keywords": "blood pressure"},
               |            "de": {"language": "de", "purpose": "p", "keywords": ["Blutdruck", "BD"]}}}""".trimMargin()
        )
        val result = ShreddedValueTypes.normalise("description", description).jsonObject

        assertEquals(JsonArray(listOf(JsonPrimitive("A N Other"))), result["other_contributors"])
        val details = result.getValue("details").jsonObject
        assertEquals(JsonArray(listOf(JsonPrimitive("blood pressure"))), details.getValue("en").jsonObject["keywords"])
        assertEquals(2, details.getValue("de").jsonObject.getValue("keywords").jsonArray.size)
        assertEquals(JsonPrimitive("p"), details.getValue("en").jsonObject["purpose"])
    }

    @Test
    fun valueSetMembersBecomeArrays() {
        val terminology = Json.parseToJsonElement("""{"value_sets": {"ac1": {"id": "ac1", "members": "at1"}}}""")
        val result = ShreddedValueTypes.normalise("terminology", terminology).jsonObject
        val valueSet = result.getValue("value_sets").jsonObject.getValue("ac1").jsonObject

        assertEquals(JsonArray(listOf(JsonPrimitive("at1"))), valueSet["members"])
        assertEquals(JsonPrimitive("ac1"), valueSet["id"])
    }
}
