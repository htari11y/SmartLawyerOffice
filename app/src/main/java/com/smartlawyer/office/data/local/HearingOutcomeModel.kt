package com.smartlawyer.office.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

object HearingStatuses {
    const val HELD = "انعقدت"
    const val POSTPONED = "تأجلت"
    const val STRUCK_OFF = "شُطبت"
    const val RESERVED_FOR_JUDGMENT = "حُجزت للحكم"
    const val JUDGMENT_ISSUED = "صدر الحكم"
    const val EXCLUDED = "استبعاد"
    const val FOR_REVIEW = "للإطلاع"

    val ALL = listOf(HELD, "تأجيل", POSTPONED, EXCLUDED, JUDGMENT_ISSUED, STRUCK_OFF, FOR_REVIEW, RESERVED_FOR_JUDGMENT)
}

@Entity(
    tableName = "hearing_audit_logs",
    foreignKeys = [ForeignKey(
        entity = HearingEntity::class,
        parentColumns = ["hearingId"],
        childColumns = ["hearingId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("hearingId")]
)
data class HearingAuditLogEntity(
    @PrimaryKey(autoGenerate = true) val logId: Long = 0,
    val hearingId: Long,
    val fieldName: String,
    val oldValue: String?,
    val newValue: String?,
    val changedAt: Long = System.currentTimeMillis()
)

val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE hearings ADD COLUMN postponementReason TEXT")
        db.execSQL("ALTER TABLE hearings ADD COLUMN resultRecordedAt INTEGER")
        db.execSQL("ALTER TABLE hearings ADD COLUMN previousHearingId INTEGER")
        db.execSQL("CREATE TABLE IF NOT EXISTS hearing_audit_logs (logId INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, hearingId INTEGER NOT NULL, fieldName TEXT NOT NULL, oldValue TEXT, newValue TEXT, changedAt INTEGER NOT NULL, FOREIGN KEY(hearingId) REFERENCES hearings(hearingId) ON UPDATE NO ACTION ON DELETE CASCADE)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_hearing_audit_logs_hearingId ON hearing_audit_logs(hearingId)")
    }
}


val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE hearings ADD COLUMN minutes TEXT")
        db.execSQL("ALTER TABLE hearings ADD COLUMN courtName TEXT")
        db.execSQL("ALTER TABLE hearings ADD COLUMN judicialCircuit TEXT")
        db.execSQL("ALTER TABLE hearings ADD COLUMN reminderAt INTEGER")
        db.execSQL("ALTER TABLE archived_documents ADD COLUMN hearingId INTEGER")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_archived_documents_hearingId ON archived_documents(hearingId)")
    }
}
