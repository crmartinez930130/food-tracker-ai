package com.foodtracker.app.data

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.plugins.HttpTimeoutCapability
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpMethod
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.ByteReadChannel
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val SAMPLE_MEALS_JSON = """
[
  {
    "id": 1,
    "occurredAt": "2026-01-01T08:00:00.000Z",
    "createdAt": "2026-01-01T08:00:01.000Z",
    "notes": null,
    "items": [
      {
        "name": "Grilled chicken breast",
        "estimatedGrams": 150,
        "confidence": "high",
        "calories": 248,
        "proteinGrams": 46.5,
        "fatGrams": 5.4,
        "carbsGrams": 0
      }
    ],
    "totalCalories": 248,
    "totalProteinGrams": 46.5,
    "totalFatGrams": 5.4,
    "totalCarbsGrams": 0
  }
]
"""

class FoodTrackerApiClientTest {

    private fun mockedApiClient(responseBody: String): FoodTrackerApiClient {
        val engine = MockEngine { _ ->
            respond(
                content = ByteReadChannel(responseBody),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        return FoodTrackerApiClient(createHttpClient(engine), baseUrlProvider = { "http://test.local" })
    }

    @Test
    fun `deserializes a meal list response into MealEntry objects`() = runBlocking {
        val api = mockedApiClient(SAMPLE_MEALS_JSON)

        val meals = api.listMeals("2026-01-01")

        assertEquals(1, meals.size)
        assertEquals("Grilled chicken breast", meals[0].items[0].name)
        assertEquals(Confidence.HIGH, meals[0].items[0].confidence)
        assertEquals(248.0, meals[0].totalCalories)
        assertEquals(null, meals[0].mealType)
    }

    @Test
    fun `deserializes a mealType when present in the response`() = runBlocking {
        val api = mockedApiClient(
            """
            [
              {
                "id": 2,
                "occurredAt": "2026-01-01T08:00:00.000Z",
                "createdAt": "2026-01-01T08:00:01.000Z",
                "notes": null,
                "mealType": "breakfast",
                "items": [],
                "totalCalories": 0,
                "totalProteinGrams": 0,
                "totalFatGrams": 0,
                "totalCarbsGrams": 0
              }
            ]
            """.trimIndent(),
        )

        val meals = api.listMeals("2026-01-01")

        assertEquals(MealType.BREAKFAST, meals[0].mealType)
    }

    private fun formField(body: String, name: String): String? =
        Regex("""name="?$name"?\r\n(?:[^\r\n]+\r\n)*\r\n([^\r\n]*)""").find(body)?.groupValues?.get(1)

    private fun analyzeBody(call: suspend (FoodTrackerApiClient) -> Unit): String = runBlocking {
        var sentBody = ""
        val api = capturingClient(
            """{"items":[],"totalCalories":0,"totalProteinGrams":0,"totalFatGrams":0,"totalCarbsGrams":0}""",
        ) { request -> sentBody = runBlocking { request.body.toByteArray().decodeToString() } }
        call(api)
        sentBody
    }

    @Test
    fun `analyzeMeal sends the photo with language, description and portion`() {
        val body = analyzeBody { it.analyzeMeal(byteArrayOf(1, 2, 3), "  sin aceite ", Portion.SMALL, "es") }

        assertEquals("es", formField(body, "language"))
        assertEquals("sin aceite", formField(body, "description"))
        assertEquals("small", formField(body, "portion"))
        assertTrue(body.contains("name=\"photo\"") || body.contains("name=photo"))
    }

    @Test
    fun `analyzeMeal sends each ingredient photo as an ingredients part`() {
        val body = analyzeBody {
            it.analyzeMeal(null, "yogur", null, "es", ingredients = listOf(byteArrayOf(1), byteArrayOf(2), byteArrayOf(3)))
        }

        assertEquals(3, Regex("name=\"?ingredients\"?").findAll(body).count())
        assertTrue("ingredient-3.jpg" in body)
        assertTrue(!body.contains("name=\"photo\"") && !body.contains("name=photo"))
    }

    @Test
    fun `analyzeMeal without a photo sends only the text fields`() {
        val body = analyzeBody { it.analyzeMeal(null, "una manzana", null, "es") }

        assertEquals("una manzana", formField(body, "description"))
        assertFalse(body.contains("photo"))
        assertFalse(body.contains("portion"))
    }

    @Test
    fun `analyzeMeal omits a blank description`() {
        val body = analyzeBody { it.analyzeMeal(byteArrayOf(1), "   ", null, "en") }

        assertFalse(body.contains("description"))
    }

    @Test
    fun `deserializes an empty list response`() = runBlocking {
        val api = mockedApiClient("[]")

        val meals = api.listMeals("2026-01-02")

        assertEquals(0, meals.size)
    }

    @Test
    fun `a non-2xx response throws ApiException with the backend's error message`() = runBlocking {
        val engine = MockEngine { _ ->
            respond(
                content = ByteReadChannel("""{"error":"Vision analysis request failed"}"""),
                status = HttpStatusCode.BadGateway,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val api = FoodTrackerApiClient(createHttpClient(engine), baseUrlProvider = { "http://test.local" })

        val exception = assertFailsWith<ApiException> {
            api.analyzeMeal(byteArrayOf(1, 2, 3), null, null, "en")
        }
        assertEquals("Vision analysis request failed", exception.message)
        assertEquals(502, exception.status)
    }

    @Test
    fun `every request carries the access token when one is set, and none otherwise`() = runBlocking {
        val seen = mutableListOf<String?>()
        val engine = MockEngine { request ->
            seen += request.headers[HttpHeaders.Authorization]
            respond(
                content = ByteReadChannel("[]"),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        var token: String? = "test-token-0123456789"
        val api = FoodTrackerApiClient(createHttpClient(engine, tokenProvider = { token }), baseUrlProvider = { "http://test.local" })

        api.listMeals("2026-01-01")
        token = null
        api.listMeals("2026-01-01")

        assertEquals(listOf<String?>("Bearer test-token-0123456789", null), seen)
    }

    @Test
    fun `a rejected token surfaces as ApiException with status 401`() = runBlocking {
        val engine = MockEngine { _ ->
            respond(
                content = ByteReadChannel("""{"error":"Missing or invalid access token"}"""),
                status = HttpStatusCode.Unauthorized,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val api = FoodTrackerApiClient(createHttpClient(engine, tokenProvider = { "wrong-token-0123456789" }), baseUrlProvider = { "http://test.local" })

        val exception = assertFailsWith<ApiException> { api.getGoals() }

        assertEquals(401, exception.status)
    }

    @Test
    fun `deserializes the default goal`() = runBlocking {
        val api = mockedApiClient(
            """{"targetCalories":2000,"targetProteinGrams":125,"targetFatGrams":67,"targetCarbsGrams":225,"targetWaterMl":2000,"waterGlassMl":250,"isDefault":true}""",
        )

        val goal = api.getGoals()

        assertEquals(2000.0, goal.targetCalories)
        assertEquals(67.0, goal.targetFatGrams)
        assertEquals(2000, goal.targetWaterMl)
        assertEquals(250, goal.waterGlassMl)
        assertTrue(goal.isDefault)
    }

    @Test
    fun `deserializes a configured goal`() = runBlocking {
        val api = mockedApiClient(
            """{"targetCalories":1800,"targetProteinGrams":140.5,"targetFatGrams":60,"targetCarbsGrams":170,"targetWaterMl":2500,"waterGlassMl":330,"isDefault":false}""",
        )

        val goal = api.getGoals()

        assertEquals(1800.0, goal.targetCalories)
        assertEquals(140.5, goal.targetProteinGrams)
        assertEquals(2500, goal.targetWaterMl)
        assertEquals(330, goal.waterGlassMl)
        assertFalse(goal.isDefault)
    }

    @Test
    fun `updateGoals sends a PUT with the targets as JSON`() = runBlocking {
        var sentMethod: HttpMethod? = null
        var sentPath: String? = null
        var sentBody = ""
        val engine = MockEngine { request ->
            sentMethod = request.method
            sentPath = request.url.encodedPath
            sentBody = request.body.toByteArray().decodeToString()
            respond(
                content = ByteReadChannel(
                    """{"targetCalories":1800,"targetProteinGrams":140,"targetFatGrams":60,"targetCarbsGrams":170,"targetWaterMl":2500,"waterGlassMl":330,"isDefault":false}""",
                ),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val api = FoodTrackerApiClient(createHttpClient(engine), baseUrlProvider = { "http://test.local" })

        val saved = api.updateGoals(UpdateGoalsRequest(1800.0, 140.0, 60.0, 170.0, targetWaterMl = 2500, waterGlassMl = 330))

        assertEquals(HttpMethod.Put, sentMethod)
        assertEquals("/api/goals", sentPath)
        val body = Json.parseToJsonElement(sentBody).jsonObject
        assertEquals(JsonPrimitive(1800.0), body["targetCalories"])
        assertEquals(JsonPrimitive(140.0), body["targetProteinGrams"])
        assertEquals(JsonPrimitive(60.0), body["targetFatGrams"])
        assertEquals(JsonPrimitive(170.0), body["targetCarbsGrams"])
        assertEquals(JsonPrimitive(2500), body["targetWaterMl"])
        assertEquals(JsonPrimitive(330), body["waterGlassMl"])
        assertEquals(330, saved.waterGlassMl)
        assertFalse(saved.isDefault)
    }

    @Test
    fun `updateGoals surfaces a validation error as ApiException`() = runBlocking {
        val engine = MockEngine { _ ->
            respond(
                content = ByteReadChannel("""{"error":"targetCalories: Number must be greater than 0"}"""),
                status = HttpStatusCode.BadRequest,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val api = FoodTrackerApiClient(createHttpClient(engine), baseUrlProvider = { "http://test.local" })

        val exception = assertFailsWith<ApiException> {
            api.updateGoals(UpdateGoalsRequest(0.0, 140.0, 60.0, 170.0, targetWaterMl = 2000, waterGlassMl = 250))
        }
        assertEquals("targetCalories: Number must be greater than 0", exception.message)
    }

    @Test
    fun `deserializes favorites, defaulting isFavorite to false when absent`() = runBlocking {
        val api = mockedApiClient(
            """
            [
              {"id": 7, "occurredAt": "2026-01-01T08:00:00.000Z", "createdAt": "2026-01-01T08:00:01.000Z",
               "isFavorite": true, "items": [], "totalCalories": 300, "totalProteinGrams": 20,
               "totalFatGrams": 10, "totalCarbsGrams": 30},
              {"id": 8, "occurredAt": "2026-01-02T08:00:00.000Z", "createdAt": "2026-01-02T08:00:01.000Z",
               "items": [], "totalCalories": 0, "totalProteinGrams": 0, "totalFatGrams": 0, "totalCarbsGrams": 0}
            ]
            """.trimIndent(),
        )

        val meals = api.listFavorites()

        assertTrue(meals[0].isFavorite)
        assertFalse(meals[1].isFavorite)
    }

    @Test
    fun `setFavorite sends a PATCH with only isFavorite in the body`() = runBlocking {
        var sentMethod: HttpMethod? = null
        var sentPath: String? = null
        var sentBody = ""
        val engine = MockEngine { request ->
            sentMethod = request.method
            sentPath = request.url.encodedPath
            sentBody = request.body.toByteArray().decodeToString()
            respond(
                content = ByteReadChannel(
                    """{"id":7,"occurredAt":"2026-01-01T08:00:00.000Z","createdAt":"2026-01-01T08:00:01.000Z",""" +
                        """"isFavorite":true,"items":[],"totalCalories":0,"totalProteinGrams":0,"totalFatGrams":0,"totalCarbsGrams":0}""",
                ),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val api = FoodTrackerApiClient(createHttpClient(engine), baseUrlProvider = { "http://test.local" })

        val updated = api.setFavorite(7, true)

        assertEquals(HttpMethod.Patch, sentMethod)
        assertEquals("/api/meals/7", sentPath)
        // Exactly one key: any extra (e.g. "notes": null) would clear data on the backend.
        assertEquals(mapOf("isFavorite" to JsonPrimitive(true)), Json.parseToJsonElement(sentBody).jsonObject.toMap())
        assertTrue(updated.isFavorite)
    }

    @Test
    fun `pre-workout meal type round-trips as pre_workout`() {
        val encoded = Json.encodeToString(MealType.serializer(), MealType.PRE_WORKOUT)

        assertEquals("\"pre_workout\"", encoded)
        assertEquals(MealType.PRE_WORKOUT, Json.decodeFromString(MealType.serializer(), encoded))
    }

    @Test
    fun `toReviewAnalysis carries items, totals and notes over`() {
        val item = MealItem("Oatmeal", 250.0, Confidence.HIGH, 300.0, 10.0, 6.0, 50.0)
        val entry = MealEntry(
            id = 3,
            occurredAt = "2026-01-01T08:00:00.000Z",
            createdAt = "2026-01-01T08:00:01.000Z",
            notes = "with honey",
            mealType = MealType.BREAKFAST,
            isFavorite = true,
            items = listOf(item),
            totalCalories = 300.0,
            totalProteinGrams = 10.0,
            totalFatGrams = 6.0,
            totalCarbsGrams = 50.0,
        )

        val analysis = entry.toReviewAnalysis()

        assertEquals(listOf(item), analysis.items)
        assertEquals(300.0, analysis.totalCalories)
        assertEquals(10.0, analysis.totalProteinGrams)
        assertEquals(6.0, analysis.totalFatGrams)
        assertEquals(50.0, analysis.totalCarbsGrams)
        assertEquals("with honey", analysis.notes)
    }

    @Test
    fun `rangeSummary requests the range and deserializes one entry per day`() = runBlocking {
        var sentPath: String? = null
        var sentStart: String? = null
        var sentEnd: String? = null
        val engine = MockEngine { request ->
            sentPath = request.url.encodedPath
            sentStart = request.url.parameters["startDate"]
            sentEnd = request.url.parameters["endDate"]
            respond(
                content = ByteReadChannel(
                    """[{"date":"2026-03-01","totalCalories":0,"totalProteinGrams":0,"totalFatGrams":0,"totalCarbsGrams":0},""" +
                        """{"date":"2026-03-02","totalCalories":1850.5,"totalProteinGrams":90,"totalFatGrams":60,"totalCarbsGrams":200}]""",
                ),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val api = FoodTrackerApiClient(createHttpClient(engine), baseUrlProvider = { "http://test.local" })

        val days = api.rangeSummary("2026-03-01", "2026-03-02")

        assertEquals("/api/summary/range", sentPath)
        assertEquals("2026-03-01", sentStart)
        assertEquals("2026-03-02", sentEnd)
        assertEquals(listOf("2026-03-01", "2026-03-02"), days.map { it.date })
        assertEquals(0.0, days[0].totalCalories)
        assertEquals(1850.5, days[1].totalCalories)
    }

    private fun capturingClient(responseBody: String, status: HttpStatusCode = HttpStatusCode.OK, onRequest: (HttpRequestData) -> Unit): FoodTrackerApiClient {
        val engine = MockEngine { request ->
            onRequest(request)
            respond(
                content = ByteReadChannel(responseBody),
                status = status,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        return FoodTrackerApiClient(createHttpClient(engine), baseUrlProvider = { "http://test.local" })
    }

    @Test
    fun `firstMealDate reads the date or null`() = runBlocking {
        var path: String? = null
        val withMeals = capturingClient("""{"date":"2026-09-30"}""") { path = it.url.encodedPath }
        val empty = capturingClient("""{"date":null}""") {}

        assertEquals("2026-09-30", withMeals.firstMealDate())
        assertEquals("/api/meals/first-date", path)
        assertEquals(null, empty.firstMealDate())
    }

    @Test
    fun `exportMealsCsv requests the range and returns the CSV text unchanged`() = runBlocking {
        val csv = "\uFEFFdate,time,meal_type,item\r\n2026-03-01,13:15,lunch,\"Ñoquis, con jamón\"\r\n"
        var path: String? = null
        var query: Pair<String?, String?>? = null
        val engine = MockEngine { request ->
            path = request.url.encodedPath
            query = request.url.parameters["startDate"] to request.url.parameters["endDate"]
            respond(
                content = ByteReadChannel(csv.encodeToByteArray()),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "text/csv; charset=utf-8"),
            )
        }
        val api = FoodTrackerApiClient(createHttpClient(engine), baseUrlProvider = { "http://test.local" })

        val result = api.exportMealsCsv("2026-03-01", "2026-03-07")

        assertEquals("/api/meals/export", path)
        assertEquals("2026-03-01" to "2026-03-07", query)
        assertEquals(csv, result)
    }

    @Test
    fun `exportMealsCsv surfaces the backend error message`() = runBlocking {
        val api = capturingClient("""{"error":"The range can't be longer than 366 days"}""", HttpStatusCode.BadRequest) {}

        val error = assertFailsWith<ApiException> { api.exportMealsCsv("2025-01-01", "2026-06-01") }

        assertEquals("The range can't be longer than 366 days", error.message)
    }

    @Test
    fun `getWater requests the day and deserializes total and entries`() = runBlocking {
        var path: String? = null
        var date: String? = null
        val api = capturingClient(
            """{"date":"2026-03-05","totalMl":500,"entries":[""" +
                """{"id":1,"amountMl":250,"loggedAt":"2026-03-05T11:00:00.000Z"},""" +
                """{"id":2,"amountMl":250,"loggedAt":"2026-03-05T15:00:00.000Z"}]}""",
        ) { request ->
            path = request.url.encodedPath
            date = request.url.parameters["date"]
        }

        val day = api.getWater("2026-03-05")

        assertEquals("/api/water", path)
        assertEquals("2026-03-05", date)
        assertEquals(500, day.totalMl)
        assertEquals(listOf(1, 2), day.entries.map { it.id })
    }

    @Test
    fun `logWater omits loggedAt when not given instead of sending null`() = runBlocking {
        var sentBody = ""
        val api = capturingClient(
            """{"id":3,"amountMl":250,"loggedAt":"2026-03-05T11:00:00.000Z"}""",
            HttpStatusCode.Created,
        ) { request -> sentBody = runBlocking { request.body.toByteArray().decodeToString() } }

        val entry = api.logWater(LogWaterRequest(amountMl = 250))

        assertEquals(mapOf("amountMl" to JsonPrimitive(250)), Json.parseToJsonElement(sentBody).jsonObject.toMap())
        assertEquals(3, entry.id)
    }

    @Test
    fun `logWater sends loggedAt when given`() = runBlocking {
        var sentBody = ""
        val api = capturingClient(
            """{"id":4,"amountMl":330,"loggedAt":"2026-03-04T15:00:00.000Z"}""",
            HttpStatusCode.Created,
        ) { request -> sentBody = runBlocking { request.body.toByteArray().decodeToString() } }

        api.logWater(LogWaterRequest(amountMl = 330, loggedAt = "2026-03-04T15:00:00Z"))

        assertEquals(JsonPrimitive("2026-03-04T15:00:00Z"), Json.parseToJsonElement(sentBody).jsonObject["loggedAt"])
    }

    @Test
    fun `logWater sends the clientId and reads it back`() = runBlocking {
        var sentBody = ""
        val api = capturingClient(
            """{"id":5,"amountMl":250,"loggedAt":"2026-03-05T11:00:00.000Z","clientId":"0b6f1c3e-5d2a-4f8b-9c7e-1a2b3c4d5e6f"}""",
            HttpStatusCode.Created,
        ) { request -> sentBody = runBlocking { request.body.toByteArray().decodeToString() } }

        val entry = api.logWater(LogWaterRequest(amountMl = 250, clientId = "0b6f1c3e-5d2a-4f8b-9c7e-1a2b3c4d5e6f"))

        assertEquals(JsonPrimitive("0b6f1c3e-5d2a-4f8b-9c7e-1a2b3c4d5e6f"), Json.parseToJsonElement(sentBody).jsonObject["clientId"])
        assertEquals("0b6f1c3e-5d2a-4f8b-9c7e-1a2b3c4d5e6f", entry.clientId)
    }

    @Test
    fun `saveMeal sends the clientId and occurredAt, and reads the clientId back`() = runBlocking {
        var sentBody = ""
        val api = capturingClient(
            SAMPLE_MEALS_JSON.trim().removePrefix("[").removeSuffix("]").replace("\"notes\": null,", "\"notes\": null, \"clientId\": \"abc\","),
            HttpStatusCode.Created,
        ) { request -> sentBody = runBlocking { request.body.toByteArray().decodeToString() } }

        val entry = api.saveMeal(SaveMealRequest(items = emptyList(), occurredAt = "2026-01-01T08:00:00Z", clientId = "abc"))

        val sent = Json.parseToJsonElement(sentBody).jsonObject
        assertEquals(JsonPrimitive("abc"), sent["clientId"])
        assertEquals(JsonPrimitive("2026-01-01T08:00:00Z"), sent["occurredAt"])
        assertEquals("abc", entry.clientId)
    }

    @Test
    fun `entries without a clientId decode with null`() = runBlocking {
        val meals = mockedApiClient(SAMPLE_MEALS_JSON).listMeals("2026-01-01")

        assertEquals(null, meals.single().clientId)
    }

    @Test
    fun `deleteWater sends DELETE to the entry path`() = runBlocking {
        var method: HttpMethod? = null
        var path: String? = null
        val engine = MockEngine { request ->
            method = request.method
            path = request.url.encodedPath
            respond(content = ByteReadChannel(""), status = HttpStatusCode.NoContent)
        }
        val api = FoodTrackerApiClient(createHttpClient(engine), baseUrlProvider = { "http://test.local" })

        api.deleteWater(7)

        assertEquals(HttpMethod.Delete, method)
        assertEquals("/api/water/7", path)
    }

    @Test
    fun `listWeight requests the range and deserializes the entries`() = runBlocking {
        var query: Pair<String?, String?>? = null
        val api = capturingClient(
            """[{"id":1,"weightKg":72.4,"day":"2026-03-01","createdAt":"2026-03-01T07:00:00.000Z"}]""",
        ) { request -> query = request.url.parameters["startDate"] to request.url.parameters["endDate"] }

        val entries = api.listWeight("2026-03-01", "2026-03-07")

        assertEquals("2026-03-01" to "2026-03-07", query)
        assertEquals(72.4, entries.single().weightKg)
        assertEquals("2026-03-01", entries.single().day)
    }

    @Test
    fun `logWeight omits day when not given instead of sending null`() = runBlocking {
        var sentBody = ""
        val api = capturingClient(
            """{"id":5,"weightKg":72.4,"day":"2026-03-07","createdAt":"2026-03-07T07:00:00.000Z"}""",
            HttpStatusCode.Created,
        ) { request -> sentBody = runBlocking { request.body.toByteArray().decodeToString() } }

        api.logWeight(LogWeightRequest(weightKg = 72.4))

        assertEquals(mapOf("weightKg" to JsonPrimitive(72.4)), Json.parseToJsonElement(sentBody).jsonObject.toMap())
    }

    @Test
    fun `logWeight sends day when given`() = runBlocking {
        var sentBody = ""
        val api = capturingClient(
            """{"id":6,"weightKg":71.0,"day":"2026-03-01","createdAt":"2026-03-07T07:00:00.000Z"}""",
            HttpStatusCode.Created,
        ) { request -> sentBody = runBlocking { request.body.toByteArray().decodeToString() } }

        api.logWeight(LogWeightRequest(weightKg = 71.0, day = "2026-03-01"))

        assertEquals(JsonPrimitive("2026-03-01"), Json.parseToJsonElement(sentBody).jsonObject["day"])
    }

    @Test
    fun `deleteWeight sends DELETE to the entry path`() = runBlocking {
        var method: HttpMethod? = null
        var path: String? = null
        val engine = MockEngine { request ->
            method = request.method
            path = request.url.encodedPath
            respond(content = ByteReadChannel(""), status = HttpStatusCode.NoContent)
        }
        val api = FoodTrackerApiClient(createHttpClient(engine), baseUrlProvider = { "http://test.local" })

        api.deleteWeight(9)

        assertEquals(HttpMethod.Delete, method)
        assertEquals("/api/weight/9", path)
    }

    @Test
    fun `editMeal sends items, type and notes, with null notes to clear them`() = runBlocking {
        var sentMethod: HttpMethod? = null
        var sentPath: String? = null
        var sentBody = ""
        val api = capturingClient(
            """{"id":3,"occurredAt":"2026-01-01T08:00:00.000Z","createdAt":"2026-01-01T08:00:01.000Z",""" +
                """"mealType":"dinner","items":[],"totalCalories":0,"totalProteinGrams":0,"totalFatGrams":0,"totalCarbsGrams":0}""",
        ) { request ->
            sentMethod = request.method
            sentPath = request.url.encodedPath
            sentBody = runBlocking { request.body.toByteArray().decodeToString() }
        }
        val item = MealItem("Banana", 120.0, Confidence.HIGH, 105.0, 1.3, 0.4, 27.0)

        api.editMeal(3, EditMealRequest(items = listOf(item), mealType = MealType.DINNER, notes = null))

        assertEquals(HttpMethod.Patch, sentMethod)
        assertEquals("/api/meals/3", sentPath)
        val body = Json.parseToJsonElement(sentBody).jsonObject
        assertEquals(setOf("items", "mealType", "notes"), body.keys)
        assertEquals(JsonNull, body["notes"])
        assertEquals(JsonPrimitive("dinner"), body["mealType"])
        assertEquals(1, body["items"]!!.jsonArray.size)
    }

    @Test
    fun `updateMeal sends only the fields that are set`() = runBlocking {
        var sentBody = ""
        val api = capturingClient(
            """{"id":3,"occurredAt":"2026-01-01T08:00:00.000Z","createdAt":"2026-01-01T08:00:01.000Z",""" +
                """"notes":"x","items":[],"totalCalories":0,"totalProteinGrams":0,"totalFatGrams":0,"totalCarbsGrams":0}""",
        ) { request -> sentBody = runBlocking { request.body.toByteArray().decodeToString() } }

        api.updateMeal(3, UpdateMealRequest(notes = "x"))

        // Any null for items/notes/mealType would be rejected or would clear data on the backend.
        assertEquals(mapOf("notes" to JsonPrimitive("x")), Json.parseToJsonElement(sentBody).jsonObject.toMap())
    }

    @Test
    fun `bounds only the time to connect, not the request`() = runBlocking {
        var connectTimeout: Long? = null
        var requestTimeout: Long? = null
        var socketTimeout: Long? = null
        val engine = MockEngine { request ->
            request.getCapabilityOrNull(HttpTimeoutCapability)?.let {
                connectTimeout = it.connectTimeoutMillis
                requestTimeout = it.requestTimeoutMillis
                socketTimeout = it.socketTimeoutMillis
            }
            respond(ByteReadChannel("[]"), HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        }
        val client = FoodTrackerApiClient(createHttpClient(engine) { null }, baseUrlProvider = { "http://test.local" })

        client.listMeals("2026-01-01")

        assertEquals(CONNECT_TIMEOUT_MS, connectTimeout)
        assertEquals(null, requestTimeout)
        assertEquals(null, socketTimeout)
    }
}
