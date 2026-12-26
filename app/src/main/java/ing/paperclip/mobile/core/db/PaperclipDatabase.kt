package ing.paperclip.mobile.core.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import ing.paperclip.mobile.core.model.*

@Database(
    entities = [
        CompanyEntity::class,
        GoalEntity::class,
        ProjectEntity::class,
        AgentEntity::class,
        IssueEntity::class,
        IssueCommentEntity::class,
        IssueDocumentEntity::class,
        HeartbeatRunEntity::class,
        HeartbeatRunEventEntity::class,
        AgentTaskSessionEntity::class,
        ApprovalEntity::class,
        BudgetPolicyEntity::class,
        BudgetIncidentEntity::class,
        CostEventEntity::class,
        ActivityLogEntity::class,
        SecretMetadataEntity::class,
        RoutineEntity::class,
        RemoteServerEntity::class,
    ],
    version = 1,
    exportSchema = true
)
abstract class PaperclipDatabase : RoomDatabase() {
    abstract fun dao(): PaperclipDao

    companion object {
        const val DB_NAME = "paperclip_mobile.db"

        fun create(context: Context): PaperclipDatabase =
            Room.databaseBuilder(context.applicationContext, PaperclipDatabase::class.java, DB_NAME)
                .fallbackToDestructiveMigration()
                .build()
    }
}
