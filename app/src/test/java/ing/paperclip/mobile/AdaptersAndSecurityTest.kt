package ing.paperclip.mobile

import ing.paperclip.mobile.core.adapter.*
import ing.paperclip.mobile.core.engine.AgentActionProtocol
import ing.paperclip.mobile.core.model.*
import ing.paperclip.mobile.core.remote.RemotePaperclipClient
import ing.paperclip.mobile.core.security.AesGcmSecretCipher
import ing.paperclip.mobile.core.security.maskSecretValue
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import javax.crypto.AEADBadTagException
import javax.crypto.KeyGenerator

class AdaptersAndSecurityTest {
    private lateinit var server: MockWebServer
    private val http = OkHttpClient()
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    @Before
    fun setup() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun teardown() {
        server.shutdown()
    }

    private fun sampleRequest(endpointUrl: String, model: String, adapter: AdapterType, apiKey: String? = "test-key") =
        AdapterExecutionRequest(
            runId = "run-abc",
            company = CompanyEntity("c1", "Acme", "", "ACM", 1, createdAt = 1L, updatedAt = 1L),
            agent = AgentEntity(
                id = "a1", companyId = "c1", name = "Atlas", role = AgentRole.CEO.name,
                adapterType = adapter.name, model = model, endpointUrl = endpointUrl,
                createdAt = 1L, updatedAt = 1L
            ),
            issue = IssueEntity("i1", "c1", 1, "ACM-1", "Test task", createdAt = 1L, updatedAt = 1L),
            goalAncestry = listOf(GoalEntity("g1", "c1", "Grow users", createdAt = 1L, updatedAt = 1L)),
            orgPeers = emptyList(),
            comments = emptyList(),
            documents = emptyList(),
            priorSessionSummary = null,
            systemPrompt = "sys",
            userPrompt = "user",
            apiKey = apiKey,
        )

    @Test
    fun aesGcmCipherRoundTripAndTamperRejection() {
        val kg = KeyGenerator.getInstance("AES").apply { init(256) }
        val cipherA = AesGcmSecretCipher { kg.generateKey() }
        val keyA = kg.generateKey()
        val realCipher = AesGcmSecretCipher { keyA }
        val wrongCipher = AesGcmSecretCipher { kg.generateKey() }

        val encrypted1 = realCipher.encrypt("sk-test-secret-123456")
        val encrypted2 = realCipher.encrypt("sk-test-secret-123456")
        assertNotEquals("Randomized IV must produce distinct ciphertexts", encrypted1, encrypted2)
        assertEquals("sk-test-secret-123456", realCipher.decrypt(encrypted1))
        assertNotNull(cipherA.encrypt("x"))

        try {
            wrongCipher.decrypt(encrypted1)
            fail("Expected AEADBadTagException for wrong key")
        } catch (_: AEADBadTagException) {
            // Expected
        }
        assertEquals("sk-t••••456", maskSecretValue("sk-test-secret-123456"))
        assertEquals("••••••", maskSecretValue("1234"))
    }

    @Test
    fun pricingCatalogEstimatesTokenCostsAccurately() {
        // gpt-4o-mini: $0.15/1M input (15 cents), $0.075/1M cached (7.5 cents), $0.60/1M output (60 cents)
        val cents = PricingCatalog.estimateCents("gpt-4o-mini", inputTokens = 1_000_000, cachedInputTokens = 500_000, outputTokens = 1_000_000)
        // uncached 500k = 7.5 + cached 500k = 3.75 + output 1M = 60 = 71.25 cents
        assertEquals(71.25, cents, 0.001)

        // Local Ollama llama should cost 0
        val localCents = PricingCatalog.estimateCents("llama3.2", 50_000, 0, 10_000, "http://192.168.1.5:11434/v1")
        assertEquals(0.0, localCents, 0.0001)
    }

