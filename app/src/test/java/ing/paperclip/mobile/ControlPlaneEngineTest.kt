package ing.paperclip.mobile

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import ing.paperclip.mobile.core.adapter.AdapterRegistry
import ing.paperclip.mobile.core.db.PaperclipDatabase
import ing.paperclip.mobile.core.engine.*
import ing.paperclip.mobile.core.model.*
import ing.paperclip.mobile.core.security.AesGcmSecretCipher
import ing.paperclip.mobile.core.security.InMemorySecretsVault
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import javax.crypto.KeyGenerator

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class ControlPlaneEngineTest {
    private lateinit var db: PaperclipDatabase
    private lateinit var vault: InMemorySecretsVault
    private lateinit var engine: ControlPlaneEngine
    private lateinit var heartbeat: HeartbeatEngine
    private lateinit var portability: CompanyPortability
    private var nowMs: Long = 1_760_000_000_000L

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, PaperclipDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val keyGen = KeyGenerator.getInstance("AES").apply { init(256) }
        val key = keyGen.generateKey()
        vault = InMemorySecretsVault(AesGcmSecretCipher { key })
        engine = ControlPlaneEngine(db, vault) { nowMs }
        heartbeat = HeartbeatEngine(db, engine, AdapterRegistry()) { nowMs }
        portability = CompanyPortability(db, engine)
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun companyIsolationBlocksCrossCompanyMutations() = runTest {
        val a = engine.createCompany("Alpha", issuePrefix = "ALP")
        val b = engine.createCompany("Beta", issuePrefix = "BET")
        val agentA = engine.createAgentDirect(a.id, "Atlas", AgentRole.CEO, "CEO")
        val taskB = engine.createIssue(b.id, "Secret Beta Task")

        try {
            engine.assignIssue(a.id, taskB.id, agentA.id)
            fail("Expected CrossCompanyAccessException")
        } catch (_: CrossCompanyAccessException) {
            // Expected
        }
        assertEquals("ALP-1", engine.createIssue(a.id, "Alpha Task").identifier)
        assertEquals("BET-1", taskB.identifier)
    }

    @Test
    fun atomicCheckoutPreventsDoubleClaimAndAdoptsStaleTerminalLock() = runTest {
        val c = engine.createCompany("LockCo", issuePrefix = "LCK")
        val agent = engine.createAgentDirect(c.id, "Nova", AgentRole.ENGINEER, "Eng")
        val issue = engine.createIssue(c.id, "Implement lock", assigneeAgentId = agent.id)

        val run1 = HeartbeatRunEntity(
            id = "run-1", companyId = c.id, agentId = agent.id, issueId = issue.id,
            status = HeartbeatRunStatus.RUNNING.name, createdAt = nowMs
        )
        db.dao().upsertRun(run1)

        val firstClaim = engine.checkoutIssue(c.id, issue.id, agent.id, "run-1")
        assertFalse(firstClaim.adoptedStaleLock)
        assertEquals(1L, firstClaim.issue.claimEpoch)
        assertEquals(IssueStatus.IN_PROGRESS.name, firstClaim.issue.status)

        // Idempotent re-claim by same run
        val sameClaim = engine.checkoutIssue(c.id, issue.id, agent.id, "run-1")
        assertTrue(sameClaim.alreadyHeldByRun)
        assertEquals(1L, sameClaim.issue.claimEpoch)

        // Competing live run MUST fail with CheckoutConflictException
        db.dao().upsertRun(run1.copy(id = "run-2"))
        try {
            engine.checkoutIssue(c.id, issue.id, agent.id, "run-2")
            fail("Expected CheckoutConflictException")
        } catch (e: CheckoutConflictException) {
            assertEquals("run-1", e.holderRunId)
        }

        // Once run-1 finishes (terminal), run-2 safely adopts the stale lock
        db.dao().upsertRun(run1.copy(status = HeartbeatRunStatus.FAILED.name, finishedAt = nowMs + 10))
        val adopted = engine.checkoutIssue(c.id, issue.id, agent.id, "run-2")
        assertTrue(adopted.adoptedStaleLock)
        assertEquals("run-2", adopted.issue.checkoutRunId)
        assertEquals(2L, adopted.issue.claimEpoch)
    }

    @Test
    fun budgetWarningAndHardStopAutoPauseAndAutoResume() = runTest {
        val c = engine.createCompany("BudgetCo", budgetMonthlyCents = 1000L) // $10.00
        val agent = engine.createAgentDirect(c.id, "Atlas", AgentRole.CEO, "CEO")
        val task = engine.createIssue(c.id, "Expensive work", assigneeAgentId = agent.id)
        db.dao().upsertRun(
            HeartbeatRunEntity(
                id = "queued-1", companyId = c.id, agentId = agent.id, issueId = task.id,
                status = HeartbeatRunStatus.QUEUED.name, createdAt = nowMs
            )
        )

        // Cross 80% warning threshold ($8.50)
        val warnIncidents = engine.recordCostAndEnforceBudgets(
            c.id, agent.id, task.id, null, null, null, "openai", "gpt-4o",
            1000, 0, 1000, 850.0, CostStatus.ESTIMATED
        )
        assertEquals(1, warnIncidents.size)
        assertEquals("warning", warnIncidents[0].severity)
        assertEquals(CompanyStatus.ACTIVE.name, db.dao().getCompany(c.id)!!.status)

        // Hit 100% ($10.50 total) -> hard_stop auto-pauses company and cancels queued runs
        val hardIncidents = engine.recordCostAndEnforceBudgets(
            c.id, agent.id, task.id, null, null, null, "openai", "gpt-4o",
            500, 0, 500, 200.0, CostStatus.ESTIMATED
        )
        assertTrue(hardIncidents.any { it.severity == "hard_stop" })
        val paused = db.dao().getCompany(c.id)!!
        assertEquals(CompanyStatus.PAUSED.name, paused.status)
        assertEquals("budget", paused.pauseReason)
        assertEquals(HeartbeatRunStatus.CANCELLED.name, db.dao().getRun(c.id, "queued-1")!!.status)

        // Subsequent heartbeat MUST be blocked
        val blocked = heartbeat.wakeAgent(c.id, agent.id, task.id)
        assertTrue(blocked is HeartbeatOutcome.Blocked)

        // Raising budget above observed spend resolves incidents and auto-resumes company
        engine.upsertBudgetPolicy(c.id, BudgetScopeType.COMPANY, c.id, 2500L, 80, true)
        val resumed = db.dao().getCompany(c.id)!!
        assertEquals(CompanyStatus.ACTIVE.name, resumed.status)
        assertNull(resumed.pauseReason)
    }

    @Test
    fun hireApprovalCreatesAgentAtomically() = runTest {
        val c = engine.createCompany("GovCo")
        val payload = AgentActionProtocol.json.encodeToString(
            HireAgentApprovalPayload(name = "Pulse", role = "cmo", title = "CMO", budgetMonthlyCents = 400L)
        )
        val approval = engine.requestApproval(c.id, ApprovalType.HIRE_AGENT, "Hire Pulse", "Need marketing", payloadJson = payload)
        assertEquals(0, db.dao().listAgents(c.id).size)

        engine.decideApproval(c.id, approval.id, approve = true, note = "LGTM")
        val agents = db.dao().listAgents(c.id)
        assertEquals(1, agents.size)
        assertEquals("Pulse", agents[0].name)
        assertEquals(400L, agents[0].budgetMonthlyCents)
        assertEquals(ApprovalStatus.APPROVED.name, db.dao().getApproval(c.id, approval.id)!!.status)
    }

    @Test
    fun quickStartAndOfflineHeartbeatExecuteFullLoop() = runTest {
        val company = engine.seedQuickStartCompany()
        val agents = db.dao().listAgents(company.id)
        val ceo = agents.first { it.role == AgentRole.CEO.name }
        val task = db.dao().listIssues(company.id).first { it.assigneeAgentId == ceo.id }

        val outcome = heartbeat.wakeAgent(company.id, ceo.id, task.id, InvocationSource.ON_DEMAND)
        assertTrue("Expected Succeeded, got $outcome", outcome is HeartbeatOutcome.Succeeded)

        val docs = db.dao().listDocuments(company.id, task.id)
        assertTrue("Expected CEO offline run to save Execution Plan doc", docs.isNotEmpty())
        val updatedTask = db.dao().getIssue(company.id, task.id)!!
        assertNull("Checkout lock must be released after run finishes", updatedTask.checkoutRunId)
        assertEquals(IssueStatus.IN_REVIEW.name, updatedTask.status)

        val subtasks = db.dao().observeSubtasks(company.id, task.id).first()
        assertEquals(1, subtasks.size)

        val session = db.dao().getTaskSession(company.id, ceo.id, task.id)
        assertNotNull(session)
        assertEquals(1, session!!.turnCount)
    }

    @Test
    fun companyPortabilityScrubsSecretsAndRemapsIds() = runTest {
        val company = engine.seedQuickStartCompany()
        engine.saveSecret(company.id, "OPENAI_API_KEY", "sk-super-secret-value-123456")
        val ceo = db.dao().listAgents(company.id).first { it.role == AgentRole.CEO.name }
        engine.updateAgent(ceo.copy(apiKeySecretName = "OPENAI_API_KEY"))

        val exportedJson = portability.exportCompanyJson(company.id)
        assertFalse("Export MUST NOT leak secret plaintext", exportedJson.contains("sk-super-secret-value-123456"))
        assertTrue(exportedJson.contains("OPENAI_API_KEY"))

        val imported = portability.importCompanyJson(exportedJson)
        assertNotEquals(company.id, imported.id)
        assertNotEquals(company.issuePrefix, imported.issuePrefix)
        assertEquals(3, db.dao().listAgents(imported.id).size)
        assertEquals(3, db.dao().listIssues(imported.id).size)
        assertEquals(2, db.dao().listGoals(imported.id).size)
        // Confirm imported agents point to valid remapped reportsTo IDs inside the new company
        val importedAgents = db.dao().listAgents(imported.id)
        val importedIds = importedAgents.map { it.id }.toSet()
        importedAgents.mapNotNull { it.reportsTo }.forEach { bossId ->
            assertTrue("reportsTo should remap inside new company", bossId in importedIds)
        }
    }
}