    @Test
    fun actionProtocolParsesFencedJsonAndPlainTextFallback() {
        val fenced = """
            Sure, here is my plan:
            ```json
            {"summary":"Did work","actions":[{"type":"update_status","status":"in_review"}]}
            ```
        """.trimIndent()
        val parsed = AgentActionProtocol.parse(fenced)
        assertEquals("Did work", parsed.summary)
        assertEquals(1, parsed.actions.size)
        assertEquals("update_status", parsed.actions[0].type)

        val plain = AgentActionProtocol.parse("Simple plain text response")
        assertEquals("comment", plain.actions[0].type)
        assertEquals("Simple plain text response", plain.actions[0].body)
    }

    @Test
    fun openAiCompatibleAdapterCallsRealHttpAndParsesUsage() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "choices": [{"message": {"content": "{\"summary\":\"ok\",\"actions\":[]}"}}],
                  "usage": {"prompt_tokens": 1000, "completion_tokens": 500, "prompt_tokens_details": {"cached_tokens": 200}}
                }
                """.trimIndent()
            )
        )
        val adapter = OpenAiCompatibleAdapter(http, json)
        val res = adapter.execute(sampleRequest(server.url("/v1").toString(), "gpt-4o-mini", AdapterType.OPENAI_COMPATIBLE))
        val recorded = server.takeRequest()
        assertEquals("/v1/chat/completions", recorded.path)
        assertEquals("Bearer test-key", recorded.getHeader("Authorization"))
        assertEquals(1000, res.inputTokens)
        assertEquals(200, res.cachedInputTokens)
        assertEquals(500, res.outputTokens)
        assertTrue((res.reportedCostCents ?: 0.0) > 0.0)
    }

    @Test
    fun anthropicAdapterCallsMessagesApiWithApiKeyHeader() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "content": [{"type": "text", "text": "{\"summary\":\"claude ok\",\"actions\":[]}"}],
                  "usage": {"input_tokens": 400, "cache_read_input_tokens": 100, "output_tokens": 200}
                }
                """.trimIndent()
            )
        )
        val adapter = AnthropicAdapter(http, json)
        val res = adapter.execute(sampleRequest(server.url("/").toString(), "claude-sonnet-4-5", AdapterType.ANTHROPIC, "ant-key"))
        val recorded = server.takeRequest()
        assertEquals("/v1/messages", recorded.path)
        assertEquals("ant-key", recorded.getHeader("x-api-key"))
        assertEquals(500, res.inputTokens)
        assertEquals(200, res.outputTokens)
    }

    @Test
    fun geminiAndWebhookAndRemoteClientsWorkEndToEnd() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "candidates": [{"content": {"parts": [{"text": "{\"summary\":\"gemini ok\",\"actions\":[]}"}]}}],
                  "usageMetadata": {"promptTokenCount": 300, "cachedContentTokenCount": 50, "candidatesTokenCount": 150}
                }
                """.trimIndent()
            )
        )
        val gemRes = GeminiAdapter(http, json).execute(
            sampleRequest(server.url("/").toString(), "gemini-2.5-flash", AdapterType.GEMINI, "gem-key")
        )
        assertEquals(300, gemRes.inputTokens)
        assertEquals(150, gemRes.outputTokens)

        server.enqueue(MockResponse().setBody("""{"output":"{\"summary\":\"hook ok\",\"actions\":[]}","costCents":1.25,"inputTokens":80,"outputTokens":40}"""))
        val hookRes = HttpWebhookAdapter(http, json).execute(
            sampleRequest(server.url("/hook").toString(), "custom-http", AdapterType.HTTP_WEBHOOK, "hook-tok")
        )
        assertEquals(1.25, hookRes.reportedCostCents ?: 0.0, 0.001)

        server.enqueue(MockResponse().setBody("""{"version":"0.3.1"}"""))
        server.enqueue(MockResponse().setBody("""[{"id":"c-1","name":"RemoteCo","status":"active"}]"""))
        val remote = RemotePaperclipClient(http, json)
        val health = remote.checkHealth(server.url("/").toString(), "tok")
        assertTrue(health.ok)
        assertEquals("0.3.1", health.version)
        val companies = remote.fetchCompanies(server.url("/").toString(), "tok")
        assertEquals("RemoteCo", companies[0].name)
    }
}
